/*
 * Copyright 2026, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.icons

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.FakeLauncherPrefs
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.util.AllModulesForTest
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.FakePrefsModule
import com.android.launcher3.util.SandboxApplication
import com.android.launcher3.util.TestUtil
import com.google.common.truth.Truth.assertThat
import dagger.Component
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class LawnchairThemeManagerTest {

    @get:Rule val context = SandboxApplication()

    private lateinit var themeManager: ThemeManager
    private lateinit var prefs: PreferenceManager

    @Before
    fun setUp() {
        context.initDaggerComponent(DaggerLawnchairThemeManagerTestComponent.builder())
        themeManager = ThemeManager.INSTANCE[context]
        prefs = PreferenceManager.INSTANCE[context]
        waitForPreferenceChanges()
    }

    @Test
    fun `changing shadow background updates the icon state and notifies listeners`() {
        val previousState = themeManager.iconState
        var callbackCalled = false
        themeManager.addChangeListener { callbackCalled = true }

        prefs.shadowBGIcons.set(!prefs.shadowBGIcons.get())
        waitForPreferenceChanges()

        assertThat(themeManager.iconState).isNotEqualTo(previousState)
        assertThat(callbackCalled).isTrue()
    }

    @Test
    fun `icon relief defaults to floating and every style change invalidates cached icons`() {
        assertThat(prefs.iconRelief.defaultValue).isEqualTo(2)
        var changes = 0
        themeManager.addChangeListener { changes++ }
        for (style in listOf(0, 1, 2)) {
            val previous = themeManager.iconState
            prefs.iconRelief.set(style)
            waitForPreferenceChanges()
            assertThat(themeManager.iconState).isNotEqualTo(previous)
        }
        assertThat(changes).isEqualTo(3)
    }

    private fun waitForPreferenceChanges() {
        TestUtil.runOnExecutorSync(MAIN_EXECUTOR) {}
    }
}

@LauncherAppSingleton
@Component(
    modules = [AllModulesForTest::class, FakePrefsModule::class, ThemeManagerModule::class]
)
interface LawnchairThemeManagerTestComponent : LauncherAppComponent {

    override fun getLauncherPrefs(): FakeLauncherPrefs

    @Component.Builder
    interface Builder : LauncherAppComponent.Builder {

        override fun build(): LawnchairThemeManagerTestComponent
    }
}
