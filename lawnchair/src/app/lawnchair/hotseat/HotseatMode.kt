package app.lawnchair.hotseat

import androidx.annotation.LayoutRes
import com.android.launcher3.R

sealed class HotseatMode(@LayoutRes val layoutResourceId: Int) {
    companion object {
        // An earlier version may have selected an external search widget.
        fun fromString(value: String): HotseatMode = if (value == "disabled") DisabledHotseat else LawnchairHotseat
    }
}

object LawnchairHotseat : HotseatMode(R.layout.search_container_hotseat) {
    override fun toString() = "lawnchair"
}

object DisabledHotseat : HotseatMode(R.layout.empty_view) {
    override fun toString() = "disabled"
}
