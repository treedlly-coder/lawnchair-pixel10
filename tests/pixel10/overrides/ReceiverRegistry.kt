package android.content

import android.os.Handler

abstract class BroadcastReceiver {
    abstract fun onReceive(context: Context, intent: Intent)
}

class IntentFilter(action: String) {
    val actions = mutableSetOf(action)
    var scheme: String? = null
    fun addAction(action: String) { actions += action }
    fun addDataScheme(scheme: String) { this.scheme = scheme }
    fun hasAction(action: String) = action in actions
}

data class Data(val scheme: String, val schemeSpecificPart: String?)
class Intent(val action: String?, val data: Data? = null, val replacing: Boolean = false) {
    fun getBooleanExtra(name: String, fallback: Boolean) = if (name == EXTRA_REPLACING) replacing else fallback
    companion object {
        const val ACTION_PACKAGE_ADDED = "android.intent.action.PACKAGE_ADDED"
        const val ACTION_PACKAGE_CHANGED = "android.intent.action.PACKAGE_CHANGED"
        const val ACTION_PACKAGE_REMOVED = "android.intent.action.PACKAGE_REMOVED"
        const val ACTION_TIME_TICK = "android.intent.action.TIME_TICK"
        const val ACTION_TIME_CHANGED = "android.intent.action.TIME_SET"
        const val ACTION_TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED"
        const val ACTION_DATE_CHANGED = "android.intent.action.DATE_CHANGED"
        const val EXTRA_REPLACING = "android.intent.extra.REPLACING"
    }
}

open class TestReceiverRegistry {
    val listeners = mutableMapOf<BroadcastReceiver, IntentFilter>()
    var failRegistration: String? = null
    var failRemoval: BroadcastReceiver? = null
    var removals = 0
    fun registerReceiver(receiver: BroadcastReceiver, filter: IntentFilter, permission: String?, handler: Handler, flags: Int) {
        if (flags != Context.RECEIVER_NOT_EXPORTED || permission != null) throw AssertionError()
        if (failRegistration in filter.actions) throw SecurityException()
        if (listeners.put(receiver, filter) != null) throw AssertionError()
    }
    fun unregisterReceiver(receiver: BroadcastReceiver) {
        if (listeners.remove(receiver) == null) throw AssertionError("Invalid or duplicate unregister")
        removals++
        if (receiver === failRemoval) throw IllegalArgumentException("Already gone")
    }
}
