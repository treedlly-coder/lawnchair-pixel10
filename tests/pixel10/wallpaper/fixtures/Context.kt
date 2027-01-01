package android.content

import android.view.WindowManager

class Context {
    val resources = android.content.res.Resources()
    val window = WindowManager()
    fun <T> getSystemService(type: Class<T>) = type.cast(window)
}
