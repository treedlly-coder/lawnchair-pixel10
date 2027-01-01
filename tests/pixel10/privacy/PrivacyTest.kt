import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import app.lawnchair.LawnchairApp
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.backup.LawnchairBackup.Companion.INCLUDE_LAYOUT_AND_SETTINGS as LAYOUT
import app.lawnchair.backup.LawnchairBackup.Companion.INCLUDE_WALLPAPER as WALLPAPER
import app.lawnchair.backup.LawnchairBackup.StartupAction
import app.lawnchair.backup.LocalProfileBackup
import app.lawnchair.backup.UnavailableBackupProfile
import app.lawnchair.blur.IWallpaperCapture
import app.lawnchair.blur.LiveWallpaperCapture
import app.lawnchair.data.AppDatabase
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.ui.preferences.destinations.editableHiddenKeys
import app.lawnchair.ui.preferences.destinations.updatedHiddenApps
import app.lawnchair.util.App
import com.android.launcher3.model.ModelDbController.LocalRestore
import com.android.launcher3.provider.RestoreDbTask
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

    // A valid-looking table from an unsupported schema must not replace a live layout.
    for (name in listOf("future.db", "zero.db")) {
        val invalid = context.root.resolve("unsupported.zip")
        val candidate = context.root.resolve(name)
        ZipOutputStream(invalid.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("info.pb"))
            zip.write(LAYOUT or WALLPAPER)
            zip.putNextEntry(ZipEntry("wallpaper.png"))
            zip.write(1)
            zip.putNextEntry(ZipEntry("launcher.db"))
            zip.write(candidate.readBytes())
        }
        WallpaperManager.last = null
        check(runCatching { restore(invalid, LAYOUT or WALLPAPER) }.isFailure)
        check(!ready.exists() && WallpaperManager.last == null)
        restore(combined, LAYOUT)
        check(ready.exists())
        candidate.copyTo(pending.resolve("launcher.db"), overwrite = true)
        LawnchairBackup.applyPendingRestore(context)
        check(!ready.exists() && db.readBytes().contentEquals(original) && prefs.readText() == "personal")
    }
    println("PASS reject future/zero SQLite schema before staging and again before swap, valid empty layout accepted")
    pending.mkdirs()
    // Simulate the previous version publishing an incomplete staged restore.
    pending.resolve("launcher.db").delete()
    ready.writeText("old")
    LawnchairBackup.applyPendingRestore(context)
    check(!ready.exists() && db.readBytes().contentEquals(original) && prefs.readText() == "personal")

    // A DB can have all the position columns yet be unusable by the restore task.
    pending.mkdirs()
    context.root.resolve("incomplete.db").copyTo(pending.resolve("launcher.db"))
    ready.writeText("incomplete")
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

private suspend fun profiles(root: File) {
    val context = Context(root.resolve("profiles"))
    val db = context.getDatabasePath("live.db")
    db.parentFile.mkdirs()
    root.resolve("profiles.db").copyTo(db)
    val original = db.readBytes()
    val archive = context.root.resolve("multi.zip")
    LawnchairBackup.create(context, LAYOUT or WALLPAPER, Bitmap(byteArrayOf(1)), archive)
    val copy = LawnchairBackup(context, archive)
    copy.readInfoAndPreview()
    val pending = context.filesDir.resolve("pending_restore")
    db.writeText("do not replace")
    val users = context.users
    val ids = users.ids
    WallpaperManager.last = null
    suspend fun reject(file: LawnchairBackup = copy) {
        val error = runCatching { file.restore(LAYOUT or WALLPAPER) }.exceptionOrNull()
        check(error is UnavailableBackupProfile) { "Unexpected profile result: $error" }
        check(!pending.resolve("ready").exists() && WallpaperManager.last == null)
        check(db.readText() == "do not replace")
    }
    val foreign = Context(root.resolve("other-install"))
    // Same serials on another phone are not evidence of the same profiles.
    reject(LawnchairBackup(foreign, archive).apply { readInfoAndPreview() })
    val legacy = context.root.resolve("untagged.zip")
    ZipOutputStream(legacy.outputStream()).use { out ->
        out.putNextEntry(ZipEntry("info.pb"))
        copy.info.writeTo(out)
        out.putNextEntry(ZipEntry("launcher.db"))
        out.write(original)
    }
    reject(LawnchairBackup(context, legacy).apply { readInfoAndPreview() })
    users.quiet = setOf(10)
    reject()
    users.quiet = emptySet()
    users.locked = setOf(12)
    reject()
    users.locked = emptySet()
    users.denied = true
    reject()
    users.denied = false
    users.ids = ids - 12
    reject()
    users.ids = ids + (10 to 47L) // Reusing a user handle does not reuse its serial.
    reject()
    users.ids = ids + (0 to 9L)
    reject()
    users.ids = ids

    // Recheck a valid staged copy at startup, before touching live data.
    copy.restore(LAYOUT)
    users.locked = setOf(12)
    LawnchairBackup.applyPendingRestore(context)
    check(db.readText() == "do not replace" && !pending.exists())
    users.locked = emptySet()
    copy.restore(LAYOUT)
    pending.resolve(LocalProfileBackup.PROOF).writeBytes(ByteArray(32))
    LawnchairBackup.applyPendingRestore(context)
    check(db.readText() == "do not replace" && !pending.exists())

    copy.restore(LAYOUT)
    LawnchairBackup.applyPendingRestore(context)
    check(context.getDatabasePath("restored.db").renameTo(db))
    LawnchairBackup.finishPendingRestore(context)
    check(RestoreDbTask.localCalls == 1 && !context.filesDir.resolve("restore_swap").exists())
    check(db.readBytes().contentEquals(original))
    println("PASS local owner + work + private profiles, foreign/legacy ZIP, serial reuse, lock and recheck")
}

