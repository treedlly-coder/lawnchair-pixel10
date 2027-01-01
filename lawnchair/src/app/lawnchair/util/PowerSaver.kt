package app.lawnchair.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager

/** Track battery saver for scroll frame-rate votes, including changes during a fling. */
object PowerSaver {
    private var registered = false
    private var saving = false

    @JvmStatic
    fun isOn(context: Context): Boolean {
        if (!registered) {
            val app = context.applicationContext
            val power = app.getSystemService(PowerManager::class.java) ?: return false
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val enabled = power.isPowerSaveMode
                    if (enabled == saving) return
                    saving = enabled
                    PixelScroll.onPowerSaveChanged(enabled)
                }
            }
            app.registerReceiver(
                receiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED,
            )
            saving = power.isPowerSaveMode
            registered = true
        }
        return saving
    }
}
