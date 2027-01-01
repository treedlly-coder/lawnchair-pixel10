"""Offline checks for backup selection, staged restore and Shizuku connection races.

Compiles the production Kotlin classes with lightweight platform stand-ins. ZIPs, file
swaps and SQLite queries use real temporary files. Android image codecs, Room, Binder
and DataStore are simulated. No device, network or writable launcher data is needed.
"""
import os
from pathlib import Path
import runpy
import sqlite3
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
APP = ROOT / "lawnchair/src/app/lawnchair"
FIXTURES = {
    "android.content": """
import java.io.*
class Context(val root: File) {
    val contentResolver get() = this
    val filesDir = root.resolve("files").apply { mkdirs() }
    val noBackupFilesDir = root.resolve("nobackup").apply { mkdirs() }
    val users = android.os.UserManager()
    val cacheDir = root.resolve("cache")
    fun getDatabasePath(name: String) = root.resolve("databases/$name")
    fun openFileDescriptor(file: File, mode: String) = Descriptor(file, mode)
    fun <T> getSystemService(type: Class<T>): T? = if (type.isInstance(users)) type.cast(users) else null
}
class Descriptor(file: File, mode: String) : Closeable {
    private val stream = RandomAccessFile(file, if (mode == "w") "rw" else "r")
    val fileDescriptor get() = stream.fd
    override fun close() = stream.close()
}
class ComponentName(pkg: String, name: String)
interface ServiceConnection {
    fun onServiceConnected(name: ComponentName, binder: android.os.IBinder?)
    fun onServiceDisconnected(name: ComponentName)
}""",
    "android.net": "typealias Uri = java.io.File",
    "android.os": """
class RemoteException : Exception()
interface IBinder { fun pingBinder(): Boolean }
data class UserHandle(val id: Int)
object Process { fun myUserHandle() = UserHandle(0) }
class UserManager {
    var ids = mapOf(0 to 0L, 10 to 42L, 12 to 81L)
    var locked = setOf<Int>()
    var quiet = setOf<Int>()
    var denied = false
    val userProfiles: List<UserHandle> get() = if (denied) throw SecurityException() else ids.keys.map(::UserHandle)
    fun getSerialNumberForUser(user: UserHandle) = ids[user.id] ?: -1L
    fun isQuietModeEnabled(user: UserHandle) = user.id in quiet
    fun isUserUnlocked(user: UserHandle) = user.id !in locked
}""",
    "android.graphics": """
class Bitmap(val bytes: ByteArray) {
    val width = 10
    val height = 12
    enum class CompressFormat { PNG }
    fun compress(format: CompressFormat, quality: Int, out: java.io.OutputStream): Boolean {
        out.write(bytes)
        return true
    }
}
object BitmapFactory {
    fun decodeStream(input: java.io.InputStream) = input.readBytes().takeIf { it.isNotEmpty() }?.let(::Bitmap)
}""",
    "android.app": """
import android.graphics.Bitmap
object WallpaperManager {
    val drawable: Bitmap? = Bitmap("wall".toByteArray())
    var last: Bitmap? = null
    fun getInstance(context: Any) = this
    fun setBitmap(value: Bitmap) { last = value }
}""",
    "android.database.sqlite": """
class SQLiteDatabase(val path: String) : AutoCloseable {
    companion object {
        const val OPEN_READONLY = 1
        fun openDatabase(path: String, factory: Any?, flags: Int) = SQLiteDatabase(path)
    }
    val version: Int get() = rawQuery("PRAGMA user_version", null).use {
        check(it.moveToFirst())
        it.getLong(0).toInt()
    }
    fun rawQuery(sql: String, args: Any?): Rows {
        val code = "import sqlite3,sys;db=sqlite3.connect('file:'+sys.argv[1]+'?mode=ro',uri=True); " +
            "[print(*r,sep='|') for r in db.execute(sys.argv[2])]"
        val p = ProcessBuilder("python3", "-c", code, path, sql).start()
        val rows = p.inputStream.bufferedReader().readLines().map { it.split('|') }
        check(p.waitFor() == 0)
        return Rows(rows)
    }
    override fun close() {}
}
class Rows(val data: List<List<String>>) : AutoCloseable {
    private var idx = -1
    fun moveToFirst(): Boolean { idx = 0; return data.isNotEmpty() }
    fun moveToNext() = ++idx < data.size
    fun getString(i: Int): String? = data[idx][i]
    fun getLong(i: Int) = data[idx][i].toLong()
    override fun close() {}
}""",
    "android.widget": """
object Toast {
    const val LENGTH_LONG = 1
    fun makeText(context: Any, id: Int, length: Int) = this
    fun show() {}
}""",
    "android.util": """
object Log {
    fun e(tag: String, message: String, error: Throwable? = null) {}
    fun w(tag: String, message: String, error: Throwable? = null) {}
}
object Xml {
    fun newPullParser(): org.xmlpull.v1.XmlPullParser = error("Unexpected XML read")
    fun newSerializer(): org.xmlpull.v1.XmlSerializer = error("Unexpected XML edit")
}""",
    "org.xmlpull.v1": """
interface XmlSerializer {
    fun setOutput(stream: Any, encoding: String)
    fun startDocument(encoding: String, standalone: Boolean)
    fun startTag(ns: String?, name: String)
    fun endTag(ns: String?, name: String)
    fun attribute(ns: String?, name: String, value: String)
    fun text(text: String)
    fun endDocument()
}
interface XmlPullParser {
    companion object { const val START_TAG = 2; const val END_TAG = 3; const val END_DOCUMENT = 1; const val TEXT = 4 }
    fun setInput(input: Any, encoding: String?)
    fun nextTag()
    fun require(type: Int, ns: String?, name: String)
    fun next(): Int
    val eventType: Int
    val depth: Int
    val attributeCount: Int
    val name: String
    val text: String
    fun getAttributeName(i: Int): String
    fun getAttributeValue(i: Int): String
    fun getAttributeValue(ns: String?, name: String): String?
}""",
    "kotlinx.coroutines": """
object Dispatchers { val IO = Unit }
suspend fun <T> withContext(dispatcher: Unit, body: suspend () -> T): T = body()
""",
    "androidx.core.graphics.drawable": "fun android.graphics.Bitmap.toBitmap() = this",
    "androidx.datastore.preferences.core": """
object PreferencesFileSerializer {
    suspend fun readFrom(input: java.io.InputStream) { check(input.read() != 255) }
}""",
    "app.lawnchair.util": """
class App(id: Int) {
    val key = com.android.launcher3.util.ComponentKey(android.os.UserHandle(id))
}
fun android.graphics.Bitmap.scaleDownTo(size: Int) = this
fun android.graphics.Bitmap.scaleDownToDisplaySize(context: Any) = this""",
    "app.lawnchair": """
object LawnchairApp { lateinit var instance: android.content.Context }
object LawnchairProto {
    class BackupInfo(val contents: Int = 0) {
        val previewWidth = 10
        val previewHeight = 12
        val gridState = this
        val gridSize = ""
        val hotseatCount = 0
        fun writeTo(out: java.io.OutputStream) = out.write(contents)
        companion object {
            fun newBuilder() = BackupInfo()
            fun parseFrom(input: java.io.InputStream) = BackupInfo(input.read())
        }
        fun mergeFrom(input: java.io.InputStream) = parseFrom(input)
        fun setContents(value: Int) = BackupInfo(value)
        fun setLawnchairVersion(value: Int) = this
        fun setBackupVersion(value: Int) = this
        fun setCreatedAt(value: Any) = this
        fun setGridState(value: Any) = this
        fun setPreviewWidth(value: Int) = this
        fun setPreviewHeight(value: Int) = this
        fun setPreviewDarkText(value: Boolean) = this
        fun build() = this
    }
}""",
    "app.lawnchair.wallpaper": """
object WallpaperColorsCompat { const val HINT_SUPPORTS_DARK_TEXT = 1 }
object WallpaperManagerCompat {
    val INSTANCE get() = this
    fun get(context: Any) = this
    val wallpaperColors get() = this
    val colorHints = 0
}""",
    "app.lawnchair.data": """
object AppDatabase {
    val INSTANCE get() = this
    var calls = 0
    fun get(context: Any) = this
    suspend fun checkpoint() { calls++ }
}""",
    "com.android.launcher3": """
object BuildConfig { const val VERSION_CODE = 601; const val APPLICATION_ID = "test"; const val DEBUG = true }
object LauncherAppState { fun getIDP(context: Any) = this; val dbFile = "live.db" }
object LauncherFiles { const val SHARED_PREFERENCES_KEY = "prefs" }
object LauncherSettings { object Favorites { const val TABLE_NAME = "favorites" } }
object R { object string {
    const val profile_restore_unavailable = 4
    const val backup_restore_error = 1
    const val backup_content_layout_and_settings = 2
    const val backup_content_wallpaper = 3
} }""",
    "com.android.launcher3.model": """
class DeviceGridState(grid: Any) { fun toProtoMessage() = this; fun writeToPrefs(context: Any, restore: Boolean) {} }
object DatabaseHelper { const val SCHEMA_VERSION = 32 }
class ModelDbController {
    class LocalRestore(context: Any) : AutoCloseable {
        companion object { var opened = 0; var closed = 0 }
        init { opened++ }
        var isClosed = false
        override fun close() { check(!isClosed); isClosed = true; closed++ }
    }
}""",
    "com.android.launcher3.provider": """
object RestoreDbTask {
    const val RESTORED_DEVICE_TYPE = "restored_task_pending"
    const val APPWIDGET_IDS = "appwidget_ids"
    const val APPWIDGET_OLD_IDS = "appwidget_old_ids"
    var localCalls = 0
    var result = true
    var throwOnVerify = false
    fun performLocalRestore(context: Any, controller: com.android.launcher3.model.ModelDbController.LocalRestore): Boolean {
        check(!controller.isClosed)
        localCalls++
        if (throwOnVerify) throw IllegalStateException("DB unavailable")
        return result
    }
}""",
    "com.google.protobuf": "object Timestamp { fun newBuilder() = this; fun setSeconds(time: Long) = this }",
    "com.android.launcher3.util": """
class ComponentKey(val user: android.os.UserHandle) {
    override fun toString() = "example/#" + user.id
}
object Executors { val MAIN_EXECUTOR = java.util.concurrent.Executor { it.run() } }""",
    "app.lawnchair.preferences": """
object PreferenceManager {
    fun getInstance(context: Any) = this
    val glassLiveWallpaperCapture get() = this
    var enabled = true
    fun set(value: Boolean) { enabled = value }
    fun get() = enabled
}""",
    "app.lawnchair.blur": """
class WallpaperCaptureService
class IWallpaperCapture : android.os.IBinder {
    object Stub { fun asInterface(binder: android.os.IBinder) = binder as IWallpaperCapture }
    override fun pingBinder() = true
    fun capture(width: Int): android.graphics.Bitmap? = null
    fun captureFrame(width: Int, height: Int, scale: Float): android.hardware.HardwareBuffer? = null
}""",
    "rikka.shizuku": """
import android.content.ServiceConnection
object Shizuku {
    class UserServiceArgs(name: Any) {
        fun daemon(value: Boolean) = this
        fun processNameSuffix(name: String) = this
        fun debuggable(value: Boolean) = this
        fun version(value: Int) = this
    }
    lateinit var request: ServiceConnection
    var unbound: ServiceConnection? = null
    var allowed = true
    fun pingBinder() = true
    fun isPreV11() = false
    fun checkSelfPermission() = if (allowed) 0 else -1
    fun requestPermission(code: Int) {}
    fun addBinderReceivedListenerSticky(cb: () -> Unit) {}
    fun addBinderDeadListener(cb: () -> Unit) {}
    fun addRequestPermissionResultListener(cb: (Int, Int) -> Unit) {}
    fun bindUserService(args: Any, callback: ServiceConnection) { request = callback }
    fun unbindUserService(args: Any, callback: ServiceConnection, remove: Boolean) { unbound = callback }
}""",
}


