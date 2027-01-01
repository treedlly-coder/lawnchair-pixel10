package app.lawnchair.ui.preferences.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.android.launcher3.R

/**
 * A dialog that requests a permission.
 *
 * @param title The title of the dialog.
 * @param text The text of the dialog.
 * @param isPermanentlyDenied Whether the permission is permanently denied.
 * @param onConfirm Called when the user confirms the dialog.
 * @param onDismiss Called when the dialog is dismissed.
 * @param onGoToSettings Called when the user clicks the "Go to settings" button.
 * @param modifier The modifier to be applied to the dialog.
 */
@Composable
fun PermissionDialog(
    title: String,
    text: String,
    isPermanentlyDenied: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = {
                    if (isPermanentlyDenied) onGoToSettings() else onConfirm()
                    onDismiss()
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(
                    stringResource(
                        if (isPermanentlyDenied) R.string.open_permission_settings else R.string.grant_requested_permissions,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.pixelchair_cancel)) }
        },
    )
}
