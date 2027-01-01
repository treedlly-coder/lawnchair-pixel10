package app.lawnchair

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.os.UserHandle
import android.util.Log
import app.lawnchair.icons.getCustomAppNameForComponent
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.Flags.useNewIconForArchivedApps
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.icons.BaseIconFactory.IconOptions
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.IconProvider
import com.android.launcher3.icons.cache.BaseIconCache
import com.android.launcher3.icons.cache.CachingLogic
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.SafeCloseable
import javax.inject.Inject

private const val TAG = "LawnchairActivityCachingLogic"

@LauncherAppSingleton
class LawnchairActivityCachingLogic @Inject constructor(
    @ApplicationContext private val context: Context,
) : SafeCloseable,
    CachingLogic<LauncherActivityInfo> {

    private val prefs = PreferenceManager.getInstance(context)

    override fun getLabel(info: LauncherActivityInfo): CharSequence? {
        val key = ComponentKey(info.componentName, info.user)
        val customLabel = prefs.customAppName[key]
        if (!customLabel.isNullOrEmpty()) {
            return customLabel
        }
        return getCustomAppNameForComponent(context, info)
    }

    override fun getComponent(info: LauncherActivityInfo): ComponentName = info.componentName

    override fun getUser(info: LauncherActivityInfo): UserHandle = info.user

    override fun getApplicationInfo(info: LauncherActivityInfo) = info.applicationInfo

    override fun loadIcon(
        context: Context,
        cache: BaseIconCache,
        info: LauncherActivityInfo,
    ): BitmapInfo {
        val activityInfo = info.activityInfo
        cache.iconFactory.use { li ->
            val iconOptions: IconOptions = IconOptions().setUser(info.user)
            iconOptions
                .setIsArchived(useNewIconForArchivedApps() && activityInfo.isArchived)
            val iconDrawable = cache.iconProvider.getIcon(activityInfo, li.fullResIconDpi)
            if (context.packageManager.isDefaultApplicationIcon(iconDrawable)) {
                Log.w(
                    TAG,
                    "loadIcon: Default app icon returned from PackageManager." +
                        " component=${info.componentName}, user=${info.user}",
                    Exception(),
                )
                // Make sure this default icon always matches BaseIconCache#getDefaultIcon
                return cache.getDefaultIcon(info.user)
            }
            return li.createBadgedIconBitmap(iconDrawable, iconOptions)
        }
    }

    override fun getFreshnessIdentifier(
        item: LauncherActivityInfo,
        provider: IconProvider,
    ): String? = provider.getStateForApp(getApplicationInfo(item))

    // The preferences and icon pool are owned by the application component.
    override fun close() = Unit

    companion object {
        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getLawnchairActivityCachingLogic)
    }
}
