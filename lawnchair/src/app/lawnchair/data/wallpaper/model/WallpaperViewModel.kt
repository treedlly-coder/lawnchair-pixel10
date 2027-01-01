package app.lawnchair.data.wallpaper.model

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lawnchair.data.wallpaper.Wallpaper
import app.lawnchair.util.MainThreadInitializedObject
import app.lawnchair.data.wallpaper.service.WallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WallpaperViewModel private constructor(application: Application) : AndroidViewModel(application) {
    private val service = WallpaperService.INSTANCE.get(application)

    /** The most recently used wallpapers, or null while they are being loaded. */
    val wallpapers: StateFlow<List<Wallpaper>?>
        field = MutableStateFlow<List<Wallpaper>?>(null)

    private val mutex = Mutex()

    init {
        loadTopWallpapers()
    }

    fun loadTopWallpapers() {
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                wallpapers.value = service.loadTopWallpapers()
            }
        }
    }

    suspend fun updateWallpaperRank(wallpaper: Wallpaper) {
        mutex.withLock {
            service.updateWallpaperRank(wallpaper)
            wallpapers.value = service.loadTopWallpapers()
        }
    }

    companion object {
        @JvmField
        val INSTANCE = MainThreadInitializedObject {
            WallpaperViewModel(it.applicationContext as Application)
        }
    }
}
