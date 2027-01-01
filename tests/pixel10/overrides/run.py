"""Offline JVM checks for the actual icon override repository and pack cache.

Uses the same Kotlin and coroutines 1.11.0 inputs as search/run.py --delivery.
All generated Kotlin stubs and class files stay in a temporary directory.
"""
import os
from pathlib import Path
import runpy
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
APP = HERE.parents[2] / "lawnchair/src/app/lawnchair"
ICONS = HERE.parents[2] / "platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons"

STUBS = {
    "Context": """package android.content
class Context : TestReceiverRegistry() {
    companion object { const val RECEIVER_NOT_EXPORTED = 4 }
    val users = android.os.UserManager()
    fun <T> getSystemService(type: Class<T>): T? = if (type.isInstance(users)) type.cast(users) else null
}
data class ComponentName(val packageName: String, val className: String)
""",
    "Log": """package android.util
object Log { fun w(tag: String, msg: String, ex: Exception) = 0 }
""",
    "OS": """package android.os
class Handler
interface Parcelable
data class UserHandle(val id: Int) {
    companion object { fun getUserHandleForUid(uid: Int) = UserHandle(uid / 100000) }
}
class UserManager {
    var denied = false
    var locked = setOf<Int>()
    var quiet = setOf<Int>()
    var deniedProfile = -1
    val userProfiles: List<UserHandle> get() =
        if (denied) throw SecurityException() else listOf(UserHandle(0), UserHandle(10), UserHandle(12))
    fun isQuietModeEnabled(user: UserHandle) = user.id in quiet
    fun isUserUnlocked(user: UserHandle): Boolean {
        if (user.id == deniedProfile) throw SecurityException()
        return user.id !in locked
    }
}
object Process { fun myUserHandle() = UserHandle(0) }
object Build { object VERSION { const val SDK_INT = 37 } }
""",
    "PackageManager": """package android.content.pm
import android.graphics.drawable.Drawable
class PackageManager {
    class NameNotFoundException : Exception()
    val placeholder = Drawable()
    fun isDefaultApplicationIcon(icon: Drawable) = icon === placeholder
}
class ApplicationInfo(val packageName: String, val uid: Int) {
    fun loadLabel(pm: PackageManager) = packageName
}
""",
    "Resources": """package android.content.res
import android.graphics.drawable.BitmapDrawable
class Resources {
    var decodes = 0
    fun getDrawable(id: Int, theme: Any?): android.graphics.drawable.Drawable {
        decodes++
        return BitmapDrawable(BitmapDrawable.Pixels())
    }
}
""",
    "Drawable": """package android.graphics.drawable
import android.content.res.Resources
open class Drawable {
    abstract class ConstantState { abstract fun newDrawable(res: Resources): Drawable }
}
class BitmapDrawable(val bitmap: Pixels) : Drawable() {
    class Pixels { val width = 384; val height = 384 }
    val constantState: ConstantState? = object : ConstantState() {
        override fun newDrawable(res: Resources) = BitmapDrawable(bitmap)
    }
}
""",
    "Inject": "package javax.inject\nannotation class Inject",
    "Parcelize": "package kotlinx.parcelize\nannotation class Parcelize",
    "SQLite": "package androidx.sqlite.db\ninterface SupportSQLiteQuery",
    "Room": """package androidx.room
annotation class Entity
annotation class Embedded
annotation class PrimaryKey
annotation class Dao
annotation class Insert(val onConflict: Int)
annotation class Query(val sql: String)
annotation class RawQuery
object OnConflictStrategy { const val REPLACE = 1 }
""",
    "Dagger": """package com.android.launcher3.dagger
annotation class ApplicationContext
annotation class LauncherAppSingleton
interface LauncherAppComponent {
    fun getIconOverrideRepository(): app.lawnchair.data.iconoverride.IconOverrideRepository
    fun getIconPackProvider(): app.lawnchair.icons.iconpack.IconPackProvider
}
""",
    "Util": """package com.android.launcher3.util
data class ComponentKey(val componentName: android.content.ComponentName, val user: android.os.UserHandle)
fun interface SafeCloseable { fun close() }
class DaggerSingletonObject<T>(get: (com.android.launcher3.dagger.LauncherAppComponent) -> T)
""",
    "Launcher": """package com.android.launcher3
import android.content.Context
import android.os.UserHandle
class LauncherAppState {
    companion object {
        val INSTANCE = LauncherAppState()
        fun getInstance(context: Context) = INSTANCE
    }
    lateinit var context: Context
    fun get(context: Context) = apply { this.context = context }
    val model get() = this
    val iconCache get() = this
    var deniedUser = -1
    val refreshed = mutableListOf<Pair<UserHandle, String>>()
    fun updateIconsForPkg(pkg: String, user: UserHandle) {
        if (user.id == deniedUser) throw SecurityException()
        refreshed += user to pkg
    }
    var deferred = false
    val queue = mutableListOf<() -> Unit>()
    fun enqueueModelUpdateTask(task: (LauncherAppState, Unit, Unit) -> Unit) {
        if (deferred) queue += { task(this, Unit, Unit) } else task(this, Unit, Unit)
    }
    val notifications = mutableListOf<Pair<UserHandle, Set<String?>>>()
    var reloads = 0
    fun onPackageIconsUpdated(packages: HashSet<String?>, user: UserHandle) {
        notifications += user to packages.toSet()
    }
    fun reloadIfActive() { reloads++ }
}
""",
    "Model": """package com.android.launcher3.model
import com.android.launcher3.LauncherAppState
class CacheDataUpdatedTask(val op: Int, val user: android.os.UserHandle, val packages: HashSet<String>) {
    companion object { const val OP_CACHE_UPDATE = 1 }
    fun execute(controller: LauncherAppState, data: Unit, apps: Unit) {
        check(op == OP_CACHE_UPDATE)
        controller.notifications += user to packages.toSet()
    }
}
""",
    "Packs": """package app.lawnchair.icons.iconpack
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import app.lawnchair.icons.picker.IconEntry
open class IconPack {
    val image = Drawable()
    var ready = true
    fun loadBlocking() = ready
    var lastName: String? = null
    fun getIcon(entry: IconEntry, dpi: Int): Drawable? {
        lastName = entry.name
        return image.takeUnless { entry.name.startsWith("removed") }
    }
    fun getClock(entry: IconEntry): Any? = null
}
class SystemIconPack(context: Context, name: String) : IconPack() {
    companion object {
        fun loadOne(context: Context, entry: IconEntry, dpi: Int): Drawable? = null
    }
}
class CustomIconPack(context: Context, val name: String) : IconPack() {
    companion object { var installed = true }
    var calendar: String? = null
    val sourceId = "source-" + name
    init { if (name == "missing" || (name == "manual" && !installed)) throw PackageManager.NameNotFoundException() }
    fun getCalendar(component: android.content.ComponentName) =
        calendar?.let { IconEntry(name, it, app.lawnchair.icons.picker.IconType.Calendar) }
    fun getIcon(component: android.content.ComponentName): IconEntry? =
        IconEntry(name, "regular", app.lawnchair.icons.picker.IconType.Normal)
}
""",
    "Cache": """package com.android.launcher3.icons.cache
import android.os.UserHandle
import com.android.launcher3.icons.*
class BaseIconCache(val iconProvider: IconProvider) {
    companion object { const val EMPTY_CLASS_NAME = ".placeholder" }
    val iconFactory = BaseIconFactory()
    val defaults = mutableMapOf<UserHandle, BitmapInfo>()
    fun getDefaultIcon(user: UserHandle) = defaults.getOrPut(user) { BitmapInfo() }
}
""",
    "Factory": """package com.android.launcher3.icons
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.UserHandle
class BitmapInfo
class IconProvider(var image: Drawable) {
    fun getIcon(info: ApplicationInfo) = image
    fun getStateForApp(info: ApplicationInfo) = ""
}
class BaseIconFactory : AutoCloseable {
    class IconOptions {
        fun setUser(user: UserHandle) = this
        fun setInstantApp(value: Boolean) = this
    }
    override fun close() {}
    fun createBadgedIconBitmap(image: Drawable, options: IconOptions) = BitmapInfo()
}
""",
    "Clock": """package com.android.launcher3.icons
import android.graphics.drawable.Drawable
object ClockDrawableWrapper {
    fun forMeta(sdk: Int, meta: Any, provider: () -> Drawable): Drawable? = provider()
}
""",
}


