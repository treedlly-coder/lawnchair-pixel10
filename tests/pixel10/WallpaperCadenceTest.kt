package app.lawnchair.theme.blur

private const val SECOND = 1_000_000_000L

fun main() {
    for (display in listOf(60, 90, 120)) {
        for (limit in listOf(0, 30, 60, 90, 120)) {
            val clock = WallpaperCadence(limit)
            val frames = (0 until display * 10).count { clock.due(SECOND + it * SECOND / display, false) }
            val expected = 10 * if (limit == 0) display else minOf(limit, display)
            check(frames == expected) { "display=$display cap=$limit frames=$frames expected=$expected" }
        }
    }
    // Switching display modes while in follow mode must not lock in the lower rate.
    val auto = WallpaperCadence(0)
    var now = SECOND
    for (hz in listOf(60, 120, 60)) {
        repeat(hz) {
            check(auto.due(now, false))
            now += SECOND / hz
        }
    }
    val fixed = WallpaperCadence(30)
    check(!fixed.due(now, true))
    check(fixed.due(now, false))
    check(fixed.delayMillis(now) == 16L && fixed.delayMillis(now + SECOND / 60) == 0L)
    check(!fixed.due(now + SECOND / 120, false))
    now += SECOND
    check(fixed.due(now, false))
    check(!fixed.due(now + SECOND / 120, false))
    auto.backOff(now)
    check(auto.delayMillis(now) == 83L)
    check(auto.delayMillis(now + 120_000_000L) == 0L)
    check(!auto.due(now + 90_000_000L, false))
    check(auto.due(now + 100_000_000L, false))
    println("PASS: wallpaper cadence, 15 rate pairs, live display changes, backpressure, stalls and retries")
}
