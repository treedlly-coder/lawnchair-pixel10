package android.view

object HapticFeedbackConstants {
    const val GESTURE_END = 1
    const val GESTURE_THRESHOLD_ACTIVATE = 2
    const val CONTEXT_CLICK = 3
}

class View {
    val feedback = mutableListOf<Int>()
    fun performHapticFeedback(value: Int) = feedback.add(value)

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
