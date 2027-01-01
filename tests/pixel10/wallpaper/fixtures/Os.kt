package android.os

class PowerManager {
    var isPowerSaveMode = false

    companion object {
        const val ACTION_POWER_SAVE_MODE_CHANGED = "power_save_mode_changed"
    }
}
