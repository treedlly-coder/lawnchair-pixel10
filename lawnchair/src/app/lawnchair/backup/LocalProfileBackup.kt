package app.lawnchair.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Process
import android.os.UserManager
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal class UnavailableBackupProfile : IOException("Cannot safely match local profiles")

/**
 * Profile serials survive updates but are scoped to a device. A serial on another phone can
 * describe an unrelated account. Bind the exact database bytes in a ZIP to this installation
 * without recording any stable hardware/account identifier. The key is never backed up.
 */
internal object LocalProfileBackup {
    const val PROOF = "layout.hmac"
    private const val KEY_SIZE = 32

    @Synchronized
    private fun authenticator(context: Context, create: Boolean): Mac {
        val key = File(context.noBackupFilesDir, "layout.key")
        if (create && !key.exists()) {
            val tmp = File(context.noBackupFilesDir, "layout.key.tmp")
            tmp.writeBytes(ByteArray(KEY_SIZE).also { SecureRandom().nextBytes(it) })
            if (!tmp.renameTo(key)) throw IOException("Failed to persist backup key")
        }
        if (key.length() != KEY_SIZE.toLong()) throw UnavailableBackupProfile()
        return Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(key.readBytes(), algorithm))
        }
    }

    private fun digest(db: File, mac: Mac, out: ZipOutputStream? = null): ByteArray {
        db.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val size = input.read(buffer)
                if (size < 0) break
                mac.update(buffer, 0, size)
                out?.write(buffer, 0, size)
            }
        }
        return mac.doFinal()
    }

    // The caller has already opened the launcher.db entry. Sign the stream, not a second read
    // of the live database, which could have changed between reads.
    fun writeLayout(context: Context, db: File, out: ZipOutputStream) {
        val tag = digest(db, authenticator(context, create = true), out)
        out.putNextEntry(ZipEntry(PROOF))
        out.write(tag)
    }

    fun verify(context: Context, dir: File) {
        val file = File(dir, LawnchairBackup.LAUNCHER_DB_FILE_NAME)
        val profiles = mutableSetOf<Long>()
        val owner = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val query = "SELECT dflt_value FROM pragma_table_info('favorites') WHERE name = 'profileId'"
            val primary = db.rawQuery(query, null).use { cursor ->
                if (!cursor.moveToFirst()) throw UnavailableBackupProfile()
                cursor.getString(0)?.toLongOrNull()?.takeIf { it >= 0 } ?: throw UnavailableBackupProfile()
            }
            db.rawQuery("SELECT DISTINCT profileId, typeof(profileId) FROM favorites", null).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) != "integer" || cursor.getLong(0) < 0) throw UnavailableBackupProfile()
                    profiles.add(cursor.getLong(0))
                }
            }
            primary
        }
        // Single-profile layouts, including older untagged backups, remain portable.
        if (profiles.all { it == owner }) return
        val tag = File(dir, PROOF)
        if (tag.length() != KEY_SIZE.toLong() ||
            !MessageDigest.isEqual(tag.readBytes(), digest(file, authenticator(context, create = false)))
        ) throw UnavailableBackupProfile()

        try {
            // UserCache is populated asynchronously and can fall back to the primary user.
            // Consult the system directly before opening or changing any live launcher state.
            val users = context.getSystemService(UserManager::class.java) ?: throw UnavailableBackupProfile()
            if (users.getSerialNumberForUser(Process.myUserHandle()) != owner) throw UnavailableBackupProfile()
            for (user in users.userProfiles) {
                val serial = users.getSerialNumberForUser(user)
                if (serial !in profiles || users.isQuietModeEnabled(user) || !users.isUserUnlocked(user)) continue
                profiles.remove(serial)
            }
            if (profiles.isNotEmpty()) throw UnavailableBackupProfile()
        } catch (_: SecurityException) {
            throw UnavailableBackupProfile()
        }
    }
}
