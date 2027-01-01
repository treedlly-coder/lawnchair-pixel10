package app.lawnchair.blur

import app.lawnchair.preferences.PreferenceManager

enum class GlassSurface { WALLPAPER, DOCK, SEARCH, FOLDERS }
class Config(val radiusDp: Int = 12)
fun PreferenceManager.glassConfigFor(surface: GlassSurface): Config? = Config()
fun isLiveWallpaper(refresh: Boolean) = true
fun hasCompositorBlur() = false
fun useGlassFallback(context: Any) = true

object GlassPowerSave {
    var saving = false
    fun isOn(context: Any) = saving
}

class Buffer : AutoCloseable {
    var closed = false

    override fun close() {
        check(!closed) { "Buffer closed twice" }
        closed = true
    }
}

object LiveWallpaperCapture {
    var allowed = true
    var isConnected = false
    var binding = false
    var disconnects = 0
    private var listener: Runnable? = null
    fun canCapture(context: Any) = allowed
    fun connect(context: Any) { binding = true }
    fun cancelPendingBind() { if (!isConnected) binding = false }
    fun connected() {
        check(binding)
        isConnected = true
        notifyChanged()
    }
    fun disconnect() {
        if (!binding) return
        disconnects++
        binding = false
        isConnected = false
        notifyChanged()
    }
    fun notifyChanged() { listener?.run() }
    fun addListener(cb: Runnable) { listener = cb }
    fun removeListener(cb: Runnable) { if (listener === cb) listener = null }
    fun capture(width: Int): android.graphics.Bitmap? = android.graphics.Bitmap()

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
