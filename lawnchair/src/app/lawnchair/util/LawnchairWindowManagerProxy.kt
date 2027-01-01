package app.lawnchair.util

import android.content.Context
import android.content.res.Resources
import android.graphics.Insets
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Display.DEFAULT_DISPLAY
import android.view.DisplayCutout
import android.view.Surface
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.Keep
import androidx.annotation.VisibleForTesting
import com.android.launcher3.Utilities
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.testing.shared.ResourceUtils
import com.android.launcher3.util.RotationUtils.deltaRotation
import com.android.launcher3.util.RotationUtils.rotateRect
import com.android.launcher3.util.WindowBounds
import com.android.launcher3.util.window.CachedDisplayInfo
import com.android.launcher3.util.window.WindowManagerProxy
import javax.inject.Inject
import kotlin.math.max

@Keep
@LauncherAppSingleton
class LawnchairWindowManagerProxy @Inject constructor() : WindowManagerProxy(true) {

    // Pixel 10 has one internal panel. Use Launcher3's current-display bounds cache.
    // A cast target or external monitor must not change the phone grid.
    override fun getRealBounds(displayInfoContext: Context, info: CachedDisplayInfo): WindowBounds {
        val metrics = displayInfoContext.getSystemService(WindowManager::class.java)?.maximumWindowMetrics
            ?: return super.getRealBounds(displayInfoContext, info)
        val insets = Rect()
        normalizeWindowInsets(displayInfoContext, metrics.windowInsets, insets)
        return WindowBounds(metrics.bounds, insets, info.rotation)
    }

    override fun normalizeWindowInsets(context: Context, oldInsets: WindowInsets, outInsets: Rect): WindowInsets {
        val insetsBuilder = WindowInsets.Builder(oldInsets)
        val navInsets = oldInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())

        val systemRes = context.resources
        val config = systemRes.configuration

        val isLargeScreen = config.smallestScreenWidthDp > MIN_TABLET_WIDTH
        val isGesture = isGestureNav(context)
        val isPortrait = config.screenHeightDp > config.screenWidthDp

