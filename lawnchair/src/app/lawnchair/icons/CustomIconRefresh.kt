package app.lawnchair.icons

import android.content.Context
import android.os.UserHandle
import app.lawnchair.util.availableProfiles
import com.android.launcher3.LauncherAppState
import com.android.launcher3.model.CacheDataUpdatedTask
import com.android.launcher3.util.ComponentKey

internal fun refreshCustomIcons(context: Context, targets: Collection<ComponentKey>) {
    if (targets.isEmpty()) return
    val byUser = targets.groupBy { it.user }.mapValues { (_, keys) ->
        keys.mapTo(hashSetOf()) { it.componentName.packageName }
    }
    refreshCustomIcons(context, byUser::get)
}

/**
 * Custom artwork is not an install event. The package/shortcut change tasks can delete
 * workspace items when a profile locks. Rebuild and bind only the icon cache, checking
 * availability on the model thread after any queued profile events.
 */
internal fun refreshCustomIcons(context: Context, packagesFor: (UserHandle) -> HashSet<String>?) {
    val model = LauncherAppState.INSTANCE.get(context).model
    model.enqueueModelUpdateTask { controller, data, apps ->
        for (user in availableProfiles(controller.context)) {
            val packages = packagesFor(user) ?: continue
            try {
                for (pkg in packages) controller.iconCache.updateIconsForPkg(pkg, user)
                CacheDataUpdatedTask(CacheDataUpdatedTask.OP_CACHE_UPDATE, user, packages)
                    .execute(controller, data, apps)
            } catch (_: SecurityException) {
                // Profile access changed mid-refresh. The loader revalidates icons on unlock.
            }
        }
    }
}
