package com.android.launcher3.util

object Executors {
    val MAIN_EXECUTOR = java.util.concurrent.Executor { android.os.Looper.ui.queue.add(it) }
    val THREAD_POOL_EXECUTOR = java.util.concurrent.Executor { android.os.Looper.worker.queue.add(it) }
}
