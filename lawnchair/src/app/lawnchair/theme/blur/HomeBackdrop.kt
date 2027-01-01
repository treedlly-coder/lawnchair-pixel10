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

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RecordingCanvas
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import app.lawnchair.blur.GlassPowerSave
import app.lawnchair.blur.GlassSurface
import app.lawnchair.blur.LiveWallpaperCapture
import app.lawnchair.blur.glassConfigFor
import app.lawnchair.blur.hasCompositorBlur
import app.lawnchair.blur.isLiveWallpaper
import app.lawnchair.blur.useGlassFallback
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.util.FileAccessManager
import app.lawnchair.util.FileAccessState
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.THREAD_POOL_EXECUTOR
import java.util.WeakHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shares a reduced-size Android RenderNode across the wallpaper and panel backgrounds.
 * The parent node handles scrolling and zoom, leaving the blur on an unchanged child.
 * A live stream uses its own node and never receives the static blur a second time.
 */
class HomeBackdrop
private constructor(
    private val context: Context,
    /** Blur radius of the copy, in pixels. */
    private val blurRadiusPx: Float,
    /**
     * Whether the backdrop replaces the depth blur behind the drawer, folders and the widget
     * picker. It fades in with the depth instead of the compositor blurring every frame.
     */
    val coversDepth: Boolean,
) {

    private val node = RenderNode("HomeBackdrop")
    private val still = RenderNode("WallpaperPixels")
    private var stillSource: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bitmap: Bitmap? = null
    private var screenWidth = 0
    private var panWidth = 0
    private var offset = lastWallpaperOffset
    private var zoom = lastWallpaperZoom

    // Window size the copy was rendered for; a different size needs a new copy.
    private var renderedWidth = 0
    private var renderedHeight = 0
    private val sliceBounds = RectF()
    private var generation = 0
    private var destroyed = false

    /** Whether Glass & blur also blurs the wallpaper itself, not only the surfaces over it. */
    val coversWallpaper: Boolean =
        PreferenceManager.getInstance(context).glassConfigFor(GlassSurface.WALLPAPER) != null

    /** False while recents may show an app behind the launcher; set by the backdrop view. */
    var isShown = true
        set(value) {
            if (field == value) return
            field = value
            updateCaptureVisibility()
        }

    /** Called with the depth blur progress, 0 to 1, for the backdrop view's alpha. */
    var onDepth: ((Float) -> Unit)? = null

    /** Called on the main thread when the backdrop becomes ready or changes. */
    var onChanged: Runnable? = null

    /** Whether there is a blurred wallpaper to draw. */
    val isReady: Boolean get() = bitmap != null || streamReady

    /** Follows a live wallpaper frame by frame (API 31+); see [startStream]. */
    private var stream: LiveWallpaperStream? = null
    private var streamWidth = 0
    private var streamHeight = 0

    /** Whether [stream] showed a frame, so the node draws it instead of [bitmap]. */
    private var streamReady = false

    /** Whether frames don't work on this device, so live captures use the slower path. */
    private var streamFailed = false

    /**
     * Whether the first load hasn't finished yet. Surfaces wait instead of creating compositor
     * blur regions they'd drop a moment later; see [awaitLoad].
     */
    var isLoading = false
        private set
    private val waiting = java.util.Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    /** Redraws [host] when the current load finishes. */
    fun awaitLoad(host: View) {
        waiting.add(host)
    }

    // Views that draw a slice, with the window-to-view matrix their slice was recorded with.
    private val hosts = WeakHashMap<View, Matrix>()
    private val tmpMatrix = Matrix()

    private var observedRoot: View? = null
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        invalidateMovedHosts()
        true
    }

    private val colorsListener = WallpaperManager.OnColorsChangedListener { _, which ->
        // Colors change with the wallpaper; reload the copy.
        if (which and WallpaperManager.FLAG_SYSTEM != 0) load()
    }

    private val handler = Handler(Looper.getMainLooper())

    /** Whether the launcher is resumed; a captured live wallpaper only refreshes meanwhile. */
    private var resumed = false
    private val captureVisible: Boolean
        get() = resumed && isShown && !destroyed && !GlassPowerSave.isOn(context)

    private var awaitingService = false
    private val connectTimeout = Runnable {
        if (destroyed || !awaitingService) return@Runnable
        awaitingService = false
        if (!LiveWallpaperCapture.isConnected) {
            LiveWallpaperCapture.cancelPendingBind()
            finishWaiting()
        }
    }

    // Retain the last frame for short transitions only. A background launcher need not hold a
    // wallpaper mirror, its binder, a capture thread and the displayed hardware buffer.
    private val releaseInactive = Runnable {
        if (!destroyed && !captureVisible) stopCapture()
    }

    private fun cancelConnectTimeout() {
        if (!awaitingService) return
        awaitingService = false
        handler.removeCallbacks(connectTimeout)
    }

    private fun updateCaptureVisibility() {
        if (destroyed) return
        if (GlassPowerSave.isOn(context)) {
            stopCapture()
        } else if (!captureVisible) {
            pauseCapture()
        } else if (usesCapture()) {
            resumeCapture()
        } else {
            stopCapture()
        }
    }

    private fun pauseCapture() {
        if (destroyed) return
        handler.removeCallbacks(refreshCapture)
        stream?.pause()
        if (capturing) {
            // The low-rate fallback can also return a stale frame after a pause and resume.
            generation++
            capturing = false
            finishWaiting()
        }
        if ((stream != null || captureMode || fromCapture || awaitingService || LiveWallpaperCapture.isConnected)
            && !handler.hasCallbacks(releaseInactive)
        ) {
            handler.postDelayed(releaseInactive, RELEASE_GRACE_MS)
        }
    }

    private fun stopCapture() {
        handler.removeCallbacks(releaseInactive)
        streamFailed = false
        if (stream != null || captureMode || fromCapture || awaitingService) clearCapture()
        LiveWallpaperCapture.disconnect()
    }

    private fun resumeCapture() {
        if (!captureVisible) return
        handler.removeCallbacks(releaseInactive)
        if (stream != null && LiveWallpaperCapture.isConnected) {
            cancelConnectTimeout()
            stream?.resume()
        } else if (!capturing) {
            load()
        }
    }

    private fun clearCapture() {
        cancelConnectTimeout()
        generation++
        capturing = false
        captureMode = false
        handler.removeCallbacks(refreshCapture)
        apply(null, 0, 0)
    }

    /** Whether the current copy is a capture of a live wallpaper, which goes stale as it moves. */
    private var fromCapture = false

    /** Whether the last load captured a live wallpaper, so it keeps refreshing even if one failed. */
    private var captureMode = false

    /** Whether a capture is being taken or blurred, so refreshes don't pile up. */
    private var capturing = false

    private val refreshCapture = Runnable {
        if (!captureVisible) return@Runnable
        if (capturing) scheduleCaptureRefresh() else load()
    }

    // The capture service connected, or capture was allowed or revoked.
    private val captureListener = Runnable {
        if (destroyed) return@Runnable
        if (usesCapture()) {
            if (!LiveWallpaperCapture.isConnected) stream?.pause()
            resumeCapture()
        } else {
            // Also release a bind still in flight. No frame is required for a service to exist.
            stopCapture()
        }
    }

    private fun start() {
        WallpaperManager.getInstance(context)
            .addOnColorsChangedListener(colorsListener, Handler(Looper.getMainLooper()))
        LiveWallpaperCapture.addListener(captureListener)
        load()
    }

    /**
     * Loads again if wallpaper access was granted since the last try, and drops the copy if it
     * was revoked, so no wallpaper pixels are kept without access.
     */
    fun onResume() {
        if (destroyed) return
        resumed = true
        if (usesCapture()) {
            resumeCapture()
            return
        }
        stopCapture()
        if (!hasWallpaperAccess()) {
            if (isReady || isLoading) clearCapture()
        } else if (!isReady && !isLoading) {
            load()
        }
    }

    /** The launcher left the foreground: stop refreshing a captured live wallpaper. */
    fun onPause() {
        resumed = false
        pauseCapture()
    }

    /**
     * Follows the live wallpaper frame by frame: [LiveWallpaperStream] captures small frames of
     * its layer and blurs them on the GPU, and the node draws the newest one. Falls back to
     * [renderCapture] twice a second if no frame comes.
     */
    private fun startStream(width: Int, height: Int, radiusPx: Float) {
        stream?.let {
            if (streamWidth == width && streamHeight == height) {
                if (captureVisible) it.resume()
                return
            }
        }
        stopStream()
        // Any slower capture or copy still running is outdated now.
        generation++
        capturing = false
        handler.removeCallbacks(refreshCapture)
        captureMode = false
        val factor = (radiusPx / 3f).toInt().coerceIn(1, 4)
        streamWidth = width
        streamHeight = height
        stream = LiveWallpaperStream(
            width = width,
            height = height,
            scale = 1f / factor,
            blurRadius = radiusPx / factor,
            frameRate = { PreferenceManager.getInstance(context).glassLiveWallpaperFps.get() },
            listener = object : LiveWallpaperStream.Listener {
                override fun onFirstFrame() = showStream(width, height)

                // The node draws the frame node, so a frame of the window is all it needs.
                override fun onFrame() {
                    observedRoot?.invalidate()
                }

                override fun onFailed() {
                    Log.w(TAG, "No live wallpaper frames; capturing twice a second instead")
                    stopStream()
                    streamFailed = true
                    load()
                }
            },
        ).also { if (captureVisible) it.resume() }
    }

    private fun showStream(width: Int, height: Int) {
        val old = bitmap
        bitmap = null
        discardStill()
        old?.recycle()
        streamReady = true
        fromCapture = true
        screenWidth = width
        renderedWidth = width
        renderedHeight = height
        panWidth = 0
        destRect.set(0f, 0f, width.toFloat(), height.toFloat())
        node.setPosition(0, 0, width, height)
        recordNode()
        updateTranslation()
        isLoading = false
        (hosts.keys + waiting).toList().forEach { it.invalidate() }
        hosts.clear()
        waiting.clear()
        onChanged?.run()
    }

    private fun stopStream() {
        stream?.stop()
        stream = null
        streamReady = false
    }

    /**
     * Whether the wallpaper is live and the compositor can't blur it, and the user allowed the
     * launcher to capture it through Shizuku.
     */
    private fun usesCapture(): Boolean = isLiveWallpaper(refresh = true) && !hasCompositorBlur() && LiveWallpaperCapture.canCapture(context)

    private fun scheduleCaptureRefresh() {
        handler.removeCallbacks(refreshCapture)
        if (captureVisible && captureMode) handler.postDelayed(refreshCapture, CAPTURE_INTERVAL_MS)
    }

    /** The launcher window changed size (rotation, display change): render a new copy. */
    fun onWindowSizeChanged() {
        val (width, height) = windowSize()
        if (width == renderedWidth && height == renderedHeight) return
        if (!isReady && !isLoading) return
        // The old crop would leave part of the window unblurred; surfaces wait for the new one.
        clearCapture()
        load()
    }

    /** Window blur was turned off or on (battery saver): surfaces switch to or from the tint. */
    fun onWindowBlurChanged() {
        if (destroyed) return
        updateCaptureVisibility()
        (hosts.keys + waiting).toList().forEach { it.invalidate() }
        hosts.clear()
        waiting.clear()
        onChanged?.run()
    }

    private fun windowSize(): Pair<Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        val bounds = wm.currentWindowMetrics.bounds
        return bounds.width() to bounds.height()
    }

    private fun hasWallpaperAccess(): Boolean {
        val files = FileAccessManager.getInstance(context)
        files.refresh()
        return files.wallpaperAccessState.value == FileAccessState.Full
    }

    private fun load() {
        if (destroyed) return
        val capture = usesCapture()
        if (!capture) {
            // A wallpaper change can arrive while resumed, without another onResume callback.
            stopCapture()
            if (!hasWallpaperAccess()) {
                if (isReady || isLoading) clearCapture() else finishWaiting()
                return
            }
        } else if (!captureVisible) {
            finishWaiting()
            return
        }
        val (width, height) = windowSize()
        if (width <= 0 || height <= 0) {
            finishWaiting()
            return
        }
        val radiusPx = blurRadiusPx
        // The first load decides between the backdrop and the compositor blur.
        if (!isReady) isLoading = true
        if (capture && !LiveWallpaperCapture.isConnected) {
            // captureListener loads once the service is up; surfaces stop waiting if it isn't.
            if (!awaitingService) {
                awaitingService = true
                handler.postDelayed(connectTimeout, CONNECT_TIMEOUT_MS)
            }
            LiveWallpaperCapture.connect(context)
            return
        }
        cancelConnectTimeout()
        if (capture && !streamFailed) {
            startStream(width, height, radiusPx)
            return
        }
        val gen = ++generation
        capturing = capture
        captureMode = capture
        THREAD_POOL_EXECUTOR.execute {
            val result = try {
                if (capture) renderCapture(width, height, radiusPx) else render(width, height, radiusPx)
            } catch (t: Throwable) {
                Log.w(TAG, "Wallpaper backdrop unavailable", t)
                null
            }
            MAIN_EXECUTOR.execute {
                if (gen != generation || destroyed) {
                    result?.bitmap?.recycle()
                    return@execute
                }
                capturing = false
                if (capture) {
                    val allowed = usesCapture()
                    if (!captureVisible || !allowed) {
                        result?.bitmap?.recycle()
                        if (!allowed) stopCapture()
                        finishWaiting()
                        return@execute
                    }
                }
                // Rendered for a size the window no longer has, or access was revoked meanwhile.
                if (windowSize() != (width to height)) {
                    result?.bitmap?.recycle()
                    load()
                } else if (result != null && !result.fromCapture && !hasWallpaperAccess()) {
                    result.bitmap.recycle()
                    apply(null, 0, 0)
                } else if (result == null && capture && isReady) {
                    // One capture failed, for example while the wallpaper was hidden; keep the last.
                    scheduleCaptureRefresh()
                } else if (result != null && result.fromCapture && fromCapture && isReady) {
                    swapFrame(result)
                    scheduleCaptureRefresh()
                } else {
                    apply(result, width, height)
                    scheduleCaptureRefresh()
                }
            }
        }
    }

    private class Rendered(
        val bitmap: Bitmap,
        val fullWidth: Int,
        val top: Int,
        val fullHeight: Int,
        /** A capture of a live wallpaper, from LiveWallpaperCapture. */
        val fromCapture: Boolean = false,
    )

    /**
     * A blurred capture of the live wallpaper as shown now. It fills the window and moves with
     * the wallpaper itself, so it has no extra width to pan.
     */
    private fun renderCapture(width: Int, height: Int, radiusPx: Float): Rendered? {
        val factor = (radiusPx / 3f).toInt().coerceIn(1, 4)
        val w = ceil(width / factor.toFloat()).toInt()
        val h = ceil(height / factor.toFloat()).toInt()
        val shot = LiveWallpaperCapture.capture(w) ?: return null
        val small = if (shot.width == w && shot.height == h) {
            shot
        } else {
            Bitmap.createScaledBitmap(shot, w, h, true).also { if (it !== shot) shot.recycle() }
        }
        return Rendered(small, width, 0, height, fromCapture = true)
    }

    /**
     * Shows a newer capture of the same size. The slices draw the shared node, so recording it
     * again and redrawing them is enough; nothing else about the backdrop changed.
     */
    private fun swapFrame(result: Rendered) {
        val old = bitmap
        bitmap = result.bitmap
        recordNode()
        if (old != null && old !== bitmap) old.recycle()
        // The display list references the shared node. One root invalidation presents its
        // new content without recording each folder, search box and dock again.
        observedRoot?.invalidate()
    }

    private fun render(width: Int, height: Int, radiusPx: Float): Rendered? {
        val wm = WallpaperManager.getInstance(context)
        // A live wallpaper animates; only the compositor can blur it.
        if (wm.wallpaperInfo != null) return null
        val drawable = wm.drawable ?: return null
        val dw = drawable.intrinsicWidth
        val dh = drawable.intrinsicHeight
        if (dw <= 0 || dh <= 0) return null

        // Cover the screen like the system wallpaper does: extra width pans with the offset.
        val scale = max(width / dw.toFloat(), height / dh.toFloat())
        val fullWidth = max(width, (dw * scale).roundToInt())
        val fullHeight = max(height, (dh * scale).roundToInt())
        val top = (height - fullHeight) / 2

        // A strong blur has no fine detail, so it is blurred, kept and drawn at a reduced size.
        val factor = (radiusPx / 3f).toInt().coerceIn(1, 4)
        val small = Bitmap.createBitmap(
            ceil(fullWidth / factor.toFloat()).toInt(),
            ceil(fullHeight / factor.toFloat()).toInt(),
            Bitmap.Config.ARGB_8888,
        )
        Canvas(small).apply {
            scale(1f / factor, 1f / factor)
            drawable.setBounds(0, 0, fullWidth, fullHeight)
            drawable.draw(this)
        }
        return Rendered(small, fullWidth, top, fullHeight)
    }

    private fun discardStill() {
        still.discardDisplayList()
        stillSource = null
    }

    private fun drawStill(canvas: RecordingCanvas, source: Bitmap) {
        val w = source.width
        val h = source.height
        if (source !== stillSource || !still.hasDisplayList()) {
            still.setPosition(0, 0, w, h)
            // Keep the radius in window pixels despite downsampling and rounding.
            val radiusX = blurRadiusPx * w / destRect.width()
            val radiusY = blurRadiusPx * h / destRect.height()
            still.setRenderEffect(RenderEffect.createBlurEffect(radiusX, radiusY, Shader.TileMode.CLAMP))
            val pixels = still.beginRecording()
            try {
                pixels.drawBitmap(source, 0f, 0f, paint)
            } finally {
                still.endRecording()
            }
            stillSource = source
        }
        val save = canvas.save()
        canvas.translate(destRect.left, destRect.top)
        canvas.scale(destRect.width() / w, destRect.height() / h)
        canvas.drawRenderNode(still)
        canvas.restoreToCount(save)
    }

    /** Where the bitmap is drawn in the node, in window pixels. */
    private val destRect = RectF()

    /**
     * Records the node's drawing from the bitmap. The system drops the display lists of all
     * render nodes when the launcher goes to the background; views record theirs again when
     * they redraw, but this node isn't a view, so [drawSlice] records it again when needed.
     */
    private fun recordNode() {
        val live = stream.takeIf { streamReady }
        val bmp = bitmap
        if (live == null && bmp == null) return
        val canvas = node.beginRecording()
        try {
            if (live != null) {
                // Live frames change inside the frame node; this recording stays the same.
                live.draw(canvas, destRect.width(), destRect.height())
            } else if (bmp != null) {
                drawStill(canvas, bmp)
            }
        } finally {
            node.endRecording()
        }
    }

    private fun apply(result: Rendered?, width: Int, height: Int) {
        // A copy, a slower capture or nothing replaces the live frames.
        stopStream()
        val old = bitmap
        fromCapture = result?.fromCapture == true
        if (result == null) {
            bitmap = null
            renderedWidth = 0
            renderedHeight = 0
            node.discardDisplayList()
            discardStill()
        } else {
            bitmap = result.bitmap
            screenWidth = width
            renderedWidth = width
            renderedHeight = height
            panWidth = result.fullWidth - width
            destRect.set(0f, result.top.toFloat(), result.fullWidth.toFloat(), (result.top + result.fullHeight).toFloat())
            node.setPosition(0, 0, result.fullWidth, result.top + result.fullHeight)
            recordNode()
            updateTranslation()
        }
        if (old != null && old !== bitmap) old.recycle()
        isLoading = false
        (hosts.keys + waiting).toList().forEach { it.invalidate() }
        hosts.clear()
        waiting.clear()
        onChanged?.run()
    }

    /** No load will run: let waiting surfaces fall back to the compositor blur. */
    private fun finishWaiting() {
        if (!isLoading && waiting.isEmpty()) return
        isLoading = false
        waiting.toList().forEach { it.invalidate() }
        waiting.clear()
    }

    /** The wallpaper offset, 0 to 1, as applied to the system wallpaper. */
    private fun setWallpaperOffset(offset: Float) {
        if (offset.isNaN() || offset == this.offset) return
        this.offset = offset
        updateTranslation()
    }

    private fun updateTranslation() {
        // The node is referenced by the views that draw it, so moving it needs no redraw.
        val tx = -offset * panWidth
        node.translationX = tx
        // The system scales the wallpaper about the display center for the depth zoom
        // (WallpaperService): from its max scale at home down to 1 when fully zoomed out.
        // A capture already shows the wallpaper as the system scaled it.
        val scale = if (fromCapture) 1f else maxWallpaperScale + (1f - maxWallpaperScale) * zoom.coerceIn(0f, 1f)
        node.pivotX = renderedWidth / 2f - tx
        node.pivotY = renderedHeight / 2f
        node.scaleX = scale
        node.scaleY = scale
    }

    /** The system wallpaper zoom, 0 (home) to 1 (fully zoomed out). */
    private fun setWallpaperZoom(zoom: Float) {
        if (zoom.isNaN() || zoom == this.zoom) return
        this.zoom = zoom
        updateTranslation()
    }

    /**
     * Draws the part of the backdrop behind [host] into [canvas], clipped to [shape], at
     * [alpha]. Returns false when there is nothing to draw, so the caller can fall back to the
     * compositor blur. The shared node's own alpha is never changed; other surfaces use it.
     */
    @JvmOverloads
    fun drawSlice(
        canvas: Canvas,
        host: View,
        shape: Path?,
        alpha: Float = 1f,
        // Where the canvas origin sits in the host, for hosts that translate before drawing.
        originX: Float = 0f,
        originY: Float = 0f,
    ): Boolean {
        if (!isReady || !host.isAttachedToWindow) return false
        if (alpha <= 0f) return true
        // Never expose an unblurred wallpaper to software previews or screenshots.
        if (canvas !is RecordingCanvas || GlassPowerSave.isOn(context)) return false
        if (!node.hasDisplayList() || (!streamReady && !still.hasDisplayList())) recordNode()
        stream?.ensureRecorded()
        val matrix = hosts.getOrPut(host) { Matrix() }
        matrix.reset()
        host.transformMatrixToLocal(matrix)
        observe(host.rootView)
        val save = if (alpha < 1f && shape != null) {
            shape.computeBounds(sliceBounds, false)
            canvas.saveLayerAlpha(sliceBounds, (alpha * 255).roundToInt())
        } else {
            canvas.save()
        }
        if (shape != null) canvas.clipPath(shape)
        // Back to the host's own origin first; the recorded matrix stays the host's for
        // invalidateMovedHosts.
        canvas.translate(-originX, -originY)
        canvas.concat(matrix)
        canvas.drawRenderNode(node)
        canvas.restoreToCount(save)
        return true
    }

    /** Draws the whole backdrop, for the home wallpaper and depth blur. */
    fun drawFull(canvas: Canvas, host: View): Boolean = drawSlice(canvas, host, null)

    private fun observe(root: View) {
        if (observedRoot === root) return
        observedRoot?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        observedRoot = root
        root.viewTreeObserver.addOnPreDrawListener(preDraw)
    }

    /**
     * A slice is recorded with its view's position. Views that move without redrawing, such as
     * folder icons on a scrolling page, are redrawn so the slice follows them.
     */
    private fun invalidateMovedHosts() {
        if (hosts.isEmpty()) return
        val entries = hosts.entries.iterator()
        while (entries.hasNext()) {
            val (view, recorded) = entries.next()
            if (!view.isAttachedToWindow) {
                entries.remove()
                continue
            }
            tmpMatrix.reset()
            view.transformMatrixToLocal(tmpMatrix)
            if (tmpMatrix != recorded) view.invalidate()
        }
    }

    private fun destroy() {
        destroyed = true
        generation++
        WallpaperManager.getInstance(context).removeOnColorsChangedListener(colorsListener)
        LiveWallpaperCapture.removeListener(captureListener)
        handler.removeCallbacksAndMessages(null)
        stopStream()
        if (current === this) LiveWallpaperCapture.disconnect()
        observedRoot?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        observedRoot = null
        hosts.clear()
        node.discardDisplayList()
        discardStill()
        bitmap?.recycle()
        bitmap = null
    }

    companion object {
        private const val TAG = "HomeBackdrop"

        /** How often a captured live wallpaper is taken again while the launcher is in front. */
        private const val CAPTURE_INTERVAL_MS = 500L

        /** How long surfaces wait for the capture service before they stop waiting. */
        private const val CONNECT_TIMEOUT_MS = 3_000L
        private const val RELEASE_GRACE_MS = 3_000L

        /** Glass surfaces over the home wallpaper that draw slices of the backdrop. */
        private val HOME_SURFACES = listOf(
            GlassSurface.WALLPAPER,
            GlassSurface.DOCK,
            GlassSurface.SEARCH,
            GlassSurface.FOLDERS,
        )

        private var current: HomeBackdrop? = null

        /** The backdrop of the running launcher, or null when none is in use. */
        @JvmStatic
        fun current(): HomeBackdrop? = current

        /**
         * Starts a backdrop for [launcher], replacing any previous one, when something uses it:
         * a glass surface over the home wallpaper, or the depth blur behind the drawer, folders
         * and widget picker. [depthRadiusPx] is that depth blur's radius, 0 when there is none.
         * The depth blur is Glass & blur's drawer surface, so there is none with it off.
         */
        @JvmStatic
        fun start(launcher: Context, depthRadiusPx: Int): HomeBackdrop? {
            current?.destroy()
            current = null
            val prefs = PreferenceManager.getInstance(launcher)
            if (!prefs.glassBlurEnabled.get() && depthRadiusPx <= 0) return null
            val homeGlass = HOME_SURFACES.firstNotNullOfOrNull { prefs.glassConfigFor(it) }
            // Without compositor blur, every glass surface (popups and folder panels too) draws
            // its wallpaper from the copy; see GlassDrawable's fallback.
            val fallback = !deviceHasWindowBlur(launcher) || useGlassFallback(launcher)
            val anyGlass = if (fallback) GlassSurface.entries.firstNotNullOfOrNull { prefs.glassConfigFor(it) } else null
            val depthRadius = depthRadiusPx
            // With Glass & blur on, its radius drives the depth blur too, so they match.
            val radius = (homeGlass ?: anyGlass)?.let { it.radiusDp * launcher.resources.displayMetrics.density }
                ?: depthRadius.takeIf { it > 0 }?.toFloat()
                ?: return null
            return HomeBackdrop(launcher, radius, coversDepth = depthRadius > 0).also {
                current = it
                it.start()
            }
        }

        /**
         * Whether this device can blur behind windows at all (API 31+, supported by the ROM).
         * Battery saver only pauses it, so it doesn't count here.
         */
        @JvmStatic
        fun deviceHasWindowBlur(context: Context): Boolean {
            return try {
                android.view.CrossWindowBlurListeners.CROSS_WINDOW_BLUR_SUPPORTED
            } catch (t: Throwable) {
                context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
            }
        }

        @JvmStatic
        fun stop(backdrop: HomeBackdrop?) {
            if (backdrop == null) return
            backdrop.destroy()
            if (current === backdrop) current = null
        }

        /** Whether the backdrop draws the home wallpaper blur, so the compositor needn't. */
        @JvmStatic
        fun drawsHomeWallpaper(): Boolean = current?.let { it.coversWallpaper && it.isReady && it.isShown } == true

        /**
         * Whether the backdrop draws the depth blur (drawer, folders, widget picker), so the
         * compositor needn't. Not in recents, where an app may be behind the launcher.
         */
        @JvmStatic
        fun drawsDepthBlur(): Boolean = current?.let { it.coversDepth && it.isReady && it.isShown } == true

        /** Called by the depth controller with the depth blur progress, 0 to 1. */
        @JvmStatic
        fun onDepthBlur(progress: Float) {
            current?.onDepth?.invoke(progress)
        }

        /** The last offset applied to the system wallpaper, for a backdrop that starts later. */
        private var lastWallpaperOffset = 0.5f

        /** The last zoom applied to the system wallpaper, for a backdrop that starts later. */
        private var lastWallpaperZoom = 0f

        /**
         * The system wallpaper's scale at zoom 0 (config_wallpaperMaxScale, 1.1 on AOSP). 1 when
         * the platform doesn't say, which means no zoom.
         */
        private val maxWallpaperScale: Float by lazy {
            try {
                val res = android.content.res.Resources.getSystem()
                val id = res.getIdentifier("config_wallpaperMaxScale", "dimen", "android")
                if (id != 0) res.getFloat(id).takeIf { it >= 1f } ?: 1f else 1f
            } catch (t: Throwable) {
                1f
            }
        }

        /** The zoom the launcher just applied to the system wallpaper, 0 to 1. Main thread. */
        @JvmStatic
        fun onWallpaperZoom(zoom: Float) {
            if (zoom.isNaN()) return
            lastWallpaperZoom = zoom
            current?.setWallpaperZoom(zoom)
        }

        /**
         * The offset the launcher just applied to the system wallpaper, including its animation
         * when the page count changes. Main thread.
         */
        @JvmStatic
        fun onWallpaperOffset(offset: Float) {
            if (offset.isNaN()) return
            lastWallpaperOffset = offset
            current?.setWallpaperOffset(offset)
        }

        /** Called when the system turns window blur off or on, for example with battery saver. */
        @JvmStatic
        fun notifyWindowBlurChanged() {
            current?.onWindowBlurChanged()
        }
    }
}