def main():
    compiler, stdlib = runpy.run_path(str(HERE.parent / "search/run.py"))["kotlin_tools"]()
    framework = ROOT / "prebuilts/libs/framework-16.jar"
    with tempfile.TemporaryDirectory(prefix="p10-privacy-") as tmp:
        root = Path(tmp)
        for name, code in FIXTURES.items():
            (root / (name + ".kt")).write_text("package " + name + "\n" + code + "\n")
        cp = os.pathsep.join((str(stdlib), str(framework)))
        subprocess.run([*compiler, "-nowarn", "-no-stdlib", "-no-reflect", "-cp", cp,
                        "-d", tmp, *root.glob("*.kt"), HERE / "PrivacyTest.kt",
                        APP / "backup/LawnchairBackup.kt", APP / "backup/LocalProfileBackup.kt",
                        APP / "ui/preferences/destinations/HiddenAppSelection.kt",
                        APP / "util/FlagUtils.kt", APP / "util/AvailableProfiles.kt",
                        APP / "blur/LiveWallpaperCapture.kt"], check=True)
        (root / "databases").mkdir()
        helper = (ROOT / "src/com/android/launcher3/model/DatabaseHelper.java").read_text()
        assert "public static final int SCHEMA_VERSION = 32;" in helper
        for name in ("databases/live.db", "profiles.db", "incomplete.db", "future.db", "zero.db"):
            with sqlite3.connect(root / name) as db:
                version = {"zero.db": 0, "future.db": 33}.get(name, 32)
                db.execute(f"PRAGMA user_version={version}")
                db.execute("CREATE TABLE favorites (_id, itemType, container, screen, cellX, cellY, "
                           "spanX, spanY, profileId INTEGER DEFAULT 0, title, intent, icon, "
                           "appWidgetId, appWidgetProvider, appWidgetSource, rank, options, modified)")
                if name != "incomplete.db":
                    db.execute("ALTER TABLE favorites ADD COLUMN restored INTEGER DEFAULT 0")
                if name == "profiles.db":
                    db.executemany("INSERT INTO favorites (_id, profileId) VALUES (?, ?)",
                                   [(1, 0), (2, 42), (3, 81)])
        subprocess.run(["java", "-ea", "-cp", tmp + os.pathsep + cp, "PrivacyTestKt", tmp], check=True)


if __name__ == "__main__":
    main()
