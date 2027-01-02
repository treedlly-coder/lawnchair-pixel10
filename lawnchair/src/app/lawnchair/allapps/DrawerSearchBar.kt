package app.lawnchair.allapps

import androidx.annotation.ColorInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.theme.color.tokens.ColorTokens
import com.android.launcher3.R

/** Local app filter only. Input, IME and result state belong to [AllAppsSearchInput]. */
@Composable
internal fun DrawerSearchBar(
    @ColorInt backgroundColor: Int,
    backgroundAlpha: Float,
    showClear: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val tint = Color(ColorTokens.ColorAccent.resolveColor(LocalContext.current))
    val label = stringResource(R.string.search_provider_app_search)
    val iconSlot = Modifier.requiredWidth(dimensionResource(R.dimen.qsb_icon_width)).fillMaxHeight()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .clip(CircleShape)
            .background(Color(backgroundColor).copy(alpha = backgroundAlpha))
            .clickable(onClick = onClick),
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
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(visible = showClear, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = iconSlot
                    .offset(x = (-6).dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear, role = Role.Button),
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
