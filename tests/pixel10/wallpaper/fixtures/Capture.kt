package app.lawnchair.blur

class Buffer : AutoCloseable {
    var closed = false

    override fun close() {
        check(!closed) { "Buffer closed twice" }
        closed = true
    }
}

object LiveWallpaperCapture {
    val buffers = mutableListOf<Buffer>()
    var attempts = 0
    var fail = false
    var duringCapture: (() -> Unit)? = null

    fun captureFrame(width: Int, height: Int, scale: Float): Buffer? {
        attempts++
        duringCapture?.invoke()
        if (fail) return null
        return Buffer().also { buffers += it }
    }
}
