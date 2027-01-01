package app.lawnchair.util

import android.content.Context
import android.os.UserHandle
import android.os.UserManager

/** Check at the time of the action. A cached LauncherApps list can outlive a profile lock. */
internal fun availableProfiles(context: Context): Set<UserHandle> {
    val users = context.getSystemService(UserManager::class.java) ?: return emptySet()
    val profiles = try {
        users.userProfiles
    } catch (_: SecurityException) {
        return emptySet()
    }
    return profiles.filterTo(mutableSetOf()) { user ->
        try {
            !users.isQuietModeEnabled(user) && users.isUserUnlocked(user)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            // A profile can disappear after enumeration.
            false
        }
    }
}
