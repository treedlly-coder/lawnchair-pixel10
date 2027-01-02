package app.lawnchair.icons

import android.content.res.Resources
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import kotlin.math.abs

class CustomAdaptiveIconDrawable(bg: Drawable, fg: Drawable) : AdaptiveIconDrawable(bg, fg) {
    var reliefEndPercent = 100
}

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
        check(abs((1f - layer.left - layer.right) * 1.5f - 1f) < 1e-6f)
        check((result.background as ColorDrawable).color == 0xFF41BF71.toInt())
    }

    val rail = pixelIconRules.getValue("com.MobileTicket")
    for (item in pixelIconRules.values.distinct()) {
        val layer = (item.render(Resources { BitmapDrawable() }, legacy) as CustomAdaptiveIconDrawable)
            .foreground as InsetDrawable
        check(abs((1f - layer.left - layer.right) * 150f - item.scalePercent) < .0001f)
        check(abs(layer.left + layer.right - layer.top - layer.bottom) < .0001f)
        check(abs((layer.top - layer.bottom) * 75f - item.offsetYPercent) < .0001f)
        // No exposed plate beyond the edge of a translated, gradient-backed bitmap.
        check(item.scalePercent >= 100 + 2 * abs(item.offsetYPercent))
    }
    val missing = Resources { throw Resources.NotFoundException() }
    val before = rail.loadFailures.get()
    check(rail.render(missing, adaptive) === adaptive)
    check(rail.loadFailures.get() != before)
    check(rule.loadFailures.get() == 0L)
    val retry = rail.loadFailures.get()
    check(rail.render(Resources { BitmapDrawable() }, legacy) !== legacy)
    check(rail.loadFailures.get() == retry)
    check(rule.render(missing, adaptive) === adaptive)
    val nonSquare = BitmapDrawable().apply { intrinsicHeight /= 2 }
    val empty = BitmapDrawable().apply {
        intrinsicWidth = 0
        intrinsicHeight = 0
    }
    for (invalid in listOf(null, Drawable(), nonSquare, empty)) {
        check(rule.render(Resources { invalid }, legacy) === legacy)
    }
    check(rule.loadFailures.get() == 5L)
    for ((pkg, end) in listOf("com.google.earth" to 0, "com.tencent.weread" to 72, "notion.id" to 100)) {
        val icon = pixelIconRules.getValue(pkg).render(Resources { BitmapDrawable() }, legacy)
        check((icon as CustomAdaptiveIconDrawable).reliefEndPercent == end)
    }
    println("PASS: adaptive layers, opaque background, revision checks and retryable icon fallback (JVM)")
}
