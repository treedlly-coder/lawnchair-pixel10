package app.lawnchair.taskbar.allapps

import android.content.Context
import android.util.AttributeSet
import app.lawnchair.search.algorithms.LawnchairAppSearchAlgorithm
import com.android.launcher3.Utilities
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.android.launcher3.search.SearchAlgorithm

class TaskbarAppsSearchContainerLayout(context: Context, attrs: AttributeSet?) : AppsSearchContainerLayout(context, attrs) {
    override fun createSearchAlgorithm(): SearchAlgorithm<AdapterItem> =
        LawnchairAppSearchAlgorithm(context) { query -> isAttachedToWindow && Utilities.trim(text) == query }
}
