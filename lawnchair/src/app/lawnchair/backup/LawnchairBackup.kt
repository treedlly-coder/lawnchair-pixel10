package app.lawnchair.backup

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.Xml
import android.widget.Toast
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.PreferencesFileSerializer
import app.lawnchair.LawnchairProto.BackupInfo
import app.lawnchair.data.AppDatabase
import app.lawnchair.util.hasFlag
import app.lawnchair.util.scaleDownTo
import app.lawnchair.util.scaleDownToDisplaySize
import app.lawnchair.wallpaper.WallpaperColorsCompat
import app.lawnchair.wallpaper.WallpaperManagerCompat
import com.android.launcher3.BuildConfig
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherFiles
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.model.DatabaseHelper
import com.android.launcher3.model.DeviceGridState
import com.android.launcher3.model.ModelDbController
import com.android.launcher3.provider.RestoreDbTask
import com.google.protobuf.Timestamp
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlSerializer

class LawnchairBackup(
    private val context: Context,
    private val uri: Uri,
) {
    enum class StartupAction { CONTINUE, RESTART_FOR_ROLLBACK, WAIT_FOR_RETRY }

    lateinit var info: BackupInfo
    var screenshot: Bitmap? = null
    var wallpaper: Bitmap? = null

    suspend fun readInfoAndPreview() {
        var tmpScreenshot: Bitmap? = null
        var tmpWallpaper: Bitmap? = null
        readZip(
            mapOf(
                INFO_FILE_NAME to { info = BackupInfo.newBuilder().mergeFrom(it).build() },
                SCREENSHOT_FILE_NAME to { tmpScreenshot = BitmapFactory.decodeStream(it) },
                WALLPAPER_FILE_NAME to { tmpWallpaper = BitmapFactory.decodeStream(it) },
            ),
        )
        val size = max(info.previewWidth, info.previewHeight).coerceAtMost(4000)
        screenshot = tmpScreenshot?.scaleDownTo(size)
        wallpaper = tmpWallpaper?.scaleDownToDisplaySize(context)
    }

    /**
     * Restores the selected contents; the caller then restarts the app.
     *
     * The layout and settings are only staged here. [applyPendingRestore] moves them into place
     * when the app next starts, before anything has read them, like Launcher3's own restore: this
     * process holds them in memory (SharedPreferences, DataStore, open databases) and would write
     * that state back over files restored underneath it, losing e.g. the backup's grid size.
     */
    suspend fun restore(selectedContents: Int) {
        val handlers = mutableMapOf<String, suspend (InputStream) -> Unit>()
        val contents = selectedContents and info.contents
        val stageLayout = contents.hasFlag(INCLUDE_LAYOUT_AND_SETTINGS)
        val restoreWallpaper = contents.hasFlag(INCLUDE_WALLPAPER)
        val stagingDir = pendingRestoreDir(context)
        if (stageLayout) {
            withContext(Dispatchers.IO) {
                // Never mix files from different archives if a previous staging area can't be removed.
                if (!stagingDir.deleteRecursively() || !stagingDir.mkdirs()) {
                    throw IOException("Can't prepare the backup staging directory")
                }
            }
            handlers[LocalProfileBackup.PROOF] = { input ->
                File(stagingDir, LocalProfileBackup.PROOF).writeBytes(input.readNBytes(33))
            }
            getFiles(context, forRestore = true).keys.forEach { name ->
                handlers[name] = { input ->
                    File(stagingDir, name).outputStream().use { out -> input.copyTo(out) }
                }
            }
        }
        var pendingWallpaper: Bitmap? = null
        if (restoreWallpaper) {
            handlers[WALLPAPER_FILE_NAME] = {
                pendingWallpaper = BitmapFactory.decodeStream(it)
            }
        }
        readZip(handlers)
        withContext(Dispatchers.IO) {
            if (stageLayout) {
                if (!opensAsLauncherDb(File(stagingDir, LAUNCHER_DB_FILE_NAME))) {
                    throw IOException("Missing or unreadable launcher database")
                }
                LocalProfileBackup.verify(context, stagingDir)
                // DataStore is read during startup. Reject a corrupt file before replacing it.
                val settings = File(stagingDir, PREFS_DATASTORE_FILE_NAME)
                if (settings.exists()) settings.inputStream().use { PreferencesFileSerializer.readFrom(it) }
                File(stagingDir, INFO_FILE_NAME).outputStream().use { info.writeTo(it) }
            }
            if (restoreWallpaper) {
                val image = pendingWallpaper ?: throw IOException("Missing or unreadable wallpaper")
                WallpaperManager.getInstance(context).setBitmap(image)
            }
            if (stageLayout) {
                // Written last, so only a completely staged restore is ever applied.
                // The marker holds an ID for this restore, see rollBackSwap.
                File(stagingDir, PENDING_RESTORE_READY_FILE_NAME).writeText(UUID.randomUUID().toString())
            }
        }
    }

    private suspend fun readZip(handlers: Map<String, suspend (InputStream) -> Unit>) {
        withContext(Dispatchers.IO) {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")!!
            pfd.use {
                FileInputStream(it.fileDescriptor).use { inStream ->
                    ZipInputStream(inStream).use { zipIs ->
                        var entry: ZipEntry?
                        while (true) {
                            entry = zipIs.nextEntry
                            if (entry == null) break
                            handlers[entry.name]?.invoke(zipIs)
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val BACKUP_VERSION = 1
        private const val PREFS_FILE_NAME = "${LauncherFiles.SHARED_PREFERENCES_KEY}.xml"
        private const val PREFS_DB_FILE_NAME = "preferences"
        private const val PREFS_DATASTORE_FILE_NAME = "preferences.preferences_pb"

        const val INFO_FILE_NAME = "info.pb"
        const val WALLPAPER_FILE_NAME = "wallpaper.png"
        const val SCREENSHOT_FILE_NAME = "screenshot.png"
        const val LAUNCHER_DB_FILE_NAME = "launcher.db"
        const val RESTORED_DB_FILE_NAME = "restored.db"

        private const val TAG = "LawnchairBackup"
        private const val PENDING_RESTORE_DIR_NAME = "pending_restore"
        private const val PENDING_RESTORE_READY_FILE_NAME = "ready"
        private const val PENDING_RESTORE_FINISH_FILE_NAME = "pending_restore_finish.pb"
        private const val RESTORING_SUFFIX = ".restoring"
        private const val STARTED_SUFFIX = ".started"
        private const val FINISH_DONE = "done"
        private const val SWAP_DIR_NAME = "restore_swap"
        private const val SWAP_MOVED_FILE_NAME = "moved"
        private const val SWAP_COMMITTED_FILE_NAME = "committed"
        private const val SWAP_REPLACED_FILE_NAME = "replaced"
        private const val SWAP_STAGING_ID_FILE_NAME = "staging_id"
        private const val SWAP_RETRY_FILE_NAME = "retry"
        private const val SWAP_RETURNED_FILE_NAME = "returned"
        // Only the process that prepared this swap may commit it, after the DB has opened.
        private var preparedSwap: File? = null
        private val SQLITE_SIDE_FILE_SUFFIXES = listOf("-journal", "-wal", "-shm")

        // ModelDbController's record that it created an empty launcher database.
        private const val EMPTY_DATABASE_FLAG = "EMPTY_DATABASE_CREATED"
        private const val WORKSPACE_COLUMNS_PREF = "pref_workspaceColumns"
        private const val WORKSPACE_ROWS_PREF = "pref_workspaceRows"
        private const val HOTSEAT_COLUMNS_PREF = "pref_hotseatColumns"

        const val INCLUDE_LAYOUT_AND_SETTINGS = 1 shl 0
        const val INCLUDE_WALLPAPER = 1 shl 1

        const val MIME_TYPE = "application/zip"
        val EXTRA_MIME_TYPES = arrayOf(MIME_TYPE, "application/x-zip", "application/octet-stream")

        val contentOptions = listOf(
            INCLUDE_LAYOUT_AND_SETTINGS to R.string.backup_content_layout_and_settings,
            INCLUDE_WALLPAPER to R.string.backup_content_wallpaper,
        )

        fun generateBackupFileName(): String {
            val fileName = "PixelChair ${SimpleDateFormat.getDateTimeInstance().format(Date())}"
            return "$fileName.lawnchairbackup"
        }

        fun getFiles(context: Context, forRestore: Boolean): Map<String, File> {
            return mapOf(
                LAUNCHER_DB_FILE_NAME to launcherDbFile(context, forRestore),
                PREFS_FILE_NAME to prefsFile(context),
                PREFS_DB_FILE_NAME to prefsDbFile(context),
                PREFS_DATASTORE_FILE_NAME to prefsDataStoreFile(context),
            )
        }

        /**
         * Moves a restore staged by [restore] into place. Call it when the app starts, before
         * anything reads the launcher's settings or databases, then call [finishPendingRestore]
         * once the app is set up.
         *
         * It's all or nothing. Nothing is replaced unless the staged layout database opens and
         * every staged file was first copied next to its destination. The current files are then
         * moved aside until [finishPendingRestore] verifies the installed database. A failure
         * or process death leaves the originals available for rollback before the next startup.
         */
        fun applyPendingRestore(context: Context) {
            preparedSwap = null
            // Leave a staged restore for later while files from an earlier swap aren't all back.
            val swapSettled = try {
                rollBackSwap(context)
            } catch (t: Throwable) {
                Log.e(TAG, "Couldn't settle an earlier restore; trying again on the next start", t)
                false
            }
            if (!swapSettled) return
            val stagingDir = pendingRestoreDir(context)
            if (!stagingDir.exists()) return
            val replacements = mutableListOf<Pair<File, File>>()
            var retryStaging = false
            try {
                // Without the marker, the restore was interrupted while staging.
                if (!File(stagingDir, PENDING_RESTORE_READY_FILE_NAME).exists()) return
                // Also check restores staged by an older version, before moving any live files.
                if (!opensAsLauncherDb(File(stagingDir, LAUNCHER_DB_FILE_NAME))) {
                    Log.e(TAG, "Not restoring the backup: its launcher database is missing or unreadable")
                    showRestoreFailed(context)
                    return
                }
                // A profile can be locked, removed or replaced between staging and restart.
                // Check again while the original databases and preferences are still untouched.
                LocalProfileBackup.verify(context, stagingDir)
                // This restore replaces whatever an earlier one installed, so that one's finishing
                // records must go first; otherwise they'd act on this one. Wait if they can't.
                if (!clearFinishRecords(context)) {
                    Log.e(TAG, "Couldn't clear an earlier restore's records; trying again on the next start")
                    retryStaging = true
                    return
                }
                val infoFile = File(stagingDir, INFO_FILE_NAME)
                val gridPrefs = gridPreferences(infoFile)
                getFiles(context, forRestore = true).forEach { (name, destination) ->
                    val staged = File(stagingDir, name)
                    val rewritePrefs = name == PREFS_FILE_NAME &&
                        (staged.exists() || gridPrefs.isNotEmpty() || readablePrefsFile(destination) != null)
                    if (!staged.exists() && !rewritePrefs) return@forEach
                    destination.parentFile?.mkdirs()
                    val copy = File(destination.path + RESTORING_SUFFIX)
                    replacements += copy to destination
                    if (rewritePrefs) {
                        // With no preferences in the archive, retain the current settings.
                        val source = staged.takeIf { it.exists() } ?: readablePrefsFile(destination)
                        // A local ZIP must not trigger ModelDbController's platform restore
                        // callback. Widget ID mappings also belong to that specific transfer.
                        rewritePreferences(source, copy, {
                            it in gridPrefs.keys || it == RestoreDbTask.RESTORED_DEVICE_TYPE ||
                                it == RestoreDbTask.APPWIDGET_IDS || it == RestoreDbTask.APPWIDGET_OLD_IDS ||
                                it == EMPTY_DATABASE_FLAG || it.startsWith("$EMPTY_DATABASE_FLAG@")
                        }) {
                            gridPrefs.forEach { (key, value) ->
                                startTag(null, "int")
                                attribute(null, "name", key)
                                attribute(null, "value", value.toString())
                                endTag(null, "int")
                            }
                        }
                    } else {
                        staged.copyTo(copy, overwrite = true)
                    }
                }
                // Move the current files aside: every database, as the restore has always started
                // from clean databases (this also drops stale -wal/-shm/-journal files that SQLite
                // would otherwise apply to the restored ones), and the other files being replaced,
                // with the backup file SharedPreferences would otherwise restore over the new one.
                val databasesDir = databasesDir(context)
                val copies = replacements.map { it.first }.toSet()
                val existing = databasesDir.listFiles() ?: throw IOException("Cannot list databases")
                val current = existing.filterNot { it in copies } +
                    replacements.map { it.second }
                        .filter { it.parentFile != databasesDir }
                        .flatMap { listOf(it, File(it.path + ".bak")) }
                        .filter { it.exists() }
                val swapDir = swapDir(context)
                swapDir.mkdirs()
                // Even with no preferences in either location, DeviceGridState can create them.
                val targets = replacements.map { it.second }.toSet() + prefsFile(context)
                File(swapDir, SWAP_REPLACED_FILE_NAME).writeText(targets.joinToString("\n") { it.path })
                current.forEach { file ->
                    val aside = File(swapDir, "${file.parentFile!!.name}/${file.name}")
                    aside.parentFile!!.mkdirs()
                    if (!file.renameTo(aside)) throw IOException("Can't move $file aside")
                }
                File(swapDir, SWAP_MOVED_FILE_NAME).createNewFile()
                replacements.forEach { (copy, destination) ->
                    if (!copy.renameTo(destination)) throw IOException("Can't move $copy into place")
                }
                replacements.clear()
                infoFile.copyTo(pendingFinishFile(context), overwrite = true)
                // Which restore this swap installed, so it's never applied again (see rollBackSwap).
                File(stagingDir, PENDING_RESTORE_READY_FILE_NAME).copyTo(File(swapDir, SWAP_STAGING_ID_FILE_NAME), overwrite = true)
                // Consume the request before startup can fail. A crash must roll back to the
                // saved originals, never re-apply the same unverified database on every launch.
                if (!retireStaging(stagingDir)) throw IOException("Cannot retire staged restore")
                preparedSwap = swapDir
            } catch (e: UnavailableBackupProfile) {
                runCatching { Toast.makeText(context, R.string.profile_restore_unavailable, Toast.LENGTH_LONG).show() }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to apply the restored backup", t)
                runCatching { rollBackSwap(context) }.onFailure { Log.e(TAG, "Couldn't roll back the restore", it) }
                showRestoreFailed(context)
            } finally {
                replacements.forEach { (copy, _) -> copy.delete() }
                if (!retryStaging) retireStaging(stagingDir)
            }
        }

        /**
         * Settles a swap that [applyPendingRestore] didn't get to the end of. Once it was committed,
         * only the moved-aside files are left to delete. Otherwise the files the swap put in place
         * are removed and the moved files go back where they were. Returns false, keeping what
         * isn't back yet for the next start, if a file can't be moved back. Safe to run again if
         * it's cut short itself.
         */
        private fun rollBackSwap(context: Context): Boolean {
            val swapDir = swapDir(context)
            if (!swapDir.exists()) return true
            // A committed swap's cleanup cut short after its marker went (or a swap that stopped
            // before recording anything) leaves an empty directory: nothing to roll back, and the
            // finish record, if any, belongs to the installed restore.
            val entries = swapDir.listFiles() ?: return false
            if (entries.isEmpty()) return swapDir.delete()
            if (File(swapDir, SWAP_COMMITTED_FILE_NAME).exists()) {
                // The restore this swap installed is done: retire it if it's still staged (the
                // process ended before its staging was deleted), even if the old files can't be
                // deleted yet, so it can't be applied a second time.
                // Its ID is only deleted once that's done, so a staged restore without a match is a
                // different one, which waits for the cleanup.
                val installedId = File(swapDir, SWAP_STAGING_ID_FILE_NAME).takeIf { it.exists() }?.readText()
                val stagingDir = pendingRestoreDir(context)
                val stagedReady = File(stagingDir, PENDING_RESTORE_READY_FILE_NAME)
                if (installedId != null && stagedReady.isFile && stagedReady.readText() == installedId) {
                    if (!retireStaging(stagingDir)) return false
                }
                // Until it's gone, a new swap can't use the directory; try again on the next start.
                return deleteWithMarkerLast(swapDir, SWAP_COMMITTED_FILE_NAME)
            }
            // Every file was already back; only the cleanup is left. Copying back again would undo
            // changes made since.
            if (File(swapDir, SWAP_RETURNED_FILE_NAME).exists()) {
                return deleteWithMarkerLast(swapDir, SWAP_RETURNED_FILE_NAME)
            }
            Log.w(TAG, "Rolling back a restore that didn't complete")
            val destinations = getFiles(context, forRestore = true).values
            destinations.forEach { File(it.path + RESTORING_SUFFIX).delete() }
            // The finish record of the restore being rolled back must go with it, or the next
            // start would "finish" that restore on the original files.
            if (!clearFinishRecords(context)) {
                Log.e(TAG, "Couldn't clear the rolled-back restore's records; trying again on the next start")
                return false
            }
            // Resolve every source before changing any live file. An unreadable or
            // unknown directory must never be mistaken for an empty set of originals.
            val originalDirs = (destinations.mapNotNull { it.parentFile } + databasesDir(context)).associateBy { it.name }
            val sources = entries.filter { it.isDirectory }.map { dir ->
                val target = originalDirs[dir.name] ?: return false
                target to (dir.listFiles() ?: return false)
            }
            val moved = File(swapDir, SWAP_MOVED_FILE_NAME)
            if (moved.exists()) {
                // All originals, including SQLite sidecars, are still in the swap directory.
                // Opening restored.db may have renamed it for a different grid and created
                // WAL/SHM files. Remove these only here, before this process opens anything.
                val databases = databasesDir(context)
                if (databases.exists()) {
                    val files = databases.listFiles() ?: return false
                    for (file in files) if (!file.deleteRecursively()) return false
                }
                // The restored preferences may have acquired a newer .bak during startup.
                File(swapDir, SWAP_REPLACED_FILE_NAME).takeIf { it.exists() }?.readLines().orEmpty()
                    .filter { it.isNotBlank() }
                    .forEach { path ->
                        for (file in listOf(File(path), File("$path.bak"))) {
                            if (file.exists() && !file.delete()) return false
                        }
                    }
                // With the marker still there, the next attempt would delete these paths again,
                // after the moved files went back to them.
                if (!moved.delete()) {
                    Log.e(TAG, "Couldn't continue the rollback; trying again on the next start")
                    return false
                }
            }
            val retry = File(swapDir, SWAP_RETRY_FILE_NAME)
            val isRetry = retry.exists()
            // When the swap began; anything SQLite wrote after that isn't the original's.
            val swapStarted = File(swapDir, SWAP_REPLACED_FILE_NAME).takeIf { it.exists() }?.lastModified() ?: swapDir.lastModified()
            val placed = mutableListOf<File>()
            var allBack = true
            sources.forEach { (originalDir, savedFiles) ->
                val movedNames = savedFiles.map { it.name }.toSet()
                savedFiles.forEach { aside ->
                    val target = File(originalDir, aside.name)
                    if (isRetry) {
                        // A start that ran while this waited may have made new SQLite files for this
                        // database, which SQLite would otherwise apply to the original.
                        SQLITE_SIDE_FILE_SUFFIXES.map { File(target.path + it) }
                            .filter { it.name !in movedNames && it.exists() && it.lastModified() >= swapStarted }
                            .forEach { it.delete() }
                    }
                    // Copied, not moved: the saved original stays untouched until every file is back.
                    if (copyIntoPlace(aside, target)) placed += target else allBack = false
                }
            }
            if (!allBack) {
                // Don't start on a mix of returned and missing files: remove the copies that did go
                // back. The originals are all still saved for the next attempt.
                placed.forEach { it.deleteRecursively() }
                retry.createNewFile()
                Log.e(TAG, "Couldn't move every file back; trying again on the next start")
                return false
            }
            // A start that ran while this waited and found no launcher database made an empty one
            // and recorded that, which would reset the original layout when it's loaded.
            if (isRetry) clearEmptyDatabaseFlags(context)
            val returned = File(swapDir, SWAP_RETURNED_FILE_NAME)
            returned.createNewFile()
            if (!returned.exists()) return false
            return deleteWithMarkerLast(swapDir, SWAP_RETURNED_FILE_NAME)
        }

        // Copies source over target through a temporary file next to it, so target is either the old
        // file or the complete copy.
        private fun copyIntoPlace(source: File, target: File): Boolean = try {
            val copy = File(target.path + RESTORING_SUFFIX)
            copy.deleteRecursively()
            source.copyRecursively(copy, overwrite = true)
            if (target.isDirectory) target.deleteRecursively()
            copy.renameTo(target)
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't copy $source back", e)
            false
        }

        private fun clearEmptyDatabaseFlags(context: Context) {
            val source = readablePrefsFile(prefsFile(context)) ?: return
            val copy = File(source.path + RESTORING_SUFFIX)
            try {
                rewritePreferences(source, copy, { it == EMPTY_DATABASE_FLAG || it.startsWith("$EMPTY_DATABASE_FLAG@") })
                if (!copy.renameTo(source)) throw IOException("Can't replace $source")
            } finally {
                copy.delete()
            }
        }

        private fun readablePrefsFile(file: File): File? = File(file.path + ".bak").takeIf { it.exists() } ?: file.takeIf { it.exists() }

        // Removes a staged restore, its "ready" marker first so a partly deleted one is never applied.
        private fun retireStaging(stagingDir: File): Boolean {
            val ready = File(stagingDir, PENDING_RESTORE_READY_FILE_NAME)
            if (ready.exists() && !ready.delete()) return false
            stagingDir.deleteRecursively()
            return true
        }

        /**
         * Deletes a directory with its marker file last, and only once everything else in it is
         * gone, so a deletion that fails or is cut short still has the marker. Returns whether the
         * directory is gone.
         */
        private fun deleteWithMarkerLast(dir: File, marker: String): Boolean {
            val othersGone = dir.listFiles { file -> file.name != marker }.orEmpty()
                .map { it.deleteRecursively() }
                .all { it }
            return othersGone && dir.deleteRecursively()
        }

        private fun showRestoreFailed(context: Context) {
            runCatching { Toast.makeText(context, R.string.backup_restore_error, Toast.LENGTH_LONG).show() }
        }

        /**
         * Completes a restore applied by [applyPendingRestore], once the app is set up: records
         * the backup's grid so it isn't migrated, and prepares the restored launcher database.
         * Never roll back in this process: preferences are cached and SQLite handles may be open.
         * Until the commit marker exists the next startup can recover all of the original files.
         */
        fun finishPendingRestore(context: Context): StartupAction {
            val pending = pendingFinishFile(context)
            val started = File(pending.path + STARTED_SUFFIX)
            val swapDir = swapDir(context)
            val prepared = preparedSwap == swapDir
            preparedSwap = null
            // Only a newly prepared restore can request an automatic restart. Its staging
            // request has already been consumed. If the next startup cannot return the old
            // files, block edits until the user retries, never restart in a loop.
            if (!prepared && swapDir.exists() && swapDir.list()?.isEmpty() != true &&
                !File(swapDir, SWAP_COMMITTED_FILE_NAME).exists() &&
                !File(swapDir, SWAP_RETURNED_FILE_NAME).exists()
            ) {
                return StartupAction.WAIT_FOR_RETRY
            }
            // Old versions committed before verification and may have left a finish record
            // without any recoverable originals. Never restart or delete a live DB for those.
            if (!prepared) {
                if (started.exists()) {
                    if (runCatching { started.readText().trim() }.getOrNull() != FINISH_DONE) {
                        Log.e(TAG, "The last attempt to finish the restore didn't complete")
                        showRestoreFailed(context)
                    }
                    clearFinishRecords(context)
                    return StartupAction.CONTINUE
                }
                if (!pending.exists()) return StartupAction.CONTINUE
            }
            try {
                if (started.exists() || !pending.renameTo(started)) {
                    throw IOException("Cannot start restore verification")
                }
                val info = started.inputStream().use { BackupInfo.parseFrom(it) }
                DeviceGridState(info.gridState).writeToPrefs(context, true)
                ModelDbController.LocalRestore(context).use { controller ->
                    check(RestoreDbTask.performLocalRestore(context, controller)) {
                        "The restored launcher database failed verification"
                    }
                }
                // LauncherDbMigration may fail to rename restored.db and open a fresh DB.
                if (prepared && context.getDatabasePath(RESTORED_DB_FILE_NAME).exists()) {
                    throw IOException("Restored launcher database was not installed")
                }
                // A crash after commit must never leave a started record on the installed DB.
                if (!started.delete()) throw IOException("Cannot retire restore finish record")
                if (prepared && !File(swapDir, SWAP_COMMITTED_FILE_NAME).createNewFile()) {
                    throw IOException("Cannot commit verified restore")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to finish restore", t)
                showRestoreFailed(context)
                return if (prepared) StartupAction.RESTART_FOR_ROLLBACK else StartupAction.CONTINUE
            }
            if (prepared) {
                // Failure to clean up after commit is harmless. rollBackSwap retries at startup.
                runCatching { deleteWithMarkerLast(swapDir, SWAP_COMMITTED_FILE_NAME) }
                    .onFailure { Log.w(TAG, "Deferred cleanup of verified restore", it) }
            }
            return StartupAction.CONTINUE
        }

        // Deletes the finishing records; returns whether none is left.
        private fun clearFinishRecords(context: Context): Boolean {
            val pending = pendingFinishFile(context)
            val started = File(pending.path + STARTED_SUFFIX)
            listOf(pending, started).forEach { it.delete() }
            return !pending.exists() && !started.exists()
        }

        private fun opensAsLauncherDb(file: File): Boolean {
            if (!file.isFile || file.length() == 0L) return false
            return try {
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    // A future schema may be downgraded by wiping it. Reject it before swapping files.
                    if (db.version !in 1..DatabaseHelper.SCHEMA_VERSION) return false
                    // Verify the core columns even for a deliberately empty home screen.
                    val sql = "SELECT _id, itemType, container, screen, cellX, cellY, spanX, spanY, " +
                        "title, intent, icon, appWidgetId, appWidgetProvider, appWidgetSource, " +
                        "profileId, restored, rank, options, modified " +
                        "FROM ${LauncherSettings.Favorites.TABLE_NAME} LIMIT 1"
                    db.rawQuery(sql, null).use { it.moveToFirst() }
                    true
                }
            } catch (e: Exception) {
                false
            }
        }

        private fun pendingFinishFile(context: Context) = File(context.filesDir, PENDING_RESTORE_FINISH_FILE_NAME)

        /**
         * IMPORTANT!!!
         *
         * Apply this instead of relying on Lawnchair pref value.
         *
         * Backups may have the grid only in info.pb, without the corresponding Lawnchair pref
         * values in the preferences file. This keep the visible grid in sync with the dimensions
         * that will be used to restore the launcher database.
         *
         * This can happen when we are trying to restore a backup of older Lawnchair version whose
         * default value of the grid spec differs from current version of Lawnchair so the pref
         * value will not be produced inside preferences file as it assumed the default value hasn't
         * changed.
         */
        private fun gridPreferences(infoFile: File): Map<String, Int> {
            val info = infoFile.inputStream().use { BackupInfo.parseFrom(it) }
            val dimensions = info.gridState.gridSize.split(',')
            val columns = dimensions.getOrNull(0)?.toIntOrNull()?.takeIf { it > 0 } ?: return emptyMap()
            val rows = dimensions.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return emptyMap()
            return buildMap {
                put(WORKSPACE_COLUMNS_PREF, columns)
                put(WORKSPACE_ROWS_PREF, rows)
                info.gridState.hotseatCount.takeIf { it > 0 }?.let { put(HOTSEAT_COLUMNS_PREF, it) }
            }
        }

        // Edit the on-disk copy without populating Android's live SharedPreferences cache.
        private fun rewritePreferences(
            source: File?,
            destination: File,
            removeKey: (String) -> Boolean,
            append: XmlSerializer.() -> Unit = {},
        ) {
            destination.outputStream().use { output ->
                val writer = Xml.newSerializer()
                writer.setOutput(output, Charsets.UTF_8.name())
                writer.startDocument(Charsets.UTF_8.name(), true)
                writer.startTag(null, "map")
                source?.inputStream()?.use { input ->
                    val reader = Xml.newPullParser()
                    reader.setInput(input, null)
                    reader.nextTag()
                    reader.require(XmlPullParser.START_TAG, null, "map")
                    while (reader.next() != XmlPullParser.END_DOCUMENT) {
                        if (reader.eventType == XmlPullParser.END_TAG && reader.depth == 1) break
                        when (reader.eventType) {
                            XmlPullParser.START_TAG -> {
                                val key = reader.getAttributeValue(null, "name")
                                if (reader.depth == 2 && key != null && removeKey(key)) {
                                    while (reader.next() != XmlPullParser.END_DOCUMENT &&
                                        (reader.eventType != XmlPullParser.END_TAG || reader.depth != 2)
                                    ) {
                                        // Skip the entire old value, including any nested entries.
                                    }
                                } else {
                                    writer.startTag(null, reader.name)
                                    for (index in 0 until reader.attributeCount) {
                                        writer.attribute(null, reader.getAttributeName(index), reader.getAttributeValue(index))
                                    }
                                }
                            }

                            XmlPullParser.END_TAG -> writer.endTag(null, reader.name)

                            XmlPullParser.TEXT -> writer.text(reader.text)
                        }
                    }
                    reader.require(XmlPullParser.END_TAG, null, "map")
                    if (reader.next() != XmlPullParser.END_DOCUMENT) throw IOException("Invalid preferences XML")
                }
                writer.append()
                writer.endTag(null, "map")
                writer.endDocument()
            }
        }

        private fun swapDir(context: Context) = File(context.filesDir, SWAP_DIR_NAME)

        private fun databasesDir(context: Context) = context.getDatabasePath(LAUNCHER_DB_FILE_NAME).parentFile!!

        private fun pendingRestoreDir(context: Context) = File(context.filesDir, PENDING_RESTORE_DIR_NAME)

        @SuppressLint("MissingPermission")
        suspend fun create(context: Context, contents: Int, screenshotBitmap: Bitmap, fileUri: Uri) {
            // Room keeps recent changes (e.g. app drawer folders, icon overrides) in its
            // write-ahead log until a checkpoint; write them into the database file it backs up.
            val includeLayout = contents.hasFlag(INCLUDE_LAYOUT_AND_SETTINGS)
            if (includeLayout) AppDatabase.INSTANCE.get(context).checkpoint()
            val createdAt = Timestamp.newBuilder()
                .setSeconds(System.currentTimeMillis() / 1000)
            val colorHints = WallpaperManagerCompat.INSTANCE.get(context).wallpaperColors?.colorHints ?: 0
            val wallpaperSupportsDarkText = (colorHints and WallpaperColorsCompat.HINT_SUPPORTS_DARK_TEXT) != 0
            val info = BackupInfo.newBuilder()
                .setLawnchairVersion(BuildConfig.VERSION_CODE)
                .setBackupVersion(BACKUP_VERSION)
                .setCreatedAt(createdAt)
                .setContents(contents)
                .apply {
                    if (includeLayout) setGridState(DeviceGridState(LauncherAppState.getIDP(context)).toProtoMessage())
                }
                .setPreviewWidth(screenshotBitmap.width)
                .setPreviewHeight(screenshotBitmap.height)
                .setPreviewDarkText(wallpaperSupportsDarkText)
                .build()

            val pfd = context.contentResolver.openFileDescriptor(fileUri, "w")!!
            withContext(Dispatchers.IO) {
                pfd.use {
                    ZipOutputStream(FileOutputStream(pfd.fileDescriptor).buffered()).use { out ->
                        out.putNextEntry(ZipEntry(INFO_FILE_NAME))
                        info.writeTo(out)

                        if (contents.hasFlag(INCLUDE_WALLPAPER)) {
                            val wallpaperManager = WallpaperManager.getInstance(context)
                            val wallpaperBitmap = wallpaperManager.drawable?.toBitmap()
                                ?: throw IOException("Wallpaper unavailable")
                            out.putNextEntry(ZipEntry(WALLPAPER_FILE_NAME))
                            check(wallpaperBitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                        }
                        if (includeLayout) {
                            out.putNextEntry(ZipEntry(SCREENSHOT_FILE_NAME))
                            check(screenshotBitmap.compress(Bitmap.CompressFormat.PNG, 85, out))
                            getFiles(context, forRestore = false).forEach { (name, file) ->
                                if (name != LAUNCHER_DB_FILE_NAME && !file.exists()) return@forEach
                                out.putNextEntry(ZipEntry(name))
                                if (name == LAUNCHER_DB_FILE_NAME) {
                                    LocalProfileBackup.writeLayout(context, file, out)
                                } else {
                                    file.inputStream().use { input -> input.copyTo(out) }
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun launcherDbFile(context: Context, forRestore: Boolean): File {
            val dbName = if (forRestore) RESTORED_DB_FILE_NAME else LauncherAppState.getIDP(context).dbFile
            return context.getDatabasePath(dbName)
        }

        private fun prefsFile(context: Context): File {
            val dir = context.cacheDir.parent
            return File(dir, "shared_prefs/$PREFS_FILE_NAME")
        }

        private fun prefsDbFile(context: Context): File {
            return context.getDatabasePath(PREFS_DB_FILE_NAME)
        }

        private fun prefsDataStoreFile(context: Context): File {
            return File(context.filesDir, "datastore/${PREFS_DATASTORE_FILE_NAME}")
        }
    }
}
