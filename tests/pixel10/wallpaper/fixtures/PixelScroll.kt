package app.lawnchair.util

object PixelScroll {
    val changes = mutableListOf<Boolean>()
    fun onPowerSaveChanged(saving: Boolean) {
        changes += saving
    }
}
