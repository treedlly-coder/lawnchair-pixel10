package app.lawnchair.data.wallpaper.service

import android.content.Context
import app.lawnchair.data.AppDatabase
import app.lawnchair.data.wallpaper.Wallpaper
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.SafeCloseable
import java.io.File
import javax.inject.Inject

@LauncherAppSingleton
class WallpaperService @Inject constructor(
    @ApplicationContext private val context: Context,
) : SafeCloseable {

    private val dao = AppDatabase.INSTANCE.get(context).wallpaperDao()

    /** Only images saved in this application's private directory by earlier releases are eligible. */
    suspend fun loadTopWallpapers(): List<Wallpaper> {
        val directory = File(context.filesDir, "wallpapers")
        if (!directory.isDirectory) return emptyList()
        return dao.getTopWallpapers().filter { wallpaper ->
            runCatching {
                val image = File(wallpaper.imagePath).canonicalFile
                image.parentFile == directory.canonicalFile && image.isFile && image.canRead()
            }.getOrDefault(false)
        }
    }

    suspend fun updateWallpaperRank(wallpaper: Wallpaper) {
        dao.updateWallpaper(wallpaper.id, rank = 0, timestamp = System.currentTimeMillis())
    }

    override fun close() = Unit

    companion object {
        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getWallpaperService)
    }
}
