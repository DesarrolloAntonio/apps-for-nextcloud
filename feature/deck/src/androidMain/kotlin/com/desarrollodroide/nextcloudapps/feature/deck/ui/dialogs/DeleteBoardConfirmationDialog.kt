package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview

@Composable
fun DeleteBoardConfirmationDialog(
    boardTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "Delete Board",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                // Deck does not delete it for good: it marks it deleted (`deletedAt`) and the web shows it
                // under "Deleted boards" so it can be undone. Saying "permanently / cannot be undone" would
                // be false.
                text = "Delete \"$boardTitle\" with all its lists and cards? For a while you can still restore it from Deck in the browser (Deleted boards).",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(
                    text = "Delete",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Preview
@Composable
fun DeleteBoardConfirmationDialogPreview() {
    MaterialTheme {
        DeleteBoardConfirmationDialog(
            boardTitle = "My Project Board",
            onDismiss = {},
            onConfirm = {}
        )
    }
}
