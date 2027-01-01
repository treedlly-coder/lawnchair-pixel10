package app.lawnchair.data.iconoverride

import android.content.Context
import android.os.UserHandle
import app.lawnchair.data.AppDatabase
import app.lawnchair.icons.picker.IconPickerItem
import com.android.launcher3.LauncherAppState
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.SafeCloseable
import javax.inject.Inject
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@LauncherAppSingleton
class IconOverrideRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : SafeCloseable {

    private val scope = MainScope() + CoroutineName("IconOverrideRepository")
    private val db = AppDatabase.INSTANCE.get(context)
    private val dao = db.iconOverrideDao()
    private val writers = Mutex()
    private val readers = Mutex()

    // Package freshness is queried for every app during a model load. Index the small
    // override set only when it changes, and publish both indexes together.
    private class Snapshot(val items: Map<ComponentKey, IconPickerItem>) {
        val packages = items.entries.groupBy { it.key.user }.mapValues { (_, entries) ->
            entries.groupBy { it.key.componentName.packageName }.mapValues { (_, targets) ->
                val fingerprint = targets.sortedBy { it.key.componentName.className }
                    .joinToString(";") { (key, item) ->
                        "${key.componentName.className}:${item.packPackageName}/${item.drawableName}/${item.type}"
                    }
                val packs = targets.map { it.value.packPackageName }.filter { it.isNotEmpty() }.distinct().sorted()
                PackageState(fingerprint, packs)
            }
        }
    }

    private class PackageState(val fingerprint: String, val packs: List<String>)

    @Volatile
    private var snapshot = Snapshot(emptyMap())
    val overridesMap get() = snapshot.items

    init {
        scope.launch {
            // Invalidation signals never carry a stale list. Fetch after taking the reader
            // lock, including the initial event for a cold start or a restored database.
            db.invalidationTracker.createFlow("IconOverride").collect { refresh() }
        }
    }

    private suspend fun refresh() = readers.withLock {
        if (!scope.isActive) return@withLock
        val items = dao.readAll().associate { it.target to it.iconPickerItem }
        publish(items)
    }

    @Synchronized
    private fun publish(items: Map<ComponentKey, IconPickerItem>) {
        val previous = snapshot.items
        if (!scope.isActive || previous == items) return
        snapshot = Snapshot(items)
        val changed = (previous.keys + items.keys).filter { previous[it] != items[it] }
        changed.groupBy { it.user }.forEach { (user, keys) ->
            val packages = keys.mapTo(hashSetOf<String?>()) { it.componentName.packageName }
            LauncherAppState.INSTANCE.get(context).model.onPackageIconsUpdated(packages, user)
        }
    }

    // Serialize picker writes through commit and refresh. The independent reader lock
    // lets Room refresh early when a commit succeeds before its writer resumes.
    suspend fun setOverride(target: ComponentKey, item: IconPickerItem) = writers.withLock {
        if (!scope.isActive) return@withLock
        dao.insert(IconOverride(target, item))
        refresh()
    }

    suspend fun deleteOverride(target: ComponentKey) = writers.withLock {
        if (!scope.isActive) return@withLock
        dao.delete(target)
        refresh()
    }

    fun observeTarget(target: ComponentKey) = dao.observeTarget(target)

    fun observeCount() = dao.observeCount()

    fun hasOverride(packageName: String, user: UserHandle) =
        snapshot.packages[user]?.containsKey(packageName) == true

    fun getPackageOverrideState(
        packageName: String,
        user: UserHandle,
        packState: ((String) -> String)? = null,
    ): String {
        val entry = snapshot.packages[user]?.get(packageName) ?: return ""
        if (packState == null || entry.packs.isEmpty()) return entry.fingerprint
        return entry.fingerprint + entry.packs.joinToString(prefix = "@", transform = packState)
    }

    suspend fun deleteAll() = writers.withLock {
        if (!scope.isActive) return@withLock
        dao.deleteAll()
        refresh()
        if (scope.isActive) LauncherAppState.getInstance(context).model.reloadIfActive()
    }

    @Synchronized
    override fun close() {
        scope.cancel()
        snapshot = Snapshot(emptyMap())
    }

    companion object {
        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getIconOverrideRepository)
    }
}
