package app.lawnchair.search.algorithms

import android.content.Context
import android.os.Process
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.ui.preferences.components.HiddenAppsInSearch
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_DISABLED_LOCKED_USER
import com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_DISABLED_QUIET_USER
import com.android.launcher3.pm.UserCache
import com.android.launcher3.search.StringMatcherUtility
import java.text.Normalizer
import java.util.Locale

internal object SearchUtils {
    private val diacritics = "\\p{M}+".toRegex()

    fun match(context: Context, apps: List<AppInfo>, query: String): List<AppInfo> {
        val prefs = PreferenceManager2.getInstance(context)
        val hidden = prefs.hiddenApps.firstCached()
        val visibility = prefs.hiddenAppsInSearch.firstCached()
        val hidePrivate = prefs.hidePrivateSpaceInSearch.firstCached()
        val users = UserCache.INSTANCE.get(context)
        // Work from the model's profile cache and quiet/locked flags. Exclude removed profiles
        // while the list is being rebound and avoid a UserManager call on every keystroke.
        val allowedProfiles = users.userProfiles.filterTo(hashSetOf(Process.myUserHandle())) { user ->
            !hidePrivate || !users.getUserInfo(user).isPrivate
        }
        val maxResults = prefs.maxAppSearchResultCount.firstCached().coerceIn(2, 10)
        val visible = apps.asSequence().filter { app ->
            val component = app.componentName ?: return@filter false
            component.packageName != context.packageName &&
                app.user in allowedProfiles &&
                (app.runtimeStatusFlags and (FLAG_DISABLED_LOCKED_USER or FLAG_DISABLED_QUIET_USER)) == 0 &&
                (hidden.isEmpty() || visibility == HiddenAppsInSearch.ALWAYS ||
                    app.toComponentKey().toString() !in hidden ||
                    (visibility == HiddenAppsInSearch.IF_NAME_TYPED && app.title.toString().equals(query, ignoreCase = true)))
        }
        val normalized = stripDiacritics(query).lowercase(Locale.getDefault())
        if (normalized.isBlank()) return emptyList()
        if (!prefs.enableFuzzySearch.firstCached()) {
            val matcher = StringMatcherUtility.StringMatcher.getInstance()
            return visible.filter { StringMatcherUtility.matches(normalized, stripDiacritics(it.title.toString()), matcher) }
                .take(maxResults)
                .toList()
        }

        val matcher = AppMatcher(normalized)
        return visible.mapNotNull { app ->
            val result = matcher.match(stripDiacritics(app.title.toString()))
            if (result.type == MatchType.NO_MATCH) null else app to result
        }.sortedWith(compareBy({ it.second.type.priority }, { -it.second.score }))
            .take(maxResults)
            .map { it.first }
            .toList()
    }

    private fun stripDiacritics(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFKD).replace(diacritics, "")
}
