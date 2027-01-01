package android.content

import android.os.PowerManager

class Intent
class IntentFilter(val action: String)
abstract class BroadcastReceiver {
    abstract fun onReceive(context: Context, intent: Intent)
}

class Context {
    val applicationContext get() = this
    val power = PowerManager()
    var receiver: BroadcastReceiver? = null

    fun <T> getSystemService(type: Class<T>) = type.cast(power)
    fun registerReceiver(callback: BroadcastReceiver, filter: IntentFilter, flags: Int) {
        check(receiver == null && filter.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        check(flags == RECEIVER_NOT_EXPORTED)
        receiver = callback
    }

    companion object {
        const val RECEIVER_NOT_EXPORTED = 4
    }
}
