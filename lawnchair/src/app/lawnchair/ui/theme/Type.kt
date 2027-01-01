/*
 * Copyright 2021, Lawnchair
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

package app.lawnchair.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.android.launcher3.R

private val base = Typography()
private val sarasa = FontFamily(Font(R.font.sarasa_ui_sc))

val Typography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = sarasa),
    displayMedium = base.displayMedium.copy(fontFamily = sarasa),
    displaySmall = base.displaySmall.copy(fontFamily = sarasa),
    headlineLarge = base.headlineLarge.copy(fontFamily = sarasa),
    headlineMedium = base.headlineMedium.copy(fontFamily = sarasa),
    headlineSmall = base.headlineSmall.copy(fontFamily = sarasa),
    titleLarge = base.titleLarge.copy(fontFamily = sarasa),
    titleMedium = base.titleMedium.copy(fontFamily = sarasa),
    titleSmall = base.titleSmall.copy(fontFamily = sarasa),
    bodyLarge = base.bodyLarge.copy(fontFamily = sarasa, letterSpacing = 0.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = sarasa, letterSpacing = 0.1.sp),
    bodySmall = base.bodySmall.copy(fontFamily = sarasa),
    labelLarge = base.labelLarge.copy(fontFamily = sarasa),
    labelMedium = base.labelMedium.copy(fontFamily = sarasa),
    labelSmall = base.labelSmall.copy(fontFamily = sarasa),
    displayLargeEmphasized = base.displayLargeEmphasized.copy(fontFamily = sarasa),
    displayMediumEmphasized = base.displayMediumEmphasized.copy(fontFamily = sarasa),
    displaySmallEmphasized = base.displaySmallEmphasized.copy(fontFamily = sarasa),
    headlineLargeEmphasized = base.headlineLargeEmphasized.copy(fontFamily = sarasa),
    headlineMediumEmphasized = base.headlineMediumEmphasized.copy(fontFamily = sarasa),
    headlineSmallEmphasized = base.headlineSmallEmphasized.copy(fontFamily = sarasa),
    titleLargeEmphasized = base.titleLargeEmphasized.copy(fontFamily = sarasa),
    titleMediumEmphasized = base.titleMediumEmphasized.copy(fontFamily = sarasa),
    titleSmallEmphasized = base.titleSmallEmphasized.copy(fontFamily = sarasa),
    bodyLargeEmphasized = base.bodyLargeEmphasized.copy(fontFamily = sarasa),
    bodyMediumEmphasized = base.bodyMediumEmphasized.copy(fontFamily = sarasa),
    bodySmallEmphasized = base.bodySmallEmphasized.copy(fontFamily = sarasa),
    labelLargeEmphasized = base.labelLargeEmphasized.copy(fontFamily = sarasa),
    labelMediumEmphasized = base.labelMediumEmphasized.copy(fontFamily = sarasa),
    labelSmallEmphasized = base.labelSmallEmphasized.copy(fontFamily = sarasa),
)
