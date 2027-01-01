package android.view

class Choreographer {
    fun interface FrameCallback {
        fun doFrame(timeNanos: Long)
    }

    private val callbacks = mutableListOf<FrameCallback>()

    fun postFrameCallback(callback: FrameCallback) {
        check(callbacks.isEmpty()) { "Duplicate frame callback" }
        callbacks.add(callback)
    }

    fun postFrameCallbackDelayed(callback: FrameCallback, delayMillis: Long) {
        check(delayMillis > 0L)
        postFrameCallback(callback)
    }

    fun removeFrameCallback(callback: FrameCallback) {
        callbacks.removeAll { it === callback }
    }

    companion object {
        private val clock = Choreographer()
        fun getInstance() = clock
        fun isIdle() = clock.callbacks.isEmpty()

        fun tick(ms: Long) {
            val queued = clock.callbacks.toList()
            clock.callbacks.clear()
            queued.forEach { it.doFrame(ms * 1_000_000L) }
        }
    }
}
