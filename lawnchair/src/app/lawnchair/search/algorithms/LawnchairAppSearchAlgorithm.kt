package app.lawnchair.search.algorithms

import android.content.Context
import com.android.launcher3.LauncherAppState
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.search.SearchAlgorithm
import com.android.launcher3.search.SearchCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Local application search shared by the drawer and the taskbar. */
class LawnchairAppSearchAlgorithm(
    private val context: Context,
    private val isCurrentQuery: (String) -> Boolean,
) : SearchAlgorithm<AdapterItem> {
    private val appState = LauncherAppState.getInstance(context)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var modelJob: Job? = null
    private var generation = 0L

    override fun doSearch(query: String, callback: SearchCallback<AdapterItem>) {
        modelJob?.cancel()
        val request = ++generation
        modelJob = appState.model.runWhenModelLoaded(scope) { apps ->
            // AllAppsList is owned by the model executor. Do not iterate it on the UI thread.
            val results = SearchUtils.match(context, apps.data, query)
            val items = results.mapTo(ArrayList(results.size)) { AdapterItem.asApp(it) }
            if (items.isEmpty()) {
                // An empty list would restore the unfiltered drawer instead of the empty state.
                items.add(
                    AdapterItem(BaseAllAppsAdapter.VIEW_TYPE_EMPTY_SEARCH).apply {
                        itemInfo = AppInfo().apply { title = query }
                    },
                )
            }
            scope.launch {
                // A model task can already be running when the query is changed or cleared.
                if (request == generation && isCurrentQuery(query)) {
                    callback.onSearchResult(query, items)
                }
            }
        }
    }

    override fun cancel(interruptActiveRequests: Boolean) {
        if (interruptActiveRequests) {
            generation++
            modelJob?.cancel()
            modelJob = null
        }
    }
}
