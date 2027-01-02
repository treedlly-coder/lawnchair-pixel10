package app.lawnchair.icons

import android.content.res.Resources
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.util.Log
import com.android.launcher3.R

internal fun PixelIconRule.render(
    resources: Resources,
    original: Drawable,
    load: (Int) -> Drawable? = { resources.getDrawable(it, null) },
): Drawable {
    fun fallback(): Drawable {
        loadFailures.incrementAndGet()
        return original
    }

    return try {
        val art = load(drawableId) as? BitmapDrawable ?: return fallback()
        if (art.intrinsicWidth <= 0 || art.intrinsicWidth != art.intrinsicHeight) return fallback()

        // Both the adaptive drawable and launch animation expand the layers to 150%.
        // Opposite vertical inset changes move the optical centre without stretching.
        val inset = (1f - scalePercent / 150f) / 2f
        val shift = offsetYPercent / 150f
        val foreground = InsetDrawable(art.mutate(), inset, inset + shift, inset, inset - shift)
        // Integer bounds can leave a pixel uncovered on the right or bottom edge.
        val background = ColorDrawable(0xFF000000.toInt() or edgeRgb)
        CustomAdaptiveIconDrawable(background, foreground).apply {
            // Full-bleed waves are a surface. The white base of the book is part of its plate.
            reliefEndPercent = when (drawableId) {
                R.drawable.p10_v3_earth -> 0
                R.drawable.p10_v3_weread -> 72
                else -> 100
            }
        }
    } catch (e: RuntimeException) {
        Log.w("PixelIconRenderer", "Cannot load bundled icon $drawableId, keeping original", e)
        fallback()
    }
}
