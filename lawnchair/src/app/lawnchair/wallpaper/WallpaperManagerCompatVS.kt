package app.lawnchair.wallpaper

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import app.lawnchair.wallpaper.WallpaperColorsCompat.Companion.HINT_SUPPORTS_DARK_TEXT
import app.lawnchair.wallpaper.WallpaperColorsCompat.Companion.HINT_SUPPORTS_DARK_THEME

internal class WallpaperManagerCompatVS(context: Context) : WallpaperManagerCompat(context) {

    override var wallpaperColors: WallpaperColorsCompat? = null
        private set

    init {
        wallpaperManager.addOnColorsChangedListener(
            { colors, which ->
                if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                    update(colors)
                    notifyChange()
                }
            },
            Handler(Looper.getMainLooper()),
        )
        update(wallpaperManager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM))
    }

    private fun update(colors: WallpaperColors?) {
        // The callback already delivers the matching hints. Avoid a second Binder transaction.
        wallpaperColors = colors?.let {
            val flags = it.colorHints
            var hints = 0
            if (flags and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0) hints = hints or HINT_SUPPORTS_DARK_TEXT
            if (flags and WallpaperColors.HINT_SUPPORTS_DARK_THEME != 0) hints = hints or HINT_SUPPORTS_DARK_THEME
            WallpaperColorsCompat(it.primaryColor.toArgb(), hints)
        }
    }
}
