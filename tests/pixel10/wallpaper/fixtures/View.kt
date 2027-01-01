package android.view

object HapticFeedbackConstants {
    const val GESTURE_THRESHOLD_ACTIVATE = 2
    const val CONTEXT_CLICK = 3
}

class View {
    val feedback = mutableListOf<Int>()
    fun performHapticFeedback(value: Int) = feedback.add(value)
}
