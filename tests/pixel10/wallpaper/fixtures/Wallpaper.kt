package android.app

object WallpaperManager {
    fun interface OnColorsChangedListener { fun onColorsChanged(colors: Any?, which: Int) }
    const val FLAG_SYSTEM = 1
    fun getInstance(context: Any) = this
    fun addOnColorsChangedListener(cb: OnColorsChangedListener, handler: Any) {}
    fun removeOnColorsChangedListener(cb: OnColorsChangedListener) {}
    val wallpaperInfo: Any? = this
    val drawable: WallpaperManager? = null
    val intrinsicWidth = 1080
    val intrinsicHeight = 2424
    fun setBounds(l: Int, t: Int, r: Int, b: Int) {}
    fun draw(canvas: Any) {}
}
