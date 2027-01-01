package app.lawnchair.ui.preferences.destinations

import android.content.Context
import android.os.UserManager
import app.lawnchair.util.App

/** A profile can lock while the overflow menu is open, before its list change arrives. */
internal fun editableHiddenKeys(context: Context, rows: List<App>): Set<String> {
    val users = context.getSystemService(UserManager::class.java) ?: return emptySet()
    val available = try {
        users.userProfiles.filterTo(mutableSetOf()) { user ->
            !users.isQuietModeEnabled(user) && users.isUserUnlocked(user)
        }
    } catch (_: SecurityException) {
        return emptySet()
    }
    return rows.asSequence().map { it.key }.filter { it.user in available }.mapTo(mutableSetOf()) { it.toString() }
}
