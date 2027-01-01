package app.lawnchair.search.algorithms

import android.content.ComponentName
import android.content.Context
import app.lawnchair.preferences2.PreferenceManager2 as Prefs
import app.lawnchair.ui.preferences.components.HiddenAppsInSearch
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_DISABLED_LOCKED_USER
import com.android.launcher3.model.data.ItemInfoWithIcon.FLAG_DISABLED_QUIET_USER
import java.util.Locale

/** JVM regression checks for the production matcher. See run.py for the profile fixtures. */
fun main() {
    Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    val context = Context("self")
    val apps = listOf(
        AppInfo("微博", ComponentName("hidden")),
        AppInfo("微信", ComponentName("wx")),
        AppInfo("微店", ComponentName("priv"), user = 1),
        AppInfo("微云", ComponentName("work"), user = 2),
        AppInfo("微博国际", ComponentName("quiet"), user = 1, runtimeStatusFlags = FLAG_DISABLED_QUIET_USER),
        AppInfo("微爱", ComponentName("locked"), user = 1, runtimeStatusFlags = FLAG_DISABLED_LOCKED_USER),
        AppInfo("微视", ComponentName("removed"), user = 3),
        AppInfo("微我", ComponentName("self")),
        AppInfo("微信读书", componentName = null),
        AppInfo("Google Maps", ComponentName("gm")),
        AppInfo("Café", ComponentName("cafe")),
        AppInfo("文档助手", ComponentName("docs")),
        AppInfo("文档", ComponentName("docs2")),
    )
    var checks = 0
    fun verify(query: String, vararg expected: String) {
        val got = SearchUtils.match(context, apps, query).map { it.title }
        check(got == expected.toList()) {
            "query=$query expected=" + expected.toList() + " got=$got"
        }
        checks++
    }
    for (fuzzy in listOf(false, true)) {
        Prefs.enableFuzzySearch.value = fuzzy
        Prefs.hiddenAppsInSearch.value = HiddenAppsInSearch.NEVER
        Prefs.hidePrivateSpaceInSearch.value = false
        Prefs.maxAppSearchResultCount.value = 5
        verify("微", "微信", "微店", "微云")
        verify("信", "微信")
        verify("微爱")
        verify("微视")
        verify("CafE", "Café")
        verify("不存在")
        verify("")
        verify("    ")
        Prefs.hidePrivateSpaceInSearch.value = true
        verify("微", "微信", "微云")
        Prefs.hiddenAppsInSearch.value = HiddenAppsInSearch.IF_NAME_TYPED
        verify("微", "微信", "微云")
        verify("微博", "微博")
        Prefs.hiddenAppsInSearch.value = HiddenAppsInSearch.ALWAYS
        verify("微", "微博", "微信", "微云")
        Prefs.maxAppSearchResultCount.value = 2
        verify("微", "微博", "微信")
    }
    verify("gm", "Google Maps")
    verify("goo map", "Google Maps")
    verify("文档", "文档", "文档助手")
    println("PASS $checks local app search checks (mock profiles, real matcher)")
}
