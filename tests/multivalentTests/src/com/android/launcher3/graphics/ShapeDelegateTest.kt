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

package com.android.launcher3.graphics

import android.graphics.Path
import android.graphics.Rect
import android.graphics.Region
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.icons.OneUiMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShapeDelegateTest {
    @Test
    fun launcherAndBitmapFactoryUseSameContour() {
        val bounds = Rect(20, 40, 220, 240)
        val clip = Region(bounds)
        val factory = Region().apply { setPath(OneUiMask.path(bounds), clip) }
        val launcher = Region().apply {
            setPath(Path().apply { ShapeDelegate.addToPath(this, 20f, 40f, 100f) }, clip)
        }
        assertEquals(factory, launcher)
        // A point outside a circle, inside the One UI corner.
        assertTrue(launcher.contains(45, 65))
        assertFalse(launcher.contains(22, 42))
        assertTrue(launcher.contains(120, 140))
    }

    @Test
    fun folderRevealBeginsAtIconAndEndsAtPanel() {
        val bounds = Rect(0, 0, 200, 200)
        val clip = Region(bounds)
        fun reveal(progress: Float) = Region().apply {
            val path = Path()
            OneUiMask.addReveal(path, 0f, 0f, 200f, 200f, 12f, progress)
            setPath(path, clip)
        }
        assertEquals(Region().apply { setPath(ShapeDelegate.getPath(200f), clip) }, reveal(0f))
        assertFalse(reveal(0f).contains(7, 7))
        assertTrue(reveal(1f).contains(7, 7))
        assertFalse(reveal(1f).contains(0, 0))
    }
}
