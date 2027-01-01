package app.lawnchair.icons

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.Intent.ACTION_DATE_CHANGED
import android.content.Intent.ACTION_TIMEZONE_CHANGED
import android.content.Intent.ACTION_TIME_CHANGED
import android.content.Intent.ACTION_TIME_TICK
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ComponentInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageItemInfo
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import androidx.core.content.getSystemService
import app.lawnchair.data.iconoverride.IconOverrideRepository
import app.lawnchair.icons.iconpack.IconPack
import app.lawnchair.icons.iconpack.IconPackProvider
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.util.MultiSafeCloseable
import app.lawnchair.util.requireSystemService
import com.android.launcher3.LauncherAppState
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.icons.ClockDrawableWrapper
import com.android.launcher3.icons.LauncherIconProvider
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.SafeCloseable
import javax.inject.Inject

@LauncherAppSingleton
class LawnchairIconProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    themeManager: ThemeManager,
) : LauncherIconProvider(
    context,
    themeManager,
) {
    private val iconPackPref = PreferenceManager.getInstance(context).iconPackPackage

    private val iconPackProvider = IconPackProvider.INSTANCE.get(context)
    private val overrideRepo = IconOverrideRepository.INSTANCE.get(context)

    private val artwork = PixelArtworkCache(context.resources)

    /**
     * Resolves launch component and icon entry.
     * This function tries to resolve the real component so that it works for non-default
     * users (like work / private profiles)
     */
    private fun resolveComponentName(
        info: PackageItemInfo,
        appInfo: ApplicationInfo,
        user: UserHandle,
    ): ComponentName? {
        if (info is ComponentInfo && !info.name.isNullOrEmpty()) {
            return ComponentName(info.packageName ?: appInfo.packageName, info.name)
        }
        return resolveLaunchComponent(appInfo.packageName, user)
    }

    private fun resolveLaunchComponent(packageName: String, user: UserHandle): ComponentName? {
        return try {
            val launcherApps: LauncherApps = context.requireSystemService()
            launcherApps.getActivityList(packageName, user).firstOrNull()?.componentName
        } catch (t: RuntimeException) {
            Log.w(TAG, "Failed to resolve launch component for $packageName user=$user", t)
            null
        }
    }

    override fun getIcon(
        info: PackageItemInfo,
        appInfo: ApplicationInfo,
        iconDpi: Int,
    ): Drawable {
        val user = UserHandle.getUserHandleForUid(appInfo.uid)
        val pack = iconPackPref.get()
        // No LauncherApps binder lookup or ComponentKey allocation on the default path.
        if (pack.isNotEmpty() || overrideRepo.hasOverride(appInfo.packageName, user)) {
            resolveComponentName(info, appInfo, user)?.let { component ->
                val key = ComponentKey(component, user)
                val manual = overrideRepo.overridesMap[key]?.toIconEntry()
                iconPackProvider.preferredDrawable(component, manual, pack, iconDpi, user) { getDay() }
                    ?.let { return it }
            }
        }
        return applyBundledIcon(info, appInfo, super.getIcon(info, appInfo, iconDpi))
    }

    private fun applyBundledIcon(
        info: PackageItemInfo,
        appInfo: ApplicationInfo,
        icon: Drawable,
    ): Drawable {
        val pkg = appInfo.packageName
        val rule = pixelIconRules[pkg] ?: return icon
        if (
            (info !is ActivityInfo && info !is ApplicationInfo) ||
            info.packageName != pkg || info.isArchived || appInfo.isArchived ||
            pkg == mClock?.packageName || pkg == mCalendar?.packageName ||
            icon is ClockDrawableWrapper || context.packageManager.isDefaultApplicationIcon(icon)
        ) return icon
        return rule.render(context.resources, icon, artwork::load)
    }

    override fun getStateForApp(info: ApplicationInfo?): String {
        val base = super.getStateForApp(info)
        val overrideState = if (info != null) {
            val user = UserHandle.getUserHandleForUid(info.uid)
            overrideRepo.getPackageOverrideState(info.packageName, user, iconPackProvider::sourceId)
        } else {
            ""
        }
        val pack = iconPackPref.get()
        val packId = if (pack.isEmpty()) "" else "$pack@${iconPackProvider.sourceId(pack)}"
        return "$base|lc:" +
            "ip=$packId," +
            "ov=$overrideState" + pixelIconCacheSuffix(info?.packageName)
    }

    override fun registerIconChangeListener(
        callback: IconChangeListener,
        handler: Handler,
    ): SafeCloseable {
        return MultiSafeCloseable().apply {
            add(super.registerIconChangeListener(callback, handler))
            add(IconPackChangeReceiver(context, handler, callback))
        }
    }

    private inner class IconPackChangeReceiver(
        private val context: Context,
        private val handler: Handler,
        private val callback: IconChangeListener,
    ) : BroadcastReceiver(), SafeCloseable {

        @Volatile private var closed = false
        private var calendarAndClockChangeReceiver: CalendarAndClockChangeReceiver? = null
            set(value) {
                field?.close()
                field = value
            }
        private val subscription = iconPackPref.subscribeChanges {
            recreateCalendarAndClockChangeReceiver()
        }

        init {
            val packages = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            }
            context.registerReceiver(this, packages, null, handler)
            recreateCalendarAndClockChangeReceiver()
        }

        // Runs on the model handler. Drop resources when a previously loaded pack is
        // updated or removed, then reload just its users unless it was the global pack.
        override fun onReceive(context: Context, intent: Intent) {
            if (closed) return
            val pkg = intent.data?.schemeSpecificPart ?: return
            iconPackProvider.invalidate(pkg)
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) return
            if (pkg == iconPackPref.get()) {
                recreateCalendarAndClockChangeReceiver()
                val state = LauncherAppState.getInstance(context)
                val idp = state.invariantDeviceProfile
                state.iconCache.updateIconParams(idp.fillResIconDpi, idp.iconBitmapSize)
                state.model.forceReload()
            } else {
                overrideRepo.overridesMap.entries.asSequence()
                    .filter { it.value.packPackageName == pkg }
                    .map { it.key.componentName.packageName to it.key.user }
                    .distinct()
                    .forEach { (target, user) ->
                        try {
                            callback.onAppIconChanged(target, user)
                        } catch (_: SecurityException) {
                            // Locked profiles revalidate the install path on unlock.
                        }
                    }
            }
        }

        @Synchronized
        private fun recreateCalendarAndClockChangeReceiver() {
            if (closed) return
            val iconPack = iconPackProvider.getIconPack(iconPackPref.get())
            calendarAndClockChangeReceiver = if (iconPack != null) {
                CalendarAndClockChangeReceiver(context, handler, iconPack, callback)
            } else {
                null
            }
        }

        @Synchronized
        override fun close() {
            if (closed) return
            closed = true
            calendarAndClockChangeReceiver = null
            subscription.close()
            context.unregisterReceiver(this)
            artwork.clear()
        }
    }

    private class CalendarAndClockChangeReceiver(
        private val context: Context,
        handler: Handler,
        private val iconPack: IconPack,
        private val callback: IconChangeListener,
    ) : BroadcastReceiver(),
        SafeCloseable {

        init {
            val filter = IntentFilter(ACTION_TIMEZONE_CHANGED)
            filter.addAction(ACTION_TIME_TICK)
            filter.addAction(ACTION_TIME_CHANGED)
            filter.addAction(ACTION_DATE_CHANGED)
            context.registerReceiver(this, filter, null, handler)
        }

        override fun onReceive(context: Context, intent: Intent) {
            // Never iterate maps while a pack is still being parsed. A static
            // pack need not query user profiles on every minute tick.
            if (!iconPack.isLoaded) return
            val components = when (intent.action) {
                ACTION_TIMEZONE_CHANGED, ACTION_TIME_CHANGED, ACTION_TIME_TICK -> iconPack.getClocks()
                ACTION_DATE_CHANGED -> iconPack.getCalendars()
                else -> return
            }
            if (components.isEmpty()) return
            context.getSystemService<UserManager>()?.userProfiles?.forEach { user ->
                try {
                    components.forEach { callback.onAppIconChanged(it.packageName, user) }
                } catch (_: SecurityException) {
                    // A locked profile may become unavailable during dispatch.
                }
            }
        }

        override fun close() {
            context.unregisterReceiver(this)
        }
    }

    companion object {
        const val TAG = "LawnchairIconProvider"
    }
}
