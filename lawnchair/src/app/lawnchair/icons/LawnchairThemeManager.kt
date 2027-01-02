package app.lawnchair.icons

import app.lawnchair.preferences.PreferenceChangeListener
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.concurrent.annotations.Ui
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.util.DaggerSingletonTracker
import com.android.launcher3.util.LooperExecutor
import javax.inject.Inject

@LauncherAppSingleton
class LawnchairThemeManager
@Inject
constructor(
    @Ui private val uiExecutor: LooperExecutor,
    lifecycle: DaggerSingletonTracker,
    prefs: PreferenceManager,
) : ThemeManager() {
    private val statePrefs = listOf(
        prefs.iconRelief,
        prefs.shadowBGIcons,
        prefs.coloredBackgroundLightness,
    )

    private val prefListener = PreferenceChangeListener {
        uiExecutor.execute { verifyIconState() }
    }

    init {
        iconState = currentIconState()
        statePrefs.forEach { it.addListener(prefListener) }

        lifecycle.addCloseable {
            statePrefs.forEach { it.removeListener(prefListener) }
        }
    }

    private fun verifyIconState() {
        val newState = currentIconState()
        if (newState == iconState) return
        iconState = newState

        listeners.forEach { it.onThemeChanged() }
    }

    private fun currentIconState() = IconState(statePrefs.joinToString(",") { it.get().toString() })
}
