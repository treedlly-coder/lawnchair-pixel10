"""Host checks for profile boundaries and preservation of the current layout on update."""
import os
from pathlib import Path
import runpy
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
APP = ROOT / "lawnchair/src/app/lawnchair"
FIXTURES = {
    "android.content": """
class Context(private val root: java.io.File) {
    val users = android.os.UserManager()
    fun getDatabasePath(name: String) = root.resolve(name)
    fun getSharedPreferences(name: String, mode: Int) = this
    fun getString(key: String, fallback: String) = fallback
    fun <T> getSystemService(type: Class<T>): T? = if (type.isInstance(users)) type.cast(users) else null
    companion object { const val MODE_PRIVATE = 0 }
}""",
    "com.android.launcher3": """object LauncherFiles { const val SHARED_PREFERENCES_KEY = "prefs" }""",
    "com.android.launcher3.util": """
class ComponentKey(val user: android.os.UserHandle) {
    override fun toString() = "example/#${user.id}"
}""",
    "app.lawnchair.util": """
class App(id: Int) {
    val key = com.android.launcher3.util.ComponentKey(android.os.UserHandle(id))
}""",
    "android.os": """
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
                        APP / "data/LauncherDbMigration.kt",
                        APP / "ui/preferences/destinations/HiddenAppSelection.kt",
                        APP / "util/AvailableProfiles.kt"], check=True)
        subprocess.run(["java", "-cp", os.pathsep.join((tmp, cp)), "PrivacyTestKt", tmp], check=True)


if __name__ == "__main__":
    main()
