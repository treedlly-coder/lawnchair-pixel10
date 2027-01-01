package app.lawnchair.data

import android.content.Context
import com.android.launcher3.LauncherFiles
import java.io.File

object LauncherDbMigration {
    @JvmStatic
    fun migrateLegacyDatabase(context: Context, gridDbName: String) {
        val db = context.getDatabasePath(gridDbName)
        if (db.exists()) return
        val prefs = context.getSharedPreferences(LauncherFiles.SHARED_PREFERENCES_KEY, Context.MODE_PRIVATE)
        val oldSlot = prefs.getString("pref_currentDbSlot", "a")
        val oldDb = context.getDatabasePath(if (oldSlot == "a") "launcher.db" else "launcher.db_b")
        if (!oldDb.exists()) return

        val oldJournal = File("${oldDb.path}-journal")
        oldDb.copyTo(db)
        if (oldJournal.exists()) oldJournal.copyTo(File("${db.path}-journal"))
        oldDb.delete()
        oldJournal.delete()
    }
}
