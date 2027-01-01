package app.lawnchair.theme.blur

import app.lawnchair.util.PixelHaptics
import com.google.android.msdl.data.model.FeedbackLevel
import com.google.android.msdl.domain.MSDLPlayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Looper
import android.view.Choreographer
import android.view.Choreographer.Companion.tick
import app.lawnchair.blur.GlassPowerSave
import app.lawnchair.blur.LiveWallpaperCapture as Capture

private val ui get() = Looper.ui
private val worker get() = Looper.worker

private class Session : LiveWallpaperStream.Listener {
    var first = 0
    var updates = 0
    var failures = 0
    var fps = 0
    var settingReads = 0
    val stream = LiveWallpaperStream(1080, 2424, .2f, 3f, {
        settingReads++
        fps
    }, this)

    override fun onFirstFrame() { first++ }
    override fun onFrame() { updates++ }
    override fun onFailed() { failures++ }

    fun start() {
        stream.resume()
        worker.drain()
    }

    fun stop() {
        stream.stop()
        stream.stop()
        stream.resume()
        worker.drain()
        ui.drain()
        check(worker.quitting && Choreographer.isIdle())
        check(Capture.buffers.all { it.closed } && Bitmap.frames.all { it.recycled })
        check(!RenderNode.last.hasDisplayList())
        Capture.fail = false
        Bitmap.wrapError = false
    }
}

private fun lifecycle() = with(Session()) {
    start()
    start()
    check(settingReads == 1)
    val attempts = Capture.attempts
    tick(100)
    tick(130)
    tick(170)
    check(Capture.attempts == attempts + 1 && ui.queue.size == 1 && first == 0)
    ui.drain()
    check(first == 1 && updates == 0)
    val initial = Bitmap.frames.last()
    val node = RenderNode.last
    node.discardDisplayList()
    val canvas = Canvas()
    stream.draw(canvas, 1080f, 2424f)
    check(canvas.drawn === initial && node.recordings == 2)

    tick(200)
    ui.drain()
    check(initial.recycled && first == 1 && updates == 1)
    val shown = Bitmap.frames.last()
    tick(220)
    val dropped = Bitmap.frames.last()
    stream.pause()
    worker.drain()
    ui.drain()
    check(dropped.recycled && !shown.recycled && updates == 1)
    val before = Capture.attempts
    tick(300)
    check(Capture.attempts == before)

    fps = 30
    start()
    tick(400)
    ui.drain()
    tick(408)
    ui.drain()
    check(settingReads == 2 && shown.recycled && updates == 2 && first == 1)
    tick(450)
    val pending = Bitmap.frames.last()
    stop()
    check(pending.recycled && updates == 2)
    val blank = Canvas()
    stream.draw(blank, 1f, 1f)
    check(blank.drawn == null)
    println("PASS: backpressure, draw, re-record, pause, new cadence and teardown")
}

private fun staleResults() = with(Session()) {
    start()
    val before = Bitmap.frames.size
    // Simulate main-thread changes while capture or wrapping is in flight.
    val restart = {
        stream.pause()
        stream.resume()
    }
    Capture.duringCapture = restart
    tick(100)
    Capture.duringCapture = null
    worker.drain()
    ui.drain()
    check(first == 0 && Capture.buffers.last().closed && Bitmap.frames.size == before)
    Bitmap.duringWrap = restart
    tick(150)
    Bitmap.duringWrap = null
    worker.drain()
    ui.drain()
    check(first == 0 && Bitmap.frames.last().recycled && Capture.buffers.last().closed)
    tick(180)
    ui.drain()
    check(first == 1)
    stop()
    println("PASS: late capture reply and stale bitmap discarded")
}

private fun stopDuringCapture() = with(Session()) {
    start()
    tick(100)
    ui.drain()
    val delivered = Bitmap.frames.last()
    Capture.duringCapture = stream::stop
    tick(120)
    Capture.duringCapture = null
    stop()
    check(delivered.recycled && first == 1 && updates == 0 && failures == 0)
    println("PASS: stop during capture releases displayed frame and late buffer")
}

private fun retryAndFallback() = with(Session()) {
    start()
    Capture.fail = true
    val before = Capture.attempts
    tick(100)
    tick(150)
    check(Capture.attempts == before + 1)
    tick(2101)
    check(ui.queue.size == 1)
    stream.pause()
    start()
    ui.drain()
    check(failures == 0)
    tick(2400)
    tick(4501)
    ui.drain()
    tick(7000)
    ui.drain()
    check(failures == 1)
    stop()
    println("PASS: retry backoff, cancelled failure, single timeout fallback")
}

private fun invalidBuffer() = with(Session()) {
    start()
    Bitmap.wrapError = true
    tick(100)
    tick(2101)
    ui.drain()
    check(failures == 1 && first == 0)
    stop()
    println("PASS: invalid hardware buffers closed before fallback")
}

