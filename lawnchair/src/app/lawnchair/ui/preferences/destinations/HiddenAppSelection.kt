package app.lawnchair.ui.preferences.destinations

import android.content.Context
import app.lawnchair.util.App
import app.lawnchair.util.availableProfiles
import com.android.launcher3.util.ComponentKey

/** A profile can lock while the overflow menu is open, before its list change arrives. */
internal fun editableHiddenKeys(context: Context, rows: List<App>): Set<String> {
    val available = availableProfiles(context)
    return rows.asSequence().map { it.key }.filter { it.user in available }.mapTo(mutableSetOf()) { it.toString() }
}

/** A stale row or edit dialog must not change a locked profile's hidden state. */
internal fun updatedHiddenApps(
    context: Context,
    hidden: Set<String>,
    target: ComponentKey,
    hide: Boolean,
): Set<String>? {
    if (target.user !in availableProfiles(context)) return null
    return if (hide) hidden + target.toString() else hidden - target.toString()
}
