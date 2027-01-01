import android.content.Context
import app.lawnchair.data.LauncherDbMigration
import app.lawnchair.ui.preferences.destinations.editableHiddenKeys
import app.lawnchair.ui.preferences.destinations.updatedHiddenApps
import app.lawnchair.util.App
import java.io.File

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

fun main(args: Array<String>) {
    val context = Context(File(args.single()))
    hidden(context)
    val legacy = context.getDatabasePath("launcher.db")
    val current = context.getDatabasePath("launcher_5_by_5.db")
    current.writeText("existing workspace")
    legacy.writeText("old layout")
    LauncherDbMigration.migrateLegacyDatabase(context, current.name)
    check(current.readText() == "existing workspace" && legacy.exists())
    current.delete()
    File("${legacy.path}-journal").writeText("journal")
    LauncherDbMigration.migrateLegacyDatabase(context, current.name)
    check(current.readText() == "old layout" && !legacy.exists())
    check(File("${current.path}-journal").readText() == "journal")
    println("PASS existing grid database preserved and legacy layout carried forward")
}