private fun droppedFirstFrame() = with(Session()) {
    start()
    tick(100)
    stream.pause()
    worker.drain()
    ui.drain()
    check(first == 0)
    Capture.fail = true
    start()
    tick(200)
    tick(2301)
    ui.drain()
    check(failures == 1) { "Dropped first frame suppressed the next session's timeout" }
    stop()
    println("PASS: timeout after pause with first frame still pending")
}

private fun queuedVsync() = with(Session()) {
    start()
    Capture.fail = true
    tick(100)
    val attempts = Capture.attempts
    stream.pause()
    stream.resume()
    // A callback from the previous session runs before the worker drains pause/resume.
    tick(2200)
    worker.drain()
    ui.drain()
    check(Capture.attempts == attempts && failures == 0) { "Stale vsync crossed sessions" }
    Capture.fail = false
    tick(2300)
    ui.drain()
    check(first == 1 && failures == 0)
    stop()
    println("PASS: stale vsync cannot capture or inherit a previous timeout")
}

private fun backdropBinding() {
    val home = checkNotNull(HomeBackdrop.start(Context(), 8))
    val initial = Capture.disconnects
    home.onResume()
    check(Capture.binding && home.isLoading)
    repeat(5) { Capture.notifyChanged() }
    check(ui.timers.size == 1) { "Only one timeout may be queued per bind" }
    ui.expire()
    check(!Capture.binding && !home.isLoading && ui.timers.isEmpty())
    home.onPause()
    home.onResume()
    check(Capture.binding && home.isLoading && ui.timers.size == 1)
    // A pending bind can lose permission before delivering even its first frame.
    Capture.allowed = false
    Capture.notifyChanged()
    check(!Capture.binding && !home.isLoading && ui.timers.isEmpty())
    check(Capture.disconnects == initial + 1)
    Capture.allowed = true
    Capture.notifyChanged()
    Capture.connected()
    worker.drain()
    tick(100)
    ui.drain()
    check(home.isReady && ui.timers.isEmpty())
    val frame = Bitmap.frames.last()
    tick(115) // queued for delivery
    val queued = Bitmap.frames.last()
    Capture.allowed = false
    Capture.notifyChanged()
    ui.drain()
    worker.drain()
    check(Capture.disconnects == initial + 2 && !home.isReady && !Capture.binding)
    check(queued.recycled && frame.recycled && worker.quitting && Choreographer.isIdle())
    HomeBackdrop.stop(home)
    Capture.allowed = true
    println("PASS: real backdrop cancels pending and active binds on revocation, releases frames")
}

private fun backgroundRelease() {
    val home = checkNotNull(HomeBackdrop.start(Context(), 8))
    home.onResume()
    Capture.connected()
    worker.drain()
    tick(100)
    ui.drain()
    val frame = Bitmap.frames.last()
    home.onPause()
    home.onPause()
    worker.drain()
    check(ui.timers.size == 1 && !frame.recycled && Choreographer.isIdle())
    home.onResume()
    worker.drain()
    ui.expire()
    check(Capture.isConnected && !frame.recycled && home.isReady)
    home.isShown = false
    ui.expire()
    worker.drain()
    check(!home.isReady && frame.recycled && !Capture.binding && worker.quitting)
    home.isShown = true
    Capture.connected()
    worker.drain()
    tick(200)
    ui.drain()
    check(home.isReady)
    GlassPowerSave.saving = true
    HomeBackdrop.notifyWindowBlurChanged()
    worker.drain()
    check(!Capture.binding && !home.isReady && worker.quitting && Choreographer.isIdle())
    GlassPowerSave.saving = false
    HomeBackdrop.notifyWindowBlurChanged()
    check(Capture.binding)
    HomeBackdrop.stop(home)
    ui.expire()
    check(!Capture.binding && ui.timers.isEmpty())
    check(Capture.buffers.all { it.closed } && Bitmap.frames.all { it.recycled })
    println("PASS: background grace, cancelled release, saver shutdown and foreground reconnect")
}

private fun nativeHaptics() {
    for (level in FeedbackLevel.entries) {
        val view = android.view.View()
        MSDLPlayer.SYSTEM_FEEDBACK_LEVEL = level
        PixelHaptics.gestureEnd(view)
        PixelHaptics.drawer(view, swipe = true)
        PixelHaptics.drawer(view, swipe = false)
        val expected = when (level) {
            FeedbackLevel.NO_FEEDBACK -> emptyList()
            FeedbackLevel.MINIMAL, FeedbackLevel.DEFAULT -> listOf(1, 2)
            FeedbackLevel.EXPRESSIVE -> listOf(1, 2, 3)
        }
        check(view.feedback == expected)
    }
    println("PASS: gesture and drawer feedback for all four levels, including disabled")
}

fun main() {
    nativeHaptics()
    lifecycle()
    staleResults()
    stopDuringCapture()
    retryAndFallback()
    invalidBuffer()
    droppedFirstFrame()
    queuedVsync()
    backdropBinding()
    backgroundRelease()
}
