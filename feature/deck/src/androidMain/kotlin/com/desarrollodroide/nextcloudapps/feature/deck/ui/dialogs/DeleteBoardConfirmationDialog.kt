package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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
                text = stringResource(R.string.deck_delete_board_title_case),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                // Deck does not delete it for good: it marks it deleted (`deletedAt`) and the web shows it
                // under "Deleted boards" so it can be undone. Saying "permanently / cannot be undone" would
                // be false.
                text = stringResource(R.string.deck_delete_with_all_its_lists_and_cards_for_a, boardTitle),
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
                    text = stringResource(UiR.string.common_delete),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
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
