package app.lawnchair.theme.blur

/**
 * Worker-thread clock driven by Choreographer, so a display rate change needs no polling or
 * listener. Zero means every delivered vsync. A manual setting is an upper limit over time.
 */
internal class WallpaperCadence(fps: Int) {
    private val interval = if (fps <= 0) 0L else 1_000_000_000L / fps.coerceAtMost(240)
    private var next = 0L

    fun due(now: Long, busy: Boolean): Boolean {
        if (busy || now + 500_000L < next) return false
        // Keep the phase across fractional refresh ratios, skip missed deadlines after a stall.
        next = if (next == 0L || now - next >= interval) now + interval else next + interval
        return true
    }

    fun backOff(now: Long) {
        next = now + 100_000_000L
    }

    // Leave a full 60 Hz frame of slack for the next vsync. At 60/120 fps the immediate
    // Choreographer path stays in use. At 30 fps or during backoff, skip early wakeups.
    fun delayMillis(now: Long): Long = ((next - now) / 1_000_000L - 17L).coerceAtLeast(0)
}
