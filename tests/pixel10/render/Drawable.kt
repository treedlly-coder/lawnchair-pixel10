package android.graphics.drawable

open class Drawable {
    var intrinsicWidth = 384
    var intrinsicHeight = 384
    var mutated = false
    fun mutate(): Drawable = apply { mutated = true }
}

open class AdaptiveIconDrawable(val background: Drawable?, val foreground: Drawable?) : Drawable()

class BitmapDrawable : Drawable()
class ColorDrawable(val color: Int) : Drawable()
class InsetDrawable(
    val inner: Drawable, val left: Float, val top: Float, val right: Float, val bottom: Float,
) : Drawable()
