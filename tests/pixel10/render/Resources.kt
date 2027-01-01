package android.content.res

import android.graphics.drawable.Drawable

class Resources(private val load: (Int) -> Drawable?) {
    fun getDrawable(id: Int, theme: Any?) = load(id)
    class NotFoundException : RuntimeException()
}
