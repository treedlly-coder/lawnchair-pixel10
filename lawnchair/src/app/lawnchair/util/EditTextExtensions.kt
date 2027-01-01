package app.lawnchair.util

import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.widget.EditText
import androidx.annotation.ColorInt

object EditTextExtensions {
    @JvmStatic
    fun EditText.setCursorColor(@ColorInt color: Int) {
        textCursorDrawable?.colorFilter = BlendModeColorFilter(color, BlendMode.SRC)
    }

    @JvmStatic
    fun EditText.setTextSelectHandleColor(@ColorInt color: Int) {
        listOf(textSelectHandle, textSelectHandleLeft, textSelectHandleRight).forEach {
            it?.colorFilter = BlendModeColorFilter(color, BlendMode.SRC_IN)
        }
    }
}
