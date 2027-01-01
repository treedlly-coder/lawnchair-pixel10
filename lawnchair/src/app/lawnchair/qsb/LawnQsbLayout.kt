package app.lawnchair.qsb

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairLauncher
import app.lawnchair.animateToAllApps
import app.lawnchair.preferences.observeAsState
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.asState
import app.lawnchair.theme.blur.BlurTokens
import app.lawnchair.theme.blur.GlassDrawable
import app.lawnchair.ui.preferences.PreferenceActivity
import app.lawnchair.ui.preferences.navigation.Search
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.util.ProvideLifecycleState
import com.android.launcher3.BaseActivity
import com.android.launcher3.DeviceProfile
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.logging.StatsLogManager
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.OptionsPopupView
import kotlinx.coroutines.launch

class LawnQsbLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

    private val activity: ActivityContext = ActivityContext.lookupContext<BaseActivity>(context)
    private val composeView = ComposeView(context)

    override fun onFinishInflate() {
        super.onFinishInflate()

        composeView.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                LawnchairTheme {
                    ProvideLifecycleState {
                        val context = LocalContext.current

                        val prefs = preferenceManager()
                        val prefs2 = remember(context) { PreferenceManager2.getInstance(context) }

                        val themed by prefs2.themedHotseatQsb.asState()

                        val glassBackground = remember(context) {
                            BlurTokens.SearchBarBackground.resolve(context) as? GlassDrawable
                        }
                        val qsbBackgroundColor = getHotseatBackgroundColor(context, themed)
                        val qsbAlpha = prefs.hotseatQsbAlpha.observeAsState().value
                        val style = buildQsbStyle(
                            context = LocalContext.current,
                            themed = themed,
                            backgroundColor = qsbBackgroundColor,
                            // With glass on, the glass background draws the tinted fill.
                            backgroundAlpha = if (glassBackground != null) 0 else qsbAlpha,
                            cornerRadius = prefs.hotseatQsbCornerRadius.observeAsState().value,
                            // Use light color as strokeColor is a static color that doesn't use darkColor
                            strokeColor = prefs2.strokeColorStyle.asState().value.colorPreferenceEntry.lightColor.invoke(context),
                            strokeWidth = prefs.hotseatQsbStrokeWidth.observeAsState().value,
                        )

                        val actions = QsbActions(
                            onQsbClick = { openAppSearch(context) },
                            onQsbLongClick = ::openOptions,
                        )

                        if (glassBackground != null) {
                            SideEffect {
                                // Glass keeps the search bar's own opacity setting.
                                glassBackground.setColor(ColorUtils.setAlphaComponent(qsbBackgroundColor, qsbAlpha * 255 / 100))
                                glassBackground.cornerRadius = style.cornerRadiusPx
                                composeView.background = glassBackground
                            }
                        }
                        LawnQsbUi(
                            state = rememberAllAppsQsbState(queryEmpty = true),
                            style = style,
                            actions = actions,
                        )
                    }
                }
            }
        }

        // Stop Compose QSB from disappearing
        // https://stackoverflow.com/questions/72781705/jetpack-compose-view-not-drawing-when-coming-back-to-fragment/77496737#77496737
        composeView.addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                requestLayout()
                composeView.disposeComposition()
            }
            override fun onViewDetachedFromWindow(v: View) {
                composeView.disposeComposition()
            }
        })

        addView(
            composeView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    private fun openOptions() {
        val launcher = activity as? LawnchairLauncher ?: return
        val pos = Rect()
        launcher.dragLayer.getDescendantRectRelativeToSelf(composeView, pos)
        OptionsPopupView.show<LawnchairLauncher>(launcher, RectF(pos), listOf(getCustomizeOption()), true)
    }

    private fun getCustomizeOption() = OptionsPopupView.OptionItem(
        context,
        R.string.action_customize,
        R.drawable.ic_setting,
        StatsLogManager.LauncherEvent.IGNORE,
    ) {
        context.startActivity(PreferenceActivity.createIntent(context, Search()))
        true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val dp = activity.deviceProfile
        // Unlike Phone, for Foldable/Tablet we let the original onMeasure do that instead since it
        // matched what we need. It perfectly fit the QSB with the grid.
        if (!dp.deviceProperties.isPhone) {
            if (!composeView.isAttachedToWindow) {
                setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
                return
            }

            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }

        val requestedWidth = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val cellWidth = DeviceProfile.calculateCellWidth(
            requestedWidth,
            dp.cellLayoutBorderSpacePx.x,
            dp.numShownHotseatIcons,
        )
        val iconSize = (dp.iconSizePx * 0.92f).toInt()
        val widthReduction = cellWidth - iconSize
        val width = requestedWidth - widthReduction
        setMeasuredDimension(width, height)

        if (!composeView.isAttachedToWindow) {
            // Ignore to prevent crash on preview contexts
            return
        }

        children.forEach { child ->
            measureChildWithMargins(child, widthMeasureSpec, widthReduction, heightMeasureSpec, 0)
        }
    }

    companion object {
        @JvmStatic
        fun openAppSearch(context: Context) {
            val host: Context? = ActivityContext.lookupContextNoThrow<BaseActivity>(context)
            val launcher = host as? LawnchairLauncher ?: return
            launcher.lifecycleScope.launch { launcher.openLocalAppSearch() }
        }
    }
}

/** The dock and search gestures share a single entry point, including when the drawer bar is hidden. */
internal suspend fun LawnchairLauncher.openLocalAppSearch() {
    if (!isInState(LauncherState.ALL_APPS)) animateToAllApps()
    if (!isInState(LauncherState.ALL_APPS)) return

    val search = appsView.searchUiManager
    search.setDirectFocus(true)
    search.editText?.showKeyboard()
}
