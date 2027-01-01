package app.lawnchair.search.algorithms

import android.content.Context
import com.android.launcher3.LauncherAppState
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.search.SearchCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** Deliver model and UI callbacks in a controlled order, including after cancellation. */
@OptIn(ExperimentalCoroutinesApi::class)
fun main() {
    val main = StandardTestDispatcher()
    Dispatchers.setMain(main)
    try {
        val model = LauncherAppState.model
        var query = "微"
        val algorithm = LawnchairAppSearchAlgorithm(Context("self")) { query == it }
        val observed = mutableListOf<String>()
        val callback = object : SearchCallback<AdapterItem> {
            override fun onSearchResult(query: String, items: ArrayList<AdapterItem>) {
                val item = items.single()
                observed += "$query-${item.viewType}-${item.itemInfo!!.title}"
            }

            override fun clearSearchResult() = Unit
        }
        val scheduler = main.scheduler
        fun start(value: String) {
            query = value
            algorithm.doSearch(query, callback)
            scheduler.runCurrent()
        }
        fun verify(vararg expected: String) {
            scheduler.runCurrent()
            check(observed == expected.toList()) { observed }
            observed.clear()
        }
        start("微")
        model.flush()
        verify("微-1-微信")

        start("微")
        model.flush()
        algorithm.cancel(true)
        verify()

        start("微")
        start("网")
        model.flush()
        verify("网-1-网易")

        start("不存在")
        scheduler.advanceTimeBy(222)
        check(model.pending.size == 3)
        model.flush()
        verify("不存在-4-不存在")

        start("微")
        query = ""
        model.flush()
        verify()
        println("PASS 5 search delivery checks (simulated model and dispatcher)")
    } finally {
        Dispatchers.resetMain()
    }
}
