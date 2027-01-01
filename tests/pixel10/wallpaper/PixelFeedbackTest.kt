package app.lawnchair.util

import android.content.Context
import android.content.Intent
import com.google.android.msdl.data.model.FeedbackLevel
import com.google.android.msdl.domain.MSDLPlayer

private fun batterySaver() {
    val context = Context()
    context.power.isPowerSaveMode = true
    check(PowerSaver.isOn(context))
    for (saving in listOf(false, true, false)) {
        context.power.isPowerSaveMode = saving
        checkNotNull(context.receiver).onReceive(context, Intent())
        check(PowerSaver.isOn(context) == saving)
    }
    check(PixelScroll.changes == listOf(false, true, false))
    println("PASS: scroll power changes use one process-wide receiver")
}

private fun nativeHaptics() {
    for (level in FeedbackLevel.entries) {
        val view = android.view.View()
        MSDLPlayer.SYSTEM_FEEDBACK_LEVEL = level
        PixelHaptics.drawer(view, swipe = true)
        PixelHaptics.drawer(view, swipe = false)
        val expected = when (level) {
            FeedbackLevel.NO_FEEDBACK -> emptyList()
            FeedbackLevel.MINIMAL, FeedbackLevel.DEFAULT -> listOf(2)
            FeedbackLevel.EXPRESSIVE -> listOf(2, 3)
        }
        check(view.feedback == expected)
    }
    println("PASS: drawer feedback for all four levels, including disabled")
}

fun main() {
    nativeHaptics()
    batterySaver()
}
