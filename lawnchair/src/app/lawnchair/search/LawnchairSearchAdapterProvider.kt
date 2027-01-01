package app.lawnchair.search

import android.view.View
import com.android.launcher3.BubbleTextView
import com.android.launcher3.allapps.ActivityAllAppsContainerView
import com.android.launcher3.allapps.search.DefaultSearchAdapterProvider
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.views.ActivityContext

/**
 * App results use the same BubbleTextView and click handlers as the drawer. Native icon rows
 * bypass DefaultSearchAdapterProvider.onBindView, so resolve the bound icon at Enter time.
 */
class LawnchairSearchAdapterProvider(
    launcher: ActivityContext,
    private val appsView: ActivityAllAppsContainerView<*>,
) : DefaultSearchAdapterProvider(launcher) {
    private var firstResult: AppInfo? = null

    fun highlight(app: AppInfo?) {
        firstResult = app
        appsView.searchUiManager.setFocusedResultTitle(app?.title, null, app != null)
    }

    override fun getHighlightedItem(): View? {
        val app = firstResult ?: return null
        val view = appsView.mSearchRecyclerView.findViewHolderForAdapterPosition(0)?.itemView
        // A pending diff may still have the previous query's icon bound at position zero.
        return (view as? BubbleTextView)?.takeIf { it.tag === app && it.isShown }
    }

    override fun launchHighlightedItem(): Boolean = getHighlightedItem()?.performClick() ?: false

    override fun clearHighlightedItem() {
        super.clearHighlightedItem()
        highlight(null)
    }
}
