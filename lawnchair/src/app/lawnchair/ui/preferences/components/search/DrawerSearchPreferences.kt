package app.lawnchair.ui.preferences.components.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.not
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.preferences.components.HiddenAppsInSearchPreference
import app.lawnchair.ui.preferences.components.controls.MainSwitchPreference
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import com.android.launcher3.R
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.Executors.MODEL_EXECUTOR
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

@Composable
fun DrawerSearchPreference(
    modifier: Modifier = Modifier,
) {
    val prefs2 = preferenceManager2()
    val context = LocalContext.current

    val showDrawerSearchBar = !prefs2.hideAppDrawerSearchBar.getAdapter()
    val hiddenApps = prefs2.hiddenApps.getAdapter().state.value
    val hasPrivateSpace by produceState(initialValue = false) {
        val userCache = UserCache.INSTANCE.get(context)
        // The cache is filled on this executor, which may not have happened yet
        value = withContext(MODEL_EXECUTOR.asCoroutineDispatcher()) { userCache.hasPrivateSpace() }
    }

    MainSwitchPreference(
        adapter = showDrawerSearchBar,
        label = stringResource(id = R.string.show_app_search_bar),
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.general_label)) {
            if (hiddenApps.isNotEmpty()) {
                HiddenAppsInSearchPreference()
            }
            if (hasPrivateSpace) {
                SwitchPreference(
                    adapter = prefs2.hidePrivateSpaceInSearch.getAdapter(),
                    label = stringResource(id = R.string.hide_private_space_in_search_results),
                )
            }
            SwitchPreference(
                adapter = prefs2.autoShowKeyboardInDrawer.getAdapter(),
                label = stringResource(id = R.string.pref_search_auto_show_keyboard),
            )
            SwitchPreference(
                adapter = prefs2.enableFuzzySearch.getAdapter(),
                label = stringResource(id = R.string.fuzzy_search_title),
                description = stringResource(id = R.string.fuzzy_search_desc),
            )
            SliderPreference(
                label = stringResource(id = R.string.max_apps_result_count_title),
                adapter = prefs2.maxAppSearchResultCount.getAdapter(),
                valueRange = 2..10,
                step = 1,
            )
        }
    }
}

private fun UserCache.hasPrivateSpace() = userProfiles.any { getUserInfo(it).isPrivate }