private suspend fun swapRecovery(root: File) {
    val context = Context(root.resolve("swap"))
    val db = context.getDatabasePath("live.db")
    db.parentFile.mkdirs()
    root.resolve("profiles.db").copyTo(db)
    val archive = context.root.resolve("layout.zip")
    LawnchairBackup.create(context, LAYOUT, Bitmap(byteArrayOf(1)), archive)
    val copy = LawnchairBackup(context, archive).apply { readInfoAndPreview() }
    val swap = context.filesDir.resolve("restore_swap")
    val wal = context.getDatabasePath("live.db-wal")
    val shm = context.getDatabasePath("live.db-shm")
    val grid = context.getDatabasePath("launcher_other.db")
    val settings = context.getDatabasePath("preferences")
    val finish = context.filesDir.resolve("pending_restore_finish.pb")
    val started = File(finish.path + ".started")
    val prefs = context.root.resolve("shared_prefs/prefs.xml")
    db.writeText("old layout")
    settings.writeText("old settings")
    wal.writeText("old wal")
    suspend fun prepare() {
        copy.restore(LAYOUT)
        LawnchairBackup.applyPendingRestore(context)
        check(!db.exists() && !settings.exists() && !wal.exists() && finish.isFile)
        check(swap.resolve("databases/live.db").readText() == "old layout")
        // ModelDbController may have renamed restored.db and written new SQLite sidecars.
        check(context.getDatabasePath("restored.db").renameTo(grid))
        settings.writeText("new settings")
        prefs.parentFile.mkdirs()
        prefs.writeText("new grid")
        wal.writeText("new wal")
        shm.writeText("new shm")
    }
    fun finish(expected: StartupAction) {
        check(LawnchairBackup.finishPendingRestore(context) == expected)
        check(LocalRestore.opened == LocalRestore.closed && LocalRestore.closed == RestoreDbTask.localCalls)
    }
    fun restart() {
        LawnchairBackup.applyPendingRestore(context)
        finish(StartupAction.CONTINUE)
        check(db.readText() == "old layout" && settings.readText() == "old settings")
        check(wal.readText() == "old wal" && !shm.exists() && !grid.exists())
        check(!finish.exists() && !started.exists() && !swap.exists() && !prefs.exists())
    }
    prepare()
    restart() // Process death before finish.
    prepare()
    val unknown = swap.resolve("unknown")
    check(unknown.mkdir())
    unknown.resolve("unmapped").writeText("retain")
    LawnchairBackup.applyPendingRestore(context)
    finish(StartupAction.WAIT_FOR_RETRY)
    check(unknown.resolve("unmapped").readText() == "retain" && grid.isFile)
    check(swap.resolve("databases/live.db").readText() == "old layout")
    check(unknown.deleteRecursively())
    restart()
    println("PASS unknown rollback directory blocks cleanup without dropping originals")
    prepare()
    check(finish.renameTo(started))
    restart() // Process death while opening the restored database.
    prepare()
    RestoreDbTask.result = false
    finish(StartupAction.RESTART_FOR_ROLLBACK)
    check(grid.isFile && !db.exists() && swap.exists() && started.isFile)
    RestoreDbTask.result = true
    restart() // Roll back on the automatic restart, before the first edit.
    db.writeText("edit after recovery")
    LawnchairBackup.applyPendingRestore(context)
    finish(StartupAction.CONTINUE)
    check(db.readText() == "edit after recovery")
    db.writeText("old layout")

    prepare()
    RestoreDbTask.throwOnVerify = true
    finish(StartupAction.RESTART_FOR_ROLLBACK)
    RestoreDbTask.throwOnVerify = false
    // An undeletable finish record blocks rollback. Never request a second automatic restart.
    check(started.delete() && started.mkdir())
    started.resolve("busy").writeText("busy")
    repeat(2) {
        LawnchairBackup.applyPendingRestore(context)
        finish(StartupAction.WAIT_FOR_RETRY)
        check(swap.resolve("databases/live.db").readText() == "old layout" && grid.isFile)
    }
    check(started.deleteRecursively())
    restart() // User retries after resolving the storage problem.

    prepare()
    check(finish.delete()) // A missing finish record must not allow access to the provisional DB.
    finish(StartupAction.RESTART_FOR_ROLLBACK)
    restart()
    prepare()
    check(grid.renameTo(context.getDatabasePath("restored.db")))
    finish(StartupAction.RESTART_FOR_ROLLBACK) // A successful check on the wrong DB is not a commit.
    check(swap.exists() && started.isFile)
    restart()
    prepare()
    finish(StartupAction.CONTINUE)
    check(!swap.exists() && !finish.exists() && !started.exists())
    grid.writeText("edit after commit")
    LawnchairBackup.applyPendingRestore(context)
    LawnchairBackup.finishPendingRestore(context)
    check(grid.readText() == "edit after commit" && settings.readText() == "new settings")
    check(!db.exists())
    // Legacy finish records have no originals to roll back to.
    started.writeText("interrupted")
    finish(StartupAction.CONTINUE)
    check(!started.exists() && grid.readText() == "edit after commit")
    println("PASS restore rollback, one-shot restart, manual retry, close on success/false/throw, edits and SQLite sidecars")
}

