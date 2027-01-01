package app.lawnchair.ui.theme

import android.content.Context
import androidx.annotation.ColorInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.core.graphics.ColorUtils
import app.lawnchair.theme.UiColorMode
import app.lawnchair.theme.color.tokens.ColorTokens
import com.android.launcher3.R
import com.android.launcher3.util.Themes

@JvmOverloads
fun Context.getAccentColor(darkTheme: Boolean = Themes.getAttrBoolean(this, R.attr.isMainColorDark)): Int {
    return ColorTokens.ColorAccent.resolveColor(this, if (darkTheme) UiColorMode.Dark else UiColorMode.Light)
}

@ColorInt
fun lightenColor(@ColorInt color: Int): Int {
    var newColor = color
    val outHsl = floatArrayOf(0f, 0f, 0f)
    ColorUtils.colorToHSL(color, outHsl)

    while (ColorUtils.calculateContrast(newColor, 0xFF000000.toInt()) < 6.5) {
        outHsl[2] += 0.05F
        newColor = ColorUtils.HSLToColor(outHsl)
    }

    return newColor
}

fun Context.getSystemAccent(darkTheme: Boolean): Int {
    return getColor(if (darkTheme) R.color.system_accent1_100 else R.color.system_accent1_600)
}

@Composable
fun preferenceGroupColor() = (if (isSelectedThemeDark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceBright)

@Composable
fun dividerColor() = MaterialTheme.colorScheme.outlineVariant
