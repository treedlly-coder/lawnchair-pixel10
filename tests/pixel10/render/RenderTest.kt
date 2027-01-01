package app.lawnchair.icons

import android.content.res.Resources
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import kotlin.math.abs

class CustomAdaptiveIconDrawable(bg: Drawable, fg: Drawable) : AdaptiveIconDrawable(bg, fg)

fun main() {
    val rule = pixelIconRules.getValue("com.spotify.music")
    val legacy = BitmapDrawable()
    val adaptive = CustomAdaptiveIconDrawable(Drawable(), Drawable())
    val resources = Resources { id ->
        check(id == rule.drawableId)
        BitmapDrawable()
    }
    var previousArt: Drawable? = null
    for (original in listOf(legacy, adaptive, Drawable())) {
        val result = rule.render(resources, original) as CustomAdaptiveIconDrawable
        check(result !== original && !original.mutated)
        val layer = result.foreground as InsetDrawable
        check(layer.inner is BitmapDrawable && layer.inner.mutated && layer.inner !== previousArt)
        previousArt = layer.inner
        check(abs((1f - 2f * layer.inset) * 1.5f - 1f) < 1e-6f)
        check((result.background as ColorDrawable).color == 0xFF1ED760.toInt())
    }

    val missing = Resources { throw Resources.NotFoundException() }
    check(rule.render(missing, adaptive) === adaptive)
    val nonSquare = BitmapDrawable().apply { intrinsicHeight /= 2 }
    val empty = BitmapDrawable().apply {
        intrinsicWidth = 0
        intrinsicHeight = 0
    }
    for (invalid in listOf(null, Drawable(), nonSquare, empty)) {
        check(rule.render(Resources { invalid }, legacy) === legacy)
    }
    println("PASS: isolated full-bleed adaptive layers, opaque background and original icon fallback (JVM)")
}
