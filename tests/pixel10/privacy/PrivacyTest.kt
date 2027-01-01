import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import app.lawnchair.LawnchairApp
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.backup.LawnchairBackup.Companion.INCLUDE_LAYOUT_AND_SETTINGS as LAYOUT
import app.lawnchair.backup.LawnchairBackup.Companion.INCLUDE_WALLPAPER as WALLPAPER
import app.lawnchair.blur.IWallpaperCapture
import app.lawnchair.blur.LiveWallpaperCapture
import app.lawnchair.data.AppDatabase
import app.lawnchair.preferences.PreferenceManager
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import rikka.shizuku.Shizuku

private suspend fun backup(context: Context) {
    val screen = Bitmap("preview".toByteArray())
    val db = context.getDatabasePath("live.db")
    val original = db.readBytes()
    val prefs = context.getDatabasePath("preferences").apply { writeText("personal") }
    val pending = context.filesDir.resolve("pending_restore")
    val ready = pending.resolve("ready")
    val wall = context.root.resolve("wall.zip")
    LawnchairBackup.create(context, WALLPAPER, screen, wall)
    check(AppDatabase.calls == 0)
    ZipFile(wall).use { zip ->
        check(zip.entries().asSequence().map { it.name }.toSet() == setOf("info.pb", "wallpaper.png"))
    }
    val combined = context.root.resolve("combined.zip")
    LawnchairBackup.create(context, LAYOUT or WALLPAPER, screen, combined)
    check(AppDatabase.calls == 1)
    suspend fun restore(file: File, selection: Int) {
        val archive = LawnchairBackup(context, file)
        archive.readInfoAndPreview()
        archive.restore(selection)
    }
    for (file in listOf(wall, combined)) {
        WallpaperManager.last = null
        restore(file, WALLPAPER)
        check(WallpaperManager.last?.bytes?.decodeToString() == "wall")
        check(!pending.exists() && db.readBytes().contentEquals(original) && prefs.readText() == "personal")
    }

    // Missing DB and corrupt DataStore must fail before publishing ready or changing wallpaper.
    for (badSettings in listOf(false, true)) {
        val broken = context.root.resolve("invalid.zip")
        ZipOutputStream(broken.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("info.pb"))
            zip.write(LAYOUT or WALLPAPER)
            zip.putNextEntry(ZipEntry("wallpaper.png"))
            zip.write(1)
            if (badSettings) {
                zip.putNextEntry(ZipEntry("launcher.db"))
                zip.write(original)
                zip.putNextEntry(ZipEntry("preferences.preferences_pb"))
                zip.write(255)
            }
        }
        WallpaperManager.last = null
        check(runCatching { restore(broken, LAYOUT or WALLPAPER) }.isFailure)
        check(!ready.exists() && WallpaperManager.last == null)
    }

    // Simulate the previous version publishing an incomplete staged restore.
    pending.resolve("launcher.db").delete()
    ready.writeText("old")
    LawnchairBackup.applyPendingRestore(context)
    check(!ready.exists() && db.readBytes().contentEquals(original) && prefs.readText() == "personal")

    restore(combined, LAYOUT)
    check(ready.isFile && WallpaperManager.last == null)
    val blocked = context.filesDir.resolve("pending_restore_finish.pb")
    check(blocked.mkdir())
    blocked.resolve("busy").writeText("busy")
    LawnchairBackup.applyPendingRestore(context)
    check(ready.isFile && db.readBytes().contentEquals(original))
    check(blocked.deleteRecursively())
    LawnchairBackup.applyPendingRestore(context)
    check(!ready.exists() && context.getDatabasePath("restored.db").readBytes().contentEquals(original))
}

private fun binding(context: Context) {
    LawnchairApp.instance = context
    val name = ComponentName("demo", "service")
    val binder = IWallpaperCapture()
    LiveWallpaperCapture.connect(context)
    val first = Shizuku.request
    PreferenceManager.enabled = false
    LiveWallpaperCapture.disconnect()
    check(Shizuku.unbound === first)
    first.onServiceConnected(name, binder)
    check(!LiveWallpaperCapture.isConnected)
    PreferenceManager.enabled = true
    LiveWallpaperCapture.connect(context)
    val second = Shizuku.request
    first.onServiceConnected(name, binder)
    check(!LiveWallpaperCapture.isConnected)
    second.onServiceConnected(name, binder)
    first.onServiceDisconnected(name)
    check(LiveWallpaperCapture.isConnected)
    LiveWallpaperCapture.disconnect()
    check(Shizuku.unbound === second && !LiveWallpaperCapture.isConnected)
    LiveWallpaperCapture.connect(context)
    Shizuku.allowed = false
    Shizuku.request.onServiceConnected(name, binder)
    check(!LiveWallpaperCapture.isConnected && Shizuku.unbound === Shizuku.request)
}

suspend fun main(args: Array<String>) {
    val context = Context(File(args.single()))
    backup(context)
    binding(context)
    println("PASS backup selection, incomplete restore, retry, binding cancellation and permission revocation")
}
