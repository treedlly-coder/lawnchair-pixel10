package app.lawnchair.ui.preferences.destinations

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.search.DrawerSearchPreference
import com.android.launcher3.R

@Composable
fun SearchPreferences() {
    PreferenceLayout(
        label = stringResource(R.string.search_bar_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
    ) {
        DrawerSearchPreference()
    }
}
