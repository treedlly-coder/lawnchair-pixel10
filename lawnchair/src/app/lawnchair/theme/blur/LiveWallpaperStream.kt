/*
 * Copyright 2026, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.theme.blur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import app.lawnchair.blur.LiveWallpaperCapture
import com.android.launcher3.BuildConfig
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Follows a live wallpaper frame by frame for [HomeBackdrop].
 *
 * A worker thread captures small frames of the wallpaper layer through [LiveWallpaperCapture],
 * paced by its own [Choreographer] so captures line up with the display's vsync, at the chosen
 * frame rate. The newest frame goes into [frameNode], which blurs it on the GPU; nothing is
 * blurred or copied on the CPU.
 *
 * Threads: [resume], [pause], [stop], [draw] and [ensureRecorded] run on the main thread, and so
 * do the [Listener] calls. Capturing and its scheduling state stay on the worker thread.
 */
internal class LiveWallpaperStream(
    /** Window size the frames cover. */
    private val width: Int,
    private val height: Int,
    /** How much smaller than the window the frames are captured and blurred. */
    private val scale: Float,
    /** Blur radius at the frame's scale, in pixels. */
    blurRadius: Float,
    /** Frames per second to take, read again on each [resume]: the setting or the display. */
    private val frameRate: () -> Int,
    private val listener: Listener,
) {

    interface Listener {
        /** The first frame is in the stream; [draw] shows it. */
        fun onFirstFrame()

        /** A newer frame is in the stream; the surfaces showing it need a redraw. */
        fun onFrame()

        /** No frame came in time; the caller falls back to slower captures. */
        fun onFailed()
    }

    private val frameNode = RenderNode("LiveWallpaperFrame").apply {
        setRenderEffect(RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP))
    }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("GlassWallpaperStream").apply { start() }
    private val worker = Handler(thread.looper)

    // A fresh clock is also a new session token. A late binder reply cannot cross a pause.
    @Volatile private var session: WallpaperCadence? = null
    private val pending = AtomicReference<Bitmap?>()

    // Main thread.
    private var frame: Bitmap? = null
    private var stopped = false

    // Worker thread.
    private lateinit var choreographer: Choreographer
    private var callbackPosted = false
    private var prepared: WallpaperCadence? = null
    private var firstAttemptNanos = 0L
    private var hasCaptured = false
    private val stats = if (BuildConfig.DEBUG) Stats() else null

    init {
        // A Choreographer belongs to the looper it is created on.
        worker.post { choreographer = Choreographer.getInstance() }
    }

    private val frameCallback = Choreographer.FrameCallback { frameTimeNanos ->
        callbackPosted = false
        val clock = session ?: return@FrameCallback
        if (clock !== prepared) return@FrameCallback
        if (clock.due(frameTimeNanos, pending.get() != null) && !capture(frameTimeNanos, clock)) {
            return@FrameCallback
        }
        postFrameCallback(clock.delayMillis(System.nanoTime()))
    }

    /** Posts [frameCallback] unless it is already posted. Worker thread. */
    private fun postFrameCallback(delayMillis: Long = 0) {
        if (session == null || callbackPosted) return
        callbackPosted = true
        if (delayMillis > 0L) {
            choreographer.postFrameCallbackDelayed(frameCallback, delayMillis)
        } else {
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun cancelFrameCallback() {
        choreographer.removeFrameCallback(frameCallback)
        callbackPosted = false
    }

    /** Captures one frame. Returns false when frames don't work here and the stream gave up. Worker thread. */
    private fun capture(frameTimeNanos: Long, clock: WallpaperCadence): Boolean {
        val started = if (stats != null) System.nanoTime() else 0L
        val buffer = LiveWallpaperCapture.captureFrame(width, height, scale)
        if (session !== clock) {
            buffer?.close()
            return true
        }
        val bitmap = buffer?.use {
            try {
                Bitmap.wrapHardwareBuffer(it, null)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        if (bitmap == null) {
            if (firstAttemptNanos == 0L) firstAttemptNanos = frameTimeNanos
            if (!hasCaptured && frameTimeNanos - firstAttemptNanos > FIRST_FRAME_TIMEOUT_NANOS) {
                main.post { if (session === clock) listener.onFailed() }
                return false
            }
            clock.backOff(frameTimeNanos)
            return true
        }
        // Only hold this lock for the handoff. Shizuku and GPU work stay outside it.
        synchronized(pending) {
            if (session !== clock) {
                bitmap.recycle()
                return true
            }
            hasCaptured = true
            pending.set(bitmap)
            main.post(deliver)
        }
        stats?.add(System.nanoTime() - started)
        return true
    }

    private val deliver = Runnable {
        val bitmap = pending.getAndSet(null) ?: return@Runnable
        if (stopped) {
            bitmap.recycle()
            return@Runnable
        }
        val previous = frame
        frame = bitmap
        record(bitmap)
        // The render thread keeps its own reference to a frame it still draws.
        previous?.recycle()
        if (previous == null) listener.onFirstFrame() else listener.onFrame()
    }

    private fun record(bitmap: Bitmap) {
        frameNode.setPosition(0, 0, bitmap.width, bitmap.height)
        val canvas = frameNode.beginRecording()
        try {
            canvas.drawBitmap(bitmap, 0f, 0f, paint)
        } finally {
            frameNode.endRecording()
        }
    }

    /** Records the last frame again if the system dropped the display list in the background. */
    fun ensureRecorded() {
        if (!frameNode.hasDisplayList()) frame?.let(::record)
    }

    /** Draws the blurred frame stretched over [w] by [h]. */
    fun draw(canvas: Canvas, w: Float, h: Float) {
        val bitmap = frame ?: return
        ensureRecorded()
        val save = canvas.save()
        canvas.scale(w / bitmap.width, h / bitmap.height)
        canvas.drawRenderNode(frameNode)
        canvas.restoreToCount(save)
    }

    /** Starts or continues taking frames. */
    fun resume() {
        if (stopped || session != null) return
        val clock = WallpaperCadence(frameRate())
        session = clock
        worker.post {
            if (session !== clock) return@post
            firstAttemptNanos = 0L
            hasCaptured = false
            prepared = clock
            postFrameCallback()
        }
    }

    /** Keep only the displayed frame. In-flight and queued results belong to the old session. */
    fun pause() {
        if (session == null) return
        synchronized(pending) {
            session = null
            main.removeCallbacks(deliver)
            pending.getAndSet(null)?.recycle()
        }
        worker.post { cancelFrameCallback() }
    }

    /** Stops for good and releases the frames. */
    fun stop() {
        if (stopped) return
        stopped = true
        pause()
        thread.quitSafely()
        frameNode.discardDisplayList()
        frame?.recycle()
        frame = null
    }

    /** Capture rate and time, logged in debug builds to compare frame rate settings. Worker thread. */
    private class Stats {
        private var frames = 0
        private var captureNanos = 0L
        private var startNanos = 0L

        fun add(nanos: Long) {
            if (frames == 0) startNanos = System.nanoTime()
            frames++
            captureNanos += nanos
            if (frames < STAT_FRAMES) return
            val seconds = (System.nanoTime() - startNanos) / 1e9
            val fps = frames / seconds
            val ms = captureNanos / frames / 1e6
            Log.d(TAG, "frames ${"%.1f".format(fps)}/s, capture ${"%.1f".format(ms)} ms")
            frames = 0
            captureNanos = 0
        }
    }

    companion object {
        private const val TAG = "LiveWallpaperStream"
        private const val STAT_FRAMES = 300

        /** How long to retry before deciding frames don't work on this device. */
        private val FIRST_FRAME_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(2)
    }
}
