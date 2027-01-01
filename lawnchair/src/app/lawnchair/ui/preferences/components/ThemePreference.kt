package app.lawnchair.ui.preferences.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import com.android.launcher3.R

object ThemeChoice {
    const val LIGHT = "light"
    const val DARK = "dark"
    const val SYSTEM = "system"
}

val themeEntries = listOf(
    ListPreferenceEntry(ThemeChoice.LIGHT) { stringResource(id = R.string.theme_light) },
    ListPreferenceEntry(ThemeChoice.DARK) { stringResource(id = R.string.theme_dark) },
    ListPreferenceEntry(ThemeChoice.SYSTEM) {
        stringResource(id = R.string.theme_system_default)
    },
)

@Composable
fun ThemePreference() {
    ListPreference(
        adapter = preferenceManager().launcherTheme.getAdapter(),
        entries = themeEntries,
        label = stringResource(id = R.string.theme_label),
    )
}
