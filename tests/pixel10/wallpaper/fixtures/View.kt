package android.view

class View {
    val isAttachedToWindow = true
    val rootView get() = this
    val viewTreeObserver = ViewTreeObserver()
    fun transformMatrixToLocal(matrix: android.graphics.Matrix) {}
    fun invalidate() {}
}

class ViewTreeObserver {
    fun interface OnPreDrawListener { fun onPreDraw(): Boolean }
    val isAlive = true
    fun addOnPreDrawListener(cb: OnPreDrawListener) {}
    fun removeOnPreDrawListener(cb: OnPreDrawListener) {}
}

class WindowManager {
    val currentWindowMetrics get() = this
    val bounds get() = this
    val isCrossWindowBlurEnabled = false
    fun width() = 1080
    fun height() = 2424
}

object CrossWindowBlurListeners {
    const val CROSS_WINDOW_BLUR_SUPPORTED = false
}
