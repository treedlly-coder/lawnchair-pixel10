"""Run with Python 3 and a JDK after Gradle resolves the app dependencies.

Use kotlinc from PATH or the project's Gradle distribution. For a standalone
run set FUZZYWUZZY_JAR to the me.xdrop:fuzzywuzzy:1.4.0 artifact. The fixtures
replace the Android and launcher services only. All matching code is compiled
directly from the checkout. This test does not create or install an Android app.

For optional --delivery checks, resolve kotlinx-coroutines-core-jvm and
kotlinx-coroutines-test-jvm 1.11.0 in Gradle or supply COROUTINES_CORE_JAR
and COROUTINES_TEST_JAR. Both runs remain offline.
"""

import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SOURCES = ROOT / "lawnchair/src/app/lawnchair/search/algorithms"
CACHE = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
FUZZY_DIGEST = "23a2dd1f54b910675944f4c8d4845d7eaf1b780dd0ea89763733fd0b43a8258a"

# Compile only the Android-independent queries. No mock is included in an app source set.
FIXTURES = {
    "Context.kt": """package android.content
class Context(val packageName: String)
class ComponentName(val packageName: String)
""",
    "Process.kt": """package android.os
object Process { fun myUserHandle() = 0 }
""",
    "TextUtils.java": """package android.text;
public final class TextUtils {
    public static int indexOf(CharSequence v, char ch) { return v.toString().indexOf(ch); }
}
""",
    "Nullable.java": """package androidx.annotation;
public @interface Nullable {}
""",
    "IntArray.java": """package com.android.launcher3.util;
public class IntArray {
    public static IntArray wrap(int[] a) { return new IntArray(); }
    public void add(int x) {}
}
""",
    "AppInfo.kt": """package com.android.launcher3.model.data
import android.content.ComponentName
class AppInfo(var title: CharSequence = "", val componentName: ComponentName? = null, val user: Int = 0,
              val runtimeStatusFlags: Int = 0) {
    fun toComponentKey(): Any = componentName!!.packageName + "#" + user
}
object ItemInfoWithIcon {
    const val FLAG_DISABLED_LOCKED_USER = 32
    const val FLAG_DISABLED_QUIET_USER = 8
}
""",
    "UserCache.kt": """package com.android.launcher3.pm
import android.content.Context
object UserCache {
    val INSTANCE get() = this
    fun get(context: Context) = this
    val userProfiles = listOf(0, 1, 2)
    data class Info(val isPrivate: Boolean)
    fun getUserInfo(id: Int) = Info(id == 1)
}
""",
    "HiddenAppsInSearch.kt": """package app.lawnchair.ui.preferences.components
object HiddenAppsInSearch {
    const val ALWAYS = "on"
    const val IF_NAME_TYPED = "if_name_typed"
    const val NEVER = "off"
}
""",
    "Preferences.kt": """package app.lawnchair.preferences2
import android.content.Context
class Pref<T>(var value: T)
fun <T> Pref<T>.firstCached() = value
object PreferenceManager2 {
    fun getInstance(context: Context) = this
    val hiddenApps = Pref(setOf("hidden#0"))
    val hiddenAppsInSearch = Pref("off")
    val maxAppSearchResultCount = Pref(5)
    val hidePrivateSpaceInSearch = Pref(false)
    val enableFuzzySearch = Pref(false)
}
""",
}


DELIVERY_FIXTURES = {
    "Log.kt": """package android.util
object Log { fun w(tag: String, msg: String) = println(msg) }
""",
    "BaseAllAppsAdapter.kt": """package com.android.launcher3.allapps
import com.android.launcher3.model.data.AppInfo
class BaseAllAppsAdapter {
    companion object { const val VIEW_TYPE_EMPTY_SEARCH = 4 }
    class AdapterItem(val viewType: Int) {
        var itemInfo: AppInfo? = null
        companion object { fun asApp(info: AppInfo) = AdapterItem(1).apply { itemInfo = info } }
    }
}
""",
    "LauncherModel.kt": """package com.android.launcher3
import com.android.launcher3.model.AllAppsList
import android.content.Context
class LauncherModel {
    val pending = mutableListOf<() -> Unit>()
    fun enqueueModelUpdateTask(action: (Any, Any, AllAppsList) -> Unit) {
        pending += { action(1, 2, AllAppsList()) }
    }
    fun flush() {
        pending.toList().forEach { it() }
        pending.clear()
    }
}
object LauncherAppState {
    val model = LauncherModel()
    fun getInstance(context: Context) = this
}
""",
    "AllAppsList.kt": """package com.android.launcher3.model
import com.android.launcher3.model.data.AppInfo
import android.content.ComponentName
class AllAppsList {
    val data = arrayListOf(AppInfo("微信", ComponentName("wx")), AppInfo("网易", ComponentName("wy")))
}
""",
}


