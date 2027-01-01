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

STUBS = {
    "Context": """package android.content
class Context
data class ComponentName(val packageName: String, val className: String)
""",
    "OS": """package android.os
interface Parcelable
data class UserHandle(val id: Int)
object Process { fun myUserHandle() = UserHandle(0) }
object Build { object VERSION { const val SDK_INT = 37 } }
""",
    "PackageManager": """package android.content.pm
class PackageManager { class NameNotFoundException : Exception() }
""",
    "Drawable": "package android.graphics.drawable\nclass Drawable",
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
interface SafeCloseable { fun close() }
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
    fun get(context: Context) = this
    val model get() = this
    val notifications = mutableListOf<Pair<UserHandle, Set<String?>>>()
    var reloads = 0
    fun onPackageIconsUpdated(packages: HashSet<String?>, user: UserHandle) {
        notifications += user to packages.toSet()
    }
    fun reloadIfActive() { reloads++ }
}
""",
    "Packs": """package app.lawnchair.icons.iconpack
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import app.lawnchair.icons.picker.IconEntry
open class IconPack {
    val image = Drawable()
    fun loadBlocking() {}
    fun getIcon(entry: IconEntry, dpi: Int): Drawable? = image
    fun getClock(entry: IconEntry): Any? = null
}
class SystemIconPack(context: Context, name: String) : IconPack()
class CustomIconPack(context: Context, name: String) : IconPack() {
    init { if (name == "missing") throw PackageManager.NameNotFoundException() }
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
    sources = [
        APP / "data/iconoverride/IconOverrideRepository.kt",
        APP / "data/iconoverride/IconOverrideDao.kt",
        APP / "data/iconoverride/IconOverride.kt",
        APP / "icons/iconpack/IconPackProvider.kt",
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
            *sources, *sorted(dest.glob("*.kt")), HERE / "Database.kt", HERE / "OverridesTest.kt",
        ], check=True)
        subprocess.run(["java", "-ea", "-cp", str(jar) + os.pathsep + cp, "OverridesTestKt"],
                       check=True, timeout=30)


if __name__ == "__main__":
    main()
