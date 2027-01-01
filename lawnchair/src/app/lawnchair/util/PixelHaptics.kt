package app.lawnchair.util

import android.view.HapticFeedbackConstants
import android.view.View
import com.google.android.msdl.data.model.FeedbackLevel
import com.google.android.msdl.domain.MSDLPlayer

/** Android supplies the waveform. Keep the original per-action minimum feedback levels. */
object PixelHaptics {
    fun gestureEnd(view: View) {
        if (MSDLPlayer.SYSTEM_FEEDBACK_LEVEL >= FeedbackLevel.MINIMAL) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
        }
    }

    @JvmStatic
    fun drawer(view: View, swipe: Boolean) {
        val required = if (swipe) FeedbackLevel.MINIMAL else FeedbackLevel.EXPRESSIVE
        if (MSDLPlayer.SYSTEM_FEEDBACK_LEVEL < required) return
        val feedback = if (swipe) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CONTEXT_CLICK
        view.performHapticFeedback(feedback)
    }
}
