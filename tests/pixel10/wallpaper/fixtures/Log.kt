package android.util

object Log {
    fun w(tag: String, message: String, error: Throwable? = null) = 0
    fun d(tag: String, message: String) = 0
}
