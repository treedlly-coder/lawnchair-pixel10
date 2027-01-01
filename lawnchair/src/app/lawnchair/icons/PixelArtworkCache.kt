package app.lawnchair.icons

import android.content.res.Resources
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/**
 * Only for the bundled, configuration-independent 384px nodpi art. Mutating a
 * BitmapDrawable detaches it from the framework's weakly cached constant state.
 * Keep three recent states (at most ~1.7 MiB of ARGB pixels), never live layers
 * with shared bounds, callbacks, user badges or animation state.
 */
internal class PixelArtworkCache(private val resources: Resources) {
    private val recent = LinkedHashMap<Int, Drawable.ConstantState>(4, 0.75f, true)

    @Synchronized
    fun load(id: Int): Drawable? {
        recent[id]?.let { return it.newDrawable(resources) }
        val drawable = resources.getDrawable(id, null) as? BitmapDrawable ?: return null
        if (drawable.bitmap.width == 384 && drawable.bitmap.height == 384) {
            drawable.constantState?.let { state ->
                recent[id] = state
                if (recent.size > 3) recent.remove(recent.keys.first())
            }
        }
        return drawable
    }

    @Synchronized
    fun clear() = recent.clear()
}
