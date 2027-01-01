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

class Bitmap {
    val width = 200
    val height = 400
    var recycled = false

    fun recycle() {
        check(!recycled) { "Bitmap recycled twice" }
        recycled = true
    }

    companion object {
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

class Canvas {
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
    val canvas = Canvas()

    fun setRenderEffect(value: RenderEffect) {}
    fun setPosition(l: Int, t: Int, w: Int, h: Int) {}

    fun beginRecording(): Canvas {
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
