package app.lawnchair.icons

import android.content.res.Resources
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.util.Log

internal inline fun PixelIconRule.render(
    resources: Resources,
    original: Drawable,
    load: (Int) -> Drawable? = { resources.getDrawable(it, null) },
): Drawable {
    return try {
        val art = load(drawableId) as? BitmapDrawable ?: return original
        if (art.intrinsicWidth <= 0 || art.intrinsicWidth != art.intrinsicHeight) return original

        // Both the adaptive drawable and launch animation expand the layers to 150%.
        // Scale Alipay within its solid blue margin, without enlarging the One UI mask.
        val foreground = InsetDrawable(art.mutate(), (1f - scalePercent / 150f) / 2f)
        // Integer bounds can leave a pixel uncovered on the right or bottom edge.
        val background = ColorDrawable(0xFF000000.toInt() or edgeRgb)
        CustomAdaptiveIconDrawable(background, foreground)
    } catch (e: RuntimeException) {
        Log.w("PixelIconRenderer", "Cannot load bundled icon $drawableId, keeping original", e)
        original
    }
}
