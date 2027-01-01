package app.lawnchair.preferences

class Preference<T>(private val value: T) { fun get() = value }
object PreferenceManager {
    fun getInstance(context: Any) = this
    val glassBlurEnabled = Preference(true)
    val glassLiveWallpaperFps = Preference(0)
}
