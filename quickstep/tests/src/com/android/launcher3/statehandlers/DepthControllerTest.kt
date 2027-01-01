/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.statehandlers

import android.app.WallpaperManager
import android.os.IBinder
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.launcher3.Flags
import com.android.launcher3.Flags.FLAG_ENABLE_EXPRESSIVE_FOLDER_EXPANSION
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherRootView
import com.android.launcher3.LauncherState
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.uioverrides.QuickstepLauncher
import junit.framework.TestCase.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.reset
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`

@EnableFlags(Flags.FLAG_ENABLE_SCALING_REVEAL_HOME_ANIMATION)
@SmallTest
@RunWith(AndroidJUnit4::class)
class DepthControllerTest {
    @get:Rule(order = 0) val setFlagsRule = SetFlagsRule()

    private lateinit var underTest: DepthController
    @Mock private lateinit var launcher: QuickstepLauncher
    @Mock private lateinit var stateManager: StateManager<LauncherState, Launcher>
    @Mock private lateinit var wallpaperManager: WallpaperManager
    @Mock private lateinit var rootView: LauncherRootView
    @Mock private lateinit var windowToken: IBinder

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        `when`(launcher.stateManager).thenReturn(stateManager)
        `when`(launcher.getSystemService(WallpaperManager::class.java)).thenReturn(wallpaperManager)
        `when`(launcher.rootView).thenReturn(rootView)
        `when`(rootView.windowToken).thenReturn(windowToken)
        underTest = DepthController(launcher, true)
    }

    @Test
    fun disabledDepthDoesNotChangeWallpaper() {
        `when`(stateManager.state).thenReturn(LauncherState.NORMAL)
        DepthController(launcher, false).stateDepth.value = 1f
        verifyNoMoreInteractions(wallpaperManager)
    }

    @Test
    @DisableFlags(FLAG_ENABLE_EXPRESSIVE_FOLDER_EXPANSION)
    fun whenExpressiveFolderExpansionFalse_onlySetDepth() {
        `when`(stateManager.state).thenReturn(LauncherState.NORMAL)
        assertNull(underTest.folderZoom)
        underTest.stateDepth.value = 1f
        verify(wallpaperManager).setWallpaperZoomOut(windowToken, 1f)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_EXPRESSIVE_FOLDER_EXPANSION)
    fun wallpaperZoom_setsWallpaperZoom() {
        val zoom = 0.75f
        underTest.folderZoom.value = zoom
        verify(wallpaperManager).setWallpaperZoomOut(windowToken, zoom)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_EXPRESSIVE_FOLDER_EXPANSION)
    fun wallpaperZoom_andStateDepth_setsMaxWallpaperZoom() {
        `when`(stateManager.state).thenReturn(LauncherState.NORMAL)
        val folderZoom = 0.8f
        val stateDepth = 0.5f
        underTest.stateDepth.value = stateDepth
        underTest.folderZoom.value = folderZoom

        // wallpaperZoom should be max of folderZoom and stateDepth
        verify(wallpaperManager, atLeastOnce()).setWallpaperZoomOut(windowToken, folderZoom)

        reset(wallpaperManager)

        val folderZoom2 = 0.6f
        val stateDepth2 = 1f
        underTest.folderZoom.value = folderZoom2
        underTest.stateDepth.value = stateDepth2

        verify(wallpaperManager, atLeastOnce()).setWallpaperZoomOut(windowToken, stateDepth2)
    }
}