private fun hidden(context: Context) {
    val rows = listOf(App(0), App(10), App(12))
    val hidden = rows.map { it.key.toString() }.toSet() + "missing/#0"
    fun reset() = hidden - editableHiddenKeys(context, rows)
    check(reset() == setOf("missing/#0"))
    val visible = checkNotNull(updatedHiddenApps(context, hidden, rows[1].key, false))
    check(visible == hidden - "example/#10")
    check(updatedHiddenApps(context, visible, rows[1].key, true) == hidden)
    context.users.locked = setOf(12)
    context.users.quiet = setOf(10)
    check(reset() == hidden - "example/#0")
    check(updatedHiddenApps(context, hidden, rows[0].key, false) == hidden - "example/#0")
    check(updatedHiddenApps(context, hidden, rows[1].key, false) == null)
    check(updatedHiddenApps(context, visible, rows[1].key, true) == null)
    check(updatedHiddenApps(context, hidden, rows[2].key, false) == null)
    check(updatedHiddenApps(context, hidden, App(99).key, false) == null)
    context.users.denied = true
    check(reset() == hidden)
    check(updatedHiddenApps(context, hidden, rows[0].key, false) == null)
    println("PASS hidden rows, dialog and reset retain locked, quiet, removed and inaccessible profiles")
}

private fun binding(context: Context) {
    LawnchairApp.instance = context
    val name = ComponentName("demo", "service")
    val binder = IWallpaperCapture()
    LiveWallpaperCapture.connect(context)
    val expired = Shizuku.request
    LiveWallpaperCapture.cancelPendingBind()
    expired.onServiceConnected(name, binder)
    check(Shizuku.unbound === expired && !LiveWallpaperCapture.isConnected)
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
    LiveWallpaperCapture.cancelPendingBind()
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
    profiles(context.root)
    swapRecovery(context.root)
    hidden(context)
    binding(context)
    println("PASS backup selection, incomplete restore, retry, binding cancellation and permission revocation")
}
