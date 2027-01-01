package android.os

object Build {
    object VERSION_CODES {
        const val S = 31
    }
}

class Looper {
    val queue = mutableListOf<Runnable>()
    val timers = mutableListOf<Pair<Handler, Runnable>>()
    fun expire() {
        val pending = timers.toList()
        timers.clear()
        pending.forEach { it.second.run() }
    }
    var quitting = false

    fun drain() {
        while (queue.isNotEmpty()) queue.removeAt(0).run()
    }

    companion object {
        val ui = Looper()
        lateinit var worker: Looper
        fun getMainLooper() = ui
    }
}

class Handler(private val looper: Looper) {
    fun post(run: Runnable): Boolean {
        if (looper.quitting) return false
        looper.queue.add(run)
        return true
    }

    fun postDelayed(run: Runnable, delay: Long) {
        check(delay > 0)
        looper.timers += this to run
    }
    fun hasCallbacks(run: Runnable) = looper.timers.any { it.first === this && it.second === run }
    fun removeCallbacksAndMessages(token: Any?) { looper.timers.removeAll { it.first === this } }
    fun removeCallbacks(run: Runnable) {
        looper.timers.removeAll { it.first === this && it.second === run }
        looper.queue.removeAll { it === run }
    }
}

class HandlerThread(name: String) {
    val looper = Looper()

    fun start() {
        Looper.worker = looper
    }

    fun quitSafely() {
        looper.quitting = true
    }
}
