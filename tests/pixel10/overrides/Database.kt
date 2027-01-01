package app.lawnchair.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteQuery
import app.lawnchair.data.iconoverride.IconOverride
import app.lawnchair.data.iconoverride.IconOverrideDao
import com.android.launcher3.util.ComponentKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map

/** Control the commit, the Room invalidation and the writer's return independently. */
class AppDatabase : IconOverrideDao {
    companion object {
        val INSTANCE = AppDatabase()
    }

    fun get(context: Context) = this
    fun iconOverrideDao(): IconOverrideDao = this

    private val rows = linkedMapOf<ComponentKey, IconOverride>()
    private val snapshots = MutableSharedFlow<List<IconOverride>>(replay = 1)
    val subscribers get() = snapshots.subscriptionCount.value
    var writerGate: CompletableDeferred<Unit>? = null

    suspend fun publish() = snapshots.emit(rows.values.toList())

    override suspend fun insert(item: IconOverride) {
        rows[item.target] = item
        writerGate?.await()
    }

    override suspend fun delete(target: ComponentKey) {
        rows.remove(target)
        writerGate?.await()
    }

    override suspend fun deleteAll() {
        rows.clear()
        writerGate?.await()
    }

    val invalidationTracker get() = this
    fun createFlow(table: String) = snapshots.also { check(table == "IconOverride") }

    var readerGate: CompletableDeferred<Unit>? = null

    override suspend fun readAll(): List<IconOverride> {
        val captured = rows.values.toList()
        readerGate?.await()
        return captured
    }
    override fun observeCount() = snapshots.map { it.size }
    override fun observeTarget(target: ComponentKey) = snapshots.map { rows -> rows.find { it.target == target } }
    override suspend fun checkpoint(supportSQLiteQuery: SupportSQLiteQuery): Int = error("Unexpected checkpoint")
}
