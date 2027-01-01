/*
 * Copyright 2026, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.blur

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.view.WindowManager
import androidx.core.content.ContextCompat
import app.lawnchair.LawnchairApp
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.theme.blur.GlassDrawable
import app.lawnchair.theme.blur.HomeBackdrop
import app.lawnchair.util.FileAccessManager
import app.lawnchair.util.FileAccessState
import app.lawnchair.util.PixelScroll

enum class GlassSurface {
    FOLDERS,
    DOCK,
    SEARCH,
    DRAWER,
    POPUPS,
    WIDGETS,

    /** The wallpaper itself on the home screen, blurred behind the whole launcher window. */
    WALLPAPER,
}

/** Resolved glass settings for one surface. A null config means the old blur behaviour applies. */
data class GlassBlurConfig(
    val radiusDp: Int,
    /**
     * Cap on each surface's own background opacity. Glass keeps the surface's default color and
     * opacity, so translucent defaults stay as they are and opaque ones let the blur through.
     */
    val maxOpacity: Float,
)

fun PreferenceManager.isGlassSurfaceEnabled(surface: GlassSurface): Boolean = when (surface) {
    GlassSurface.FOLDERS -> glassSurfaceFolders.get()
    GlassSurface.DOCK -> glassSurfaceDock.get()
    GlassSurface.SEARCH -> glassSurfaceSearch.get()
    GlassSurface.DRAWER -> glassSurfaceDrawer.get()
    GlassSurface.POPUPS -> glassSurfacePopups.get()
    GlassSurface.WIDGETS -> glassSurfaceWidgets.get()
    GlassSurface.WALLPAPER -> glassSurfaceWallpaper.get()
}

/**
 * Whether launcher glass has a way to blur: the window compositor, or the cached wallpaper copy,
 * which needs wallpaper access for a static wallpaper and a Shizuku capture for a live one.
 * Without either, the surfaces keep their normal
 * drawables, so the opacity caps and clear layers that assume a blur behind them don't apply.
 */
fun canBlurLauncherSurfaces(): Boolean = hasCompositorBlur() ||
    if (isLiveWallpaper()) LiveWallpaperCapture.canCapture(LawnchairApp.instance) else hasWallpaperAccess()

/**
 * Whether the wallpaper is live. A live wallpaper animates in its own window and can't be read as
 * an image, so without the compositor only a Shizuku capture can blur it (LiveWallpaperCapture).
 * Cached for a moment: lookups happen while views inflate.
 */
fun isLiveWallpaper(refresh: Boolean = false): Boolean {
    val now = android.os.SystemClock.uptimeMillis()
    if (refresh || now - liveWallpaperCheckedAt > LIVE_WALLPAPER_CACHE_MS) {
        liveWallpaper = try {
            android.app.WallpaperManager.getInstance(LawnchairApp.instance).wallpaperInfo != null
        } catch (t: Throwable) {
            false
        }
        liveWallpaperCheckedAt = now
    }
    return liveWallpaper
}

@Volatile private var liveWallpaper = false

@Volatile private var liveWallpaperCheckedAt = Long.MIN_VALUE / 2
private const val LIVE_WALLPAPER_CACHE_MS = 2_000L

/**
 * Whether the window compositor can blur behind the launcher. Battery saver turns it off only for
 * a while, and the surfaces show their plain tint meanwhile, so it counts as available then.
 */
fun hasCompositorBlur(): Boolean {
    val app = LawnchairApp.instance
    val wm = app.getSystemService(WindowManager::class.java) ?: return false
    return wm.isCrossWindowBlurEnabled || (GlassPowerSave.isOn(app) && HomeBackdrop.deviceHasWindowBlur(app))
}

private fun hasWallpaperAccess(): Boolean = FileAccessManager.getInstance(LawnchairApp.instance)
    .wallpaperAccessState.value == FileAccessState.Full

/**
 * Battery saver state, which turns every glass blur off (the surfaces keep a plain tint). The
 * system compositor follows it on its own; the in-app fallback reads it here. Main thread.
 */
object GlassPowerSave {
    @Volatile
    private var on = false
    private var registered = false

    @JvmStatic
    fun isOn(context: Context): Boolean {
        if (!registered) register(context.applicationContext)
        return on
    }

    private fun register(app: Context) {
        registered = true
        val power = app.getSystemService(PowerManager::class.java) ?: return
        on = power.isPowerSaveMode
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val now = power.isPowerSaveMode
                if (now == on) return
                on = now
                PixelScroll.onPowerSaveChanged(now)
                // Pause capture even if the compositor is already disabled.
                GlassDrawable.invalidateGlassHosts()
                HomeBackdrop.notifyWindowBlurChanged()
            }
        }
        ContextCompat.registerReceiver(
            app,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}

/**
 * Whether glass should use the in-app fallback right now: the compositor can't blur behind the
 * window (unsupported or turned off in developer options), and battery
 * saver is off. With battery saver on, surfaces keep a plain tint instead.
 */
fun useGlassFallback(context: Context): Boolean {
    if (GlassPowerSave.isOn(context)) return false
    val wm = context.getSystemService(WindowManager::class.java)
    return wm?.isCrossWindowBlurEnabled != true
}

/** Non-Compose lookup, for Launcher3 views. */
fun PreferenceManager.glassConfigFor(surface: GlassSurface): GlassBlurConfig? {
    if (!glassBlurEnabled.get() || !isGlassSurfaceEnabled(surface) || !canBlurLauncherSurfaces()) return null
    return GlassBlurConfig(
        radiusDp = glassBlurRadius.get().coerceIn(4, 64),
        maxOpacity = glassMaxOpacity.get().coerceIn(5, 100) / 100f,
    )
}