        // Prefer real insets, even for a transient bar. Look up dimensions only as a fallback.
        val bottomNav = if (isLargeScreen) {
            0
        } else if (navInsets.bottom > 0) {
            navInsets.bottom
        } else if (isPortrait) {
            getDimenByName(systemRes, ResourceUtils.NAVBAR_HEIGHT)
        } else if (isGesture) {
            getDimenByName(systemRes, ResourceUtils.NAVBAR_HEIGHT_LANDSCAPE)
        } else {
            0
        }
        var leftNav = navInsets.left
        var rightNav = navInsets.right
        if (!isLargeScreen && !isGesture && !isPortrait && leftNav == 0 && rightNav == 0) {
            val navBarWidth = getDimenByName(systemRes, ResourceUtils.NAVBAR_LANDSCAPE_LEFT_RIGHT_SIZE)
            when (getRotation(context)) {
                Surface.ROTATION_90 -> rightNav = navBarWidth
                Surface.ROTATION_270 -> leftNav = navBarWidth
            }
        }
        val newNavInsets = Insets.of(leftNav, navInsets.top, rightNav, bottomNav)
        insetsBuilder.setInsets(WindowInsets.Type.navigationBars(), newNavInsets)
        insetsBuilder.setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), newNavInsets)

        val statusBarInsets = oldInsets.getInsets(WindowInsets.Type.statusBars())
        val newStatusBarInsets = Insets.of(
            statusBarInsets.left,
            getStatusBarHeight(context, isPortrait, statusBarInsets.top),
            statusBarInsets.right,
            statusBarInsets.bottom,
        )
        insetsBuilder.setInsets(WindowInsets.Type.statusBars(), newStatusBarInsets)
        insetsBuilder.setInsetsIgnoringVisibility(WindowInsets.Type.statusBars(), newStatusBarInsets)

        if (isGesture) {
            val oldTappableInsets = oldInsets.getInsets(WindowInsets.Type.tappableElement())
            val newTappableInsets = Insets.of(oldTappableInsets.left, oldTappableInsets.top, oldTappableInsets.right, 0)
            insetsBuilder.setInsets(WindowInsets.Type.tappableElement(), newTappableInsets)
        }

        applyDisplayCutoutBottomInsetOverrideOnLargeScreen(
            context,
            isLargeScreen,
            Utilities.dpToPx(
                config.screenWidthDp.toFloat(),
            ),
            oldInsets,
            insetsBuilder,
        )

        val result = insetsBuilder.build()
        val systemWindowInsets = result.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        outInsets.set(systemWindowInsets.left, systemWindowInsets.top, systemWindowInsets.right, systemWindowInsets.bottom)
        return result
    }

    override fun rotateCutout(
        original: DisplayCutout?,
        startWidth: Int,
        startHeight: Int,
        fromRotation: Int,
        toRotation: Int,
    ): DisplayCutout? {
        val safeCutout = getSafeInsets(original)
        rotateRect(safeCutout, deltaRotation(fromRotation, toRotation))

        return DisplayCutout(Insets.of(safeCutout), null, null, null, null)
    }

    override fun applyDisplayCutoutBottomInsetOverrideOnLargeScreen(
        context: Context,
        isLargeScreen: Boolean,
        screenWidthPx: Int,
        windowInsets: WindowInsets,
        insetsBuilder: WindowInsets.Builder,
    ) {
        if (!isLargeScreen) return

        val displayCutout = windowInsets.displayCutout ?: return
        if (!areBottomDisplayCutoutsSmallAndAtCorners(displayCutout.boundingRectBottom, screenWidthPx, context.resources)) return

        val oldDisplayCutoutInset = windowInsets.getInsets(WindowInsets.Type.displayCutout())
        val newDisplayCutoutInset = Insets.of(oldDisplayCutoutInset.left, oldDisplayCutoutInset.top, oldDisplayCutoutInset.right, 0)
        insetsBuilder.setInsetsIgnoringVisibility(WindowInsets.Type.displayCutout(), newDisplayCutoutInset)
    }

    @VisibleForTesting
    fun areBottomDisplayCutoutsSmallAndAtCorners(
        cutoutRectBottom: Rect,
        screenWidthPx: Int,
        resources: Resources,
    ): Boolean {
        if (cutoutRectBottom.isEmpty) return false
        val maxCutoutSizePx = dpToPx(resources, 32)
        return cutoutRectBottom.right <= maxCutoutSizePx || cutoutRectBottom.left >= (screenWidthPx - maxCutoutSizePx)
    }

    override fun getStatusBarHeight(context: Context, isPortrait: Boolean, statusBarInset: Int): Int {
        val systemRes = context.resources
        val statusBarHeight = getDimenByName(systemRes, if (isPortrait) ResourceUtils.STATUS_BAR_HEIGHT_PORTRAIT else ResourceUtils.STATUS_BAR_HEIGHT_LANDSCAPE, ResourceUtils.STATUS_BAR_HEIGHT)
        return max(statusBarInset, statusBarHeight)
    }

    private fun getDimenByName(resources: Resources, vararg dimenNames: String): Int {
        for (name in dimenNames) {
            val resId = resources.getIdentifier(name, "dimen", "android")
            if (resId > 0) return resources.getDimensionPixelSize(resId)
        }
        return 0
    }

    override fun getDisplay(displayInfoContext: Context): Display? {
        return try {
            displayInfoContext.display
        } catch (e: UnsupportedOperationException) {
            displayInfoContext.getSystemService(DisplayManager::class.java)?.getDisplay(
                DEFAULT_DISPLAY,
            )
        }
    }

    override fun getRotation(context: Context): Int {
        val display = context.getSystemService(WindowManager::class.java)?.defaultDisplay
        return display?.rotation ?: Surface.ROTATION_0
    }

    private fun dpToPx(resources: Resources, dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}
