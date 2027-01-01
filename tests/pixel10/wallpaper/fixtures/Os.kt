package android.os

object Build {
    object VERSION_CODES {
        const val S = 31
    }
}

class Looper {
    val queue = mutableListOf<Runnable>()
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

    fun removeCallbacks(run: Runnable) {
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
