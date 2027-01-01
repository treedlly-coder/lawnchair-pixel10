package app.lawnchair.icons.iconpack

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import app.lawnchair.icons.picker.IconEntry
import app.lawnchair.icons.picker.IconType
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.icons.ClockDrawableWrapper
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.SafeCloseable
import javax.inject.Inject

@LauncherAppSingleton
class IconPackProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : SafeCloseable {

    private val iconPacks = mutableMapOf<String, CustomIconPack?>()

    fun getIconPackOrSystem(packageName: String): IconPack? {
        if (packageName.isEmpty()) return SystemIconPack(context, packageName)
        return getIconPack(packageName)
    }

    @Synchronized
    fun getIconPack(packageName: String): CustomIconPack? {
        if (packageName.isEmpty()) {
            return null
        }
        if (iconPacks.containsKey(packageName)) return iconPacks[packageName]
        val pack = try {
            CustomIconPack(context, packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }
        iconPacks[packageName] = pack
        return pack
    }

    /** The install path changes on package updates, even when the preference does not. */
    fun sourceId(packageName: String): String = getIconPack(packageName)?.sourceId.orEmpty()

    @Synchronized
    fun invalidate(packageName: String) {
        iconPacks.remove(packageName)
    }

    fun preferredDrawable(
        component: ComponentName,
        overrideEntry: IconEntry?,
        globalPack: String,
        iconDpi: Int,
        user: UserHandle,
        day: () -> Int,
    ): Drawable? {
        fun resolve(entry: IconEntry) =
            if (entry.type == IconType.Calendar) entry.resolveDynamicCalendar(day()) else entry
        // An override may reference an uninstalled pack or a drawable removed by an update.
        // Keep the saved selection, but continue through the global pack's normal priority.
        if (overrideEntry != null) {
            getDrawable(resolve(overrideEntry), iconDpi, user)?.let { return it }
        }
        val pack = getIconPack(globalPack) ?: return null
        if (!pack.loadBlocking()) return null
        pack.getCalendar(component)?.let { calendar ->
            getDrawable(resolve(calendar), iconDpi, user)?.let { return it }
        }
        val entry = pack.getIcon(component) ?: return null
        return getDrawable(entry, iconDpi, user)
    }

    fun getDrawable(iconEntry: IconEntry, iconDpi: Int, user: UserHandle): Drawable? {
        if (iconEntry.packPackageName.isEmpty()) {
            return SystemIconPack.loadOne(context, iconEntry, iconDpi)
        }
        val iconPack = getIconPack(iconEntry.packPackageName) ?: return null
        if (!iconPack.loadBlocking()) return null
        val drawable = iconPack.getIcon(iconEntry, iconDpi) ?: return null
        val clockMetadata =
            if (user == Process.myUserHandle()) iconPack.getClock(iconEntry) else null
        try {
            if (clockMetadata != null) {
                return ClockDrawableWrapper.forMeta(Build.VERSION.SDK_INT, clockMetadata) {
                    drawable
                } ?: drawable
            }
        } catch (_: RuntimeException) {
            // A broken clock layer should still display the pack's static image.
        }

        return drawable
    }

    @Synchronized
    override fun close() {
        iconPacks.clear()
    }

    companion object {
        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getIconPackProvider)
    }
}
