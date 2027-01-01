package android.util

object Log {
    fun w(tag: String, message: String, failure: Throwable) = println("$tag $message $failure")
}
