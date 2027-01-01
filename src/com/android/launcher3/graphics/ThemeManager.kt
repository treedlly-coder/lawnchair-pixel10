/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.launcher3.graphics

import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.util.DaggerSingletonObject
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject

/** Fixed icon mask and cache state shared across launcher surfaces */
@LauncherAppSingleton
open class ThemeManager @Inject constructor() {
    var iconState = IconState()
        protected set

    val iconShape
        get() = ShapeDelegate

    val folderShape
        get() = ShapeDelegate

    protected val listeners = CopyOnWriteArrayList<ThemeChangeListener>()

    fun addChangeListener(listener: ThemeChangeListener) = listeners.add(listener)

    fun removeChangeListener(listener: ThemeChangeListener) = listeners.remove(listener)

    data class IconState(val appearance: String = "") {
        val shapeRadius: Float get() = 1f

        // Invalidate pre-specialization rows, including a restored system or custom mask.
        fun toUniqueId() = "oneui-v1:color:$appearance"
    }

    /** Interface for receiving theme change events */
    fun interface ThemeChangeListener {
        fun onThemeChanged()
    }

    companion object {

        @JvmField val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getThemeManager)
    }
}