def coroutines_jar(kind):
    artifact = f"kotlinx-coroutines-{kind}-jvm"
    location = CACHE / "caches/modules-2/files-2.1/org.jetbrains.kotlinx" / artifact / "1.11.0"
    override = os.environ.get(f"COROUTINES_{kind.upper()}_JAR")
    jar = Path(override) if override else next(location.glob(f"*/{artifact}-1.11.0.jar"), None)
    if not jar or not jar.is_file():
        raise SystemExit(f"Resolve {artifact}:1.11.0 or set COROUTINES_{kind.upper()}_JAR.")
    return jar.resolve()


def kotlin_tools():
    if compiler := shutil.which("kotlinc"):
        stdlib = Path(compiler).resolve().parents[1] / "lib/kotlin-stdlib.jar"
        if stdlib.is_file():
            return [compiler], stdlib
    homes = []
    if "GRADLE_HOME" in os.environ:
        homes.append(Path(os.environ["GRADLE_HOME"]))
    if gradle := shutil.which("gradle"):
        homes.append(Path(gradle).resolve().parents[1])
    homes.extend((CACHE / "wrapper/dists").glob("gradle-*/*/gradle-*"))
    for home in homes:
        lib = home / "lib"
        if any(lib.glob("kotlin-compiler-embeddable-*.jar")):
            return ["java", "-Xmx512m", "-cp", str(lib / "*"),
                    "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler"], next(lib.glob("kotlin-stdlib-[0-9]*.jar"))
    raise SystemExit("Install kotlinc or set GRADLE_HOME to the extracted Gradle distribution.")


def main():
    from dock import check_dock
    check_dock()
    jars = CACHE / "caches/modules-2/files-2.1/me.xdrop/fuzzywuzzy/1.4.0"
    jar = (Path(os.environ["FUZZYWUZZY_JAR"]) if "FUZZYWUZZY_JAR" in os.environ
           else next(jars.glob("*/fuzzywuzzy-1.4.0.jar"), None))
    if not jar or not jar.is_file() or hashlib.sha256(jar.read_bytes()).hexdigest() != FUZZY_DIGEST:
        raise SystemExit("Resolve me.xdrop:fuzzywuzzy:1.4.0 or set FUZZYWUZZY_JAR to the matching file.")
    compiler, stdlib = kotlin_tools()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--delivery", action="store_true", help="also test cancellation and retries")
    args = parser.parse_args()
    fixtures = FIXTURES.copy()
    java = ROOT / "src/com/android/launcher3/search"
    sources = [java / "StringMatcherUtility.java"]
    kotlin = [SOURCES / "SearchUtils.kt", SOURCES / "AppMatcher.kt"]
    classpath = [jar.resolve(), stdlib]
    suites = ["SearchTest"]
    if args.delivery:
        classpath.extend(coroutines_jar(kind) for kind in ("core", "test"))
        fixtures.update(DELIVERY_FIXTURES)
        sources.extend([java / "SearchAlgorithm.java", java / "SearchCallback.java"])
        kotlin.extend([SOURCES / "LawnchairAppSearchAlgorithm.kt", SOURCES / "ModelLoadedExtensions.kt"])
        suites.append("SearchDeliveryTest")
    with tempfile.TemporaryDirectory(prefix="launcher-search-") as tmp:
        dest = Path(tmp)
        for name, body in fixtures.items():
            (dest / name).write_text(body, encoding="utf-8")
        subprocess.run(["javac", "-d", dest, *dest.glob("*.java"), *sources], check=True)
        cp = os.pathsep.join(map(str, [dest, *classpath]))
        tests = dest / "checks.jar"
        kotlin.extend(HERE / (suite + ".kt") for suite in suites)
        subprocess.run([*compiler, "-no-stdlib", "-no-reflect", "-classpath", cp, "-d", tests,
                        *dest.glob("*.kt"), *kotlin], check=True)
        for suite in suites:
            subprocess.run(["java", "-cp", str(tests) + os.pathsep + cp,
                            "app.lawnchair.search.algorithms." + suite + "Kt"], check=True)


if __name__ == "__main__":
    main()
