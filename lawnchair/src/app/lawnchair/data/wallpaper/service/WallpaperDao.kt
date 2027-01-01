package app.lawnchair.data.wallpaper.service

import androidx.room.Dao
import androidx.room.Query
import app.lawnchair.data.wallpaper.Wallpaper

@Dao
interface WallpaperDao {
    @Query("SELECT * FROM wallpapers ORDER BY timestamp DESC LIMIT 4")
    suspend fun getTopWallpapers(): List<Wallpaper>

    @Query("UPDATE wallpapers SET rank = :rank, timestamp = :timestamp WHERE id = :id")
    suspend fun updateWallpaper(id: Long, rank: Int, timestamp: Long)
}
