package android.graphics

import app.lawnchair.blur.Buffer

class Paint(flags: Int) {
    companion object {
        const val FILTER_BITMAP_FLAG = 1
    }
}

class Shader {
    enum class TileMode { CLAMP }
}

object RenderEffect {
    fun createBlurEffect(x: Float, y: Float, mode: Shader.TileMode) = RenderEffect
}

class Matrix { fun reset() {} }
class Path { fun computeBounds(rect: RectF, exact: Boolean) {} }
class RectF {
    var left = 0f
    var top = 0f
    private var right = 0f
    private var bottom = 0f
    fun width() = right - left
    fun height() = bottom - top
    fun set(l: Float, t: Float, r: Float, b: Float) {
        left = l
        top = t
        right = r
        bottom = b
    }
}

class Bitmap {
    enum class Config { ARGB_8888 }
    val width = 200
    val height = 400
    var recycled = false

    fun recycle() {
        check(!recycled) { "Bitmap recycled twice" }
        recycled = true
    }

    companion object {
        fun createScaledBitmap(shot: Bitmap, w: Int, h: Int, filter: Boolean) = Bitmap()
        fun createBitmap(w: Int, h: Int, config: Config) = Bitmap()
        val frames = mutableListOf<Bitmap>()
        var duringWrap: (() -> Unit)? = null
        var wrapError = false

        fun wrapHardwareBuffer(buffer: Buffer, unused: Any?): Bitmap {
            check(!buffer.closed)
            duringWrap?.invoke()
            if (wrapError) throw IllegalArgumentException()
            return Bitmap().also { frames.add(it) }
        }
    }
}

class RecordingCanvas : Canvas()
open class Canvas(bitmap: Bitmap? = null) {
    fun translate(x: Float, y: Float) {}
    fun saveLayerAlpha(rect: RectF, alpha: Int) = 1
    fun clipPath(path: Path) {}
    fun concat(matrix: Matrix) {}
    var drawn: Bitmap? = null

    fun drawBitmap(bitmap: Bitmap, x: Float, y: Float, paint: Paint) {
        check(!bitmap.recycled)
        drawn = bitmap
    }

    fun drawRenderNode(node: RenderNode) {
        check(node.hasDisplayList())
        drawn = node.canvas.drawn
        check(drawn?.recycled == false)
    }

    fun save() = 1
    fun scale(w: Float, h: Float) {}
    fun restoreToCount(save: Int) {}
}

class RenderNode(name: String) {
    companion object {
        lateinit var last: RenderNode
    }

    init {
        last = this
    }

    private var valid = false
    var recordings = 0
    val canvas = RecordingCanvas()
    var translationX = 0f
    var pivotX = 0f
    var pivotY = 0f
    var scaleX = 0f
    var scaleY = 0f

    fun setRenderEffect(value: RenderEffect) {}
    fun setPosition(l: Int, t: Int, w: Int, h: Int) {}

    fun beginRecording(): RecordingCanvas {
        recordings++
        return canvas
    }

    fun endRecording() {
        valid = true
    }

    fun hasDisplayList() = valid

    fun discardDisplayList() {
        valid = false
        canvas.drawn = null
    }
}
