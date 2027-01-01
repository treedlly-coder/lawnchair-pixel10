package app.lawnchair.allapps

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.lawnchair.data.folder.FolderEntry
import app.lawnchair.data.folder.model.FolderViewModel
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.util.observeOnce
import com.android.launcher3.InvariantDeviceProfile.OnIDPChangeListener
import com.android.launcher3.allapps.AllAppsStore
import com.android.launcher3.allapps.AlphabeticalAppsList
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.PrivateProfileManager
import com.android.launcher3.allapps.WorkProfileManager
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.views.ActivityContext
import com.patrykmichalik.opto.core.onEach

@Suppress("SYNTHETIC_PROPERTY_WITHOUT_JAVA_ORIGIN")
class LawnchairAlphabeticalAppsList<T>(
    private val context: T,
    private val appsStore: AllAppsStore<T>,
    workProfileManager: WorkProfileManager?,
    privateProfileManager: PrivateProfileManager?,
) : AlphabeticalAppsList<T>(context, appsStore, workProfileManager, privateProfileManager),
    OnIDPChangeListener,
    DefaultLifecycleObserver
    where T : Context, T : ActivityContext {

    private val prefs2 = PreferenceManager2.getInstance(context)
    private var hiddenApps = prefs2.hiddenApps.firstCached(prefs2)
    private val prefs = PreferenceManager.getInstance(context)

    private val viewModel = FolderViewModel(context.applicationContext as Application)
    private val folderList = mutableListOf<FolderEntry>()
    private val pendingKeyUpdates = mutableSetOf<String>()

    init {
        context.deviceProfile.inv.addOnChangeListener(this)
        context.lifecycle.addObserver(this)
        try {
            prefs2.hiddenApps.onEach(launchIn = context.lifecycleScope) {
                hiddenApps = it
                onAppsUpdated()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to initialize hidden apps", t)
        }
        observeFolders()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        context.deviceProfile.inv.removeOnChangeListener(this)
    }

    private fun observeFolders() {
        viewModel.folders.observeOnce(context) { folders ->
            if (folders != null) {
                folderList.clear()
                folderList.addAll(folders)
                pendingKeyUpdates.clear()
                updateAdapterItems()
            }
        }
    }

    override fun isAppVisible(app: AppInfo): Boolean =
        hiddenApps.isEmpty() || app.toComponentKey().toString() !in hiddenApps

    override fun addAppsWithSections(appList: List<AppInfo?>?, startPosition: Int): Int {
        if (appList.isNullOrEmpty()) return startPosition
        if (folderList.isEmpty() || isWorkOrPrivateSpace(appList)) {
            return super.addAppsWithSections(appList, startPosition)
        }

        // The store spans all profiles. Stale folder keys must not bypass the drawer's
        // hidden-app and profile filters when restoring a previous manual layout.
        val visibleApps = appList.toHashSet()
        val folderApps = hashSetOf<AppInfo>()
        val hideGrouped = prefs.folderApps.get()
        val minFolderSize = if (prefs.hideSingleAppFolders.get()) 2 else 1
        var position = startPosition
        folderList.forEach { folderEntry ->
            val resolvedApps = folderEntry.itemComponentKeys.mapNotNull { keyString ->
                val componentKey = ComponentKey.fromString(keyString) ?: return@mapNotNull null
                val resolved = appsStore.getApp(componentKey) ?: findReplacement(componentKey)?.also { app ->
                    if (pendingKeyUpdates.add("${folderEntry.id}/$keyString")) {
                        viewModel.replaceStaleKey(folderEntry.id, keyString, app.toComponentKey().toString())
                    }
                }
                resolved?.takeIf { it in visibleApps }
            }.distinct()

            if (resolvedApps.size >= minFolderSize) {
                val folderInfo = FolderInfo().apply {
                    id = folderEntry.id
                    title = folderEntry.title
                    resolvedApps.forEach { add(it) }
                }
                mAdapterItems.add(AdapterItem.asFolder(folderInfo))
                position++

                if (hideGrouped) folderApps.addAll(resolvedApps)
            }
        }
        val remainingApps = if (folderApps.isEmpty()) appList else appList.filterNot { it != null && it in folderApps }
        return super.addAppsWithSections(remainingApps, position)
    }

    private fun findReplacement(key: ComponentKey): AppInfo? = appsStore.apps.singleOrNull {
        it.user == key.user && it.componentName?.packageName == key.componentName.packageName
    }

    override fun onIdpChanged(modelPropertiesChanged: Boolean) {
        onAppsUpdated()
    }
}
