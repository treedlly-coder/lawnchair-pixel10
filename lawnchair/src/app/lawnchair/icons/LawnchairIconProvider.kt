package app.lawnchair.icons

import android.content.ComponentName
import android.content.Context
import android.content.Intent.ACTION_DATE_CHANGED
import android.content.Intent.ACTION_TIMEZONE_CHANGED
import android.content.Intent.ACTION_TIME_CHANGED
import android.content.Intent.ACTION_TIME_TICK
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ComponentInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageItemInfo
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.UserHandle
import android.util.Log
import app.lawnchair.LawnchairActivityCachingLogic
import app.lawnchair.data.iconoverride.IconOverrideRepository
import app.lawnchair.icons.iconpack.IconPack
import app.lawnchair.icons.iconpack.IconPackProvider
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.util.requireSystemService
import com.android.launcher3.icons.IconRelief
import com.android.launcher3.LauncherAppState
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.icons.ClockDrawableWrapper
import com.android.launcher3.icons.LauncherIconProvider
import com.android.launcher3.icons.cache.AppInfoCachingLogic
import com.android.launcher3.icons.cache.CachingLogic
import com.android.launcher3.icons.cache.LauncherActivityCachingLogic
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
        // An explicit per-component choice still wins. The curated replacements
        // must also take effect when an installed global icon pack covers the same app.
        val pack = if (pixelIconRules[appInfo.packageName]?.preferBundled == true) "" else iconPackPref.get()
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

    // Shortcut and widget cache keys have their own format, independent of the launch icon.
    private fun cacheRule(packageName: String, logic: CachingLogic<*>) = when (logic) {
        is AppInfoCachingLogic, is LawnchairActivityCachingLogic, LauncherActivityCachingLogic ->
            pixelIconRules[packageName]
        else -> null
    }

    private fun styleSuffix() = IconRelief.suffix(context.iconRelief())

    override fun getRequiredIconSuffix(packageName: String, logic: CachingLogic<*>): String? =
        when (logic) {
            is AppInfoCachingLogic, is LawnchairActivityCachingLogic, LauncherActivityCachingLogic ->
                pixelIconCacheSuffix(packageName) + styleSuffix()
            else -> null
        }

    override fun getIconLoadFailures(packageName: String, logic: CachingLogic<*>): Long =
        cacheRule(packageName, logic)?.loadFailures?.get() ?: 0L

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
            "ov=$overrideState" + pixelIconCacheSuffix(info?.packageName) + styleSuffix()
    }

    override fun registerIconChangeListener(
        callback: IconChangeListener,
        handler: Handler,
    ): SafeCloseable = IconBroadcasts(
        context = context,
        handler = handler,
        platform = { super.registerIconChangeListener(callback, handler) },
        subscribe = { iconPackPref.subscribeChanges(it) },
        packageChanged = ::onIconPackChanged,
        clockListener = {
            iconPackProvider.getIconPack(iconPackPref.get())?.let { pack ->
                { action: String -> updateDynamicIcons(pack, action) }
            }
        },
        clearArtwork = artwork::clear,
    )

    // A global pack change also replaces the clock subscription. Other packs affect
    // only the apps with a matching user-selected override.
    private fun onIconPackChanged(pkg: String): Boolean {
        iconPackProvider.invalidate(pkg)
        if (pkg == iconPackPref.get()) {
            val state = LauncherAppState.getInstance(context)
            val idp = state.invariantDeviceProfile
            state.iconCache.updateIconParams(idp.fillResIconDpi, idp.iconBitmapSize)
            state.model.forceReload()
            return true
        }
        val targets = overrideRepo.overridesMap.filterValues { it.packPackageName == pkg }.keys
        refreshCustomIcons(context, targets)
        return false
    }

    private fun updateDynamicIcons(iconPack: IconPack, action: String) {
        // Never iterate maps while a pack is still being parsed. A static
        // pack need not query user profiles on every minute tick.
        if (!iconPack.isLoaded) return
        val components = when (action) {
            ACTION_TIMEZONE_CHANGED, ACTION_TIME_CHANGED, ACTION_TIME_TICK -> iconPack.getClocks()
            ACTION_DATE_CHANGED -> iconPack.getCalendars()
            else -> return
        }
        if (components.isEmpty()) return
        val packages = components.mapTo(hashSetOf()) { it.packageName }
        refreshCustomIcons(context) { packages }
    }

    companion object {
        const val TAG = "LawnchairIconProvider"
    }
}