def main():
    tools = runpy.run_path(str(HERE.parent / "search/run.py"))
    compiler, stdlib = tools["kotlin_tools"]()
    deps = [stdlib, *(tools["coroutines_jar"](kind) for kind in ("core", "test"))]
    # The platform recognizes the original drawable's source resource ID. Do not wrap it
    # before either the V3 decision or cache identity check. The device test for the real
    # PackageManager is IconProviderTest.applicationInfo_wrong_icon.
    provider = (ICONS / "IconProvider.java").read_text()
    fallback = provider.split("public Drawable getFullResDefaultActivityIcon(", 1)[1].split("\n    }", 1)[0]
    assert "android.R.drawable.sym_def_app_icon" in fallback and "wrapNonNull" not in fallback
    overlay = (APP / "icons/LawnchairIconProvider.kt").read_text()
    assert overlay.index("isDefaultApplicationIcon(icon)") < overlay.index("rule.render(")
    assert "super.registerIconChangeListener(callback, handler)" in overlay
    assert "refreshCustomIcons(context, targets)" in overlay and "refreshCustomIcons(context) { packages }" in overlay
    for path in ("icons/LawnchairIconProvider.kt", "data/iconoverride/IconOverrideRepository.kt",
                 "ui/preferences/destinations/SelectIconPreference.kt", "override/CustomizeDialog.kt"):
        assert ".onAppIconChanged(" not in (APP / path).read_text(), path
    sources = [
        APP / "icons/IconBroadcasts.kt",
        APP / "icons/CustomIconRefresh.kt",
        APP / "util/AvailableProfiles.kt",
        ICONS / "cache/CachingLogic.kt",
        ICONS / "cache/AppInfoCachingLogic.kt",
        APP / "data/iconoverride/IconOverrideRepository.kt",
        APP / "data/iconoverride/IconOverrideDao.kt",
        APP / "data/iconoverride/IconOverride.kt",
        APP / "icons/iconpack/IconPackProvider.kt",
        APP / "icons/PixelArtworkCache.kt",
        APP / "icons/picker/IconEntry.kt",
        APP / "icons/picker/IconPickerItem.kt",
    ]
    with tempfile.TemporaryDirectory(prefix="p10-overrides-") as tmp:
        dest = Path(tmp)
        for name, content in STUBS.items():
            (dest / (name + ".kt")).write_text(content, encoding="utf-8")
        cp = os.pathsep.join(map(str, deps))
        jar = dest / "tests.jar"
        subprocess.run([
            *compiler, "-no-stdlib", "-no-reflect", "-cp", cp, "-d", jar,
            *sources, *sorted(dest.glob("*.kt")), *sorted(HERE.glob("*.kt")),
        ], check=True)
        subprocess.run(["java", "-ea", "-cp", str(jar) + os.pathsep + cp, "OverridesTestKt"],
                       check=True, timeout=30)


if __name__ == "__main__":
    main()
