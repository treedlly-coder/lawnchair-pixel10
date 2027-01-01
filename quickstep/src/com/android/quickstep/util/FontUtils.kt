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

package com.android.quickstep.util

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Typeface
import com.android.launcher3.R

object FontUtils {
    @JvmStatic
    fun getTypeFace(resources: Resources): Typeface {
        val typeface = resources.getFont(R.font.sarasa_ui_sc)
        val adjustment = resources.configuration.fontWeightAdjustment
        if (adjustment == Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED || adjustment == 0) {
            return typeface
        }
        return Typeface.create(typeface, (typeface.weight + adjustment).coerceIn(1, 1000), false)
    }
}
