package app.lawnchair.qsb

import android.content.Context
import androidx.annotation.ColorInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.theme.color.tokens.ColorTokens
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.ui.util.addIf
import app.lawnchair.ui.util.preview.PreviewLawnchair
import com.android.launcher3.R
import com.android.launcher3.util.Themes

@Immutable
data class QsbStyle(
    val themed: Boolean,
    val backgroundAlpha: Float,
    @param:ColorInt val backgroundColor: Int,
    @param:ColorInt val strokeColor: Int,
    val strokeWidthPx: Float,
    val cornerRadiusPx: Float,
)

@Immutable
data class QsbState(val label: String, val showClear: Boolean)

@Immutable
data class QsbActions(
    val onQsbClick: () -> Unit,
    val onQsbLongClick: (() -> Unit)? = null,
    val onEndIconClick: (() -> Unit)? = null,
)

@Composable
fun rememberAllAppsQsbState(queryEmpty: Boolean): QsbState {
    val label = stringResource(R.string.search_provider_app_search)
    return remember(label, queryEmpty) { QsbState(label, showClear = !queryEmpty) }
}

fun buildQsbStyle(
    context: Context,
    themed: Boolean,
    backgroundAlpha: Int,
    backgroundColor: Int,
    cornerRadius: Float,
    strokeColor: Int?,
    strokeWidth: Float,
): QsbStyle {
    val resources = context.resources
    val height = resources.getDimension(R.dimen.qsb_widget_height)
    val padding = resources.getDimension(R.dimen.qsb_widget_vertical_padding)
    return QsbStyle(
        themed = themed,
        backgroundAlpha = backgroundAlpha / 100f,
        backgroundColor = backgroundColor,
        strokeColor = strokeColor ?: Themes.getColorAccent(context),
        strokeWidthPx = strokeWidth,
        cornerRadiusPx = (height - 2 * padding) / 2 * cornerRadius,
    )
}

fun getHotseatBackgroundColor(context: Context, themed: Boolean, themedBackgroundColor: Int? = null): Int {
    return if (themed) {
        themedBackgroundColor ?: Themes.getColorBackgroundFloating(context)
    } else {
        Themes.getAttrColor(context, R.attr.qsbFillColor)
    }
}

/** Shared local app search surface. The drawer owns text input and query reset. */
@Composable
fun LawnQsbUi(
    state: QsbState,
    style: QsbStyle,
    actions: QsbActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val shape = RoundedCornerShape(with(density) { style.cornerRadiusPx.toDp() })
    val strokeWidth = with(density) { style.strokeWidthPx.toDp() }
    val tint = if (style.themed) {
        Color(ColorTokens.ColorAccent.resolveColor(LocalContext.current))
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconSlot = Modifier
        .requiredWidth(dimensionResource(R.dimen.qsb_icon_width))
        .fillMaxHeight()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = state.label }
            .clip(shape)
            .background(Color(style.backgroundColor).copy(alpha = style.backgroundAlpha), shape)
            .combinedClickable(
                onClick = actions.onQsbClick,
                onLongClick = actions.onQsbLongClick,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    color = MaterialTheme.colorScheme.onSurface,
                    focusRingShape = shape,
                ),
            )
            .addIf(style.strokeWidthPx > 0f) {
                border(strokeWidth, Color(style.strokeColor), shape)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = iconSlot, contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_qsb_search),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        actions.onEndIconClick?.let { clear ->
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(visible = state.showClear, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    modifier = iconSlot
                        .offset(x = (-6).dp)
                        .clip(shape)
                        .clickable(onClick = clear, role = Role.Button),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_remove_no_shadow),
                        contentDescription = stringResource(R.string.search_input_action_clear_results),
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@PreviewLawnchair
@Composable
private fun LawnQsbUiPreview() {
    LawnchairTheme {
        LawnQsbUi(
            state = rememberAllAppsQsbState(queryEmpty = true),
            style = QsbStyle(
                themed = false,
                backgroundAlpha = 1f,
                backgroundColor = MaterialTheme.colorScheme.surfaceVariant.toArgb(),
                strokeColor = MaterialTheme.colorScheme.outline.toArgb(),
                strokeWidthPx = 1f,
                cornerRadiusPx = 100f,
            ),
            actions = QsbActions(onQsbClick = {}),
            modifier = Modifier
                .padding(16.dp)
                .height(52.dp),
        )
    }
}
