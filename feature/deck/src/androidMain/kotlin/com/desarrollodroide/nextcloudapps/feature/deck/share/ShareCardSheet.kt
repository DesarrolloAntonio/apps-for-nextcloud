package com.desarrollodroide.nextcloudapps.feature.deck.share

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareActions
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareLoading
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareMessage
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareModeSwitch
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharePickerRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSheet

/**
 * "Add to Deck": editable title and description, board and list. Saving closes the sheet; it does
 * not open the app.
 *
 * With "Add to card" the title goes away and a third list appears, the one of cards: the shared
 * content is appended to the description of the chosen one.
 */
@Composable
fun ShareCardSheet(
    state: ShareCardState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onBoardSelected: (Int) -> Unit,
    onStackSelected: (Int) -> Unit,
    onAppendingChange: (Boolean) -> Unit,
    onCardSelected: (Int) -> Unit,
    onSave: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    ShareSheet(title = "Add to Deck", icon = Icons.Default.ViewKanban, onDismiss = onDismiss) {
        when (state) {
            ShareCardState.Loading, is ShareCardState.Saved -> ShareLoading()
            ShareCardState.NotSignedIn -> ShareMessage(
                text = "Sign in to Apps for Nextcloud first to add cards.",
                action = "Open app",
                onAction = onOpenApp,
                onDismiss = onDismiss
            )
            ShareCardState.NothingToSave -> ShareMessage(text = "There's nothing to add.", onDismiss = onDismiss)
            is ShareCardState.Ready -> {
                ShareModeSwitch(
                    newLabel = "New card",
                    appendLabel = "Add to card",
                    appending = state.appending,
                    onAppendingChange = onAppendingChange
                )
                if (!state.appending) {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = onTitleChange,
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.size(12.dp))
                }
                OutlinedTextField(
                    value = state.description,
                    onValueChange = onDescriptionChange,
                    label = { Text(if (state.appending) "Text to add" else "Description") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (state.boards.isEmpty()) {
                    ShareSectionLabel("Board")
                    Text(
                        "No boards you can add cards to. Open Deck in the app once to load them.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ShareSectionLabel("Board")
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                        items(state.boards, key = { it.id }) { board ->
                            SharePickerRow(
                                title = board.title,
                                icon = Icons.Default.Dashboard,
                                iconTint = board.color?.let(::parseHexColor),
                                selected = state.selectedBoardId == board.id,
                                onClick = { onBoardSelected(board.id) }
                            )
                        }
                    }

                    ShareSectionLabel("List")
                    if (state.stacks.isEmpty()) {
                        Text(
                            "This board has no lists yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
                            items(state.stacks, key = { it.id }) { stack ->
                                SharePickerRow(
                                    title = stack.title,
                                    icon = Icons.AutoMirrored.Filled.ViewList,
                                    selected = state.selectedStackId == stack.id,
                                    onClick = { onStackSelected(stack.id) }
                                )
                            }
                        }
                    }
                }

                if (state.appending && state.stacks.isNotEmpty()) {
                    ShareSectionLabel("Card")
                    if (state.cards.isEmpty()) {
                        Text(
                            "This list has no cards yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                            items(state.cards, key = { it.id }) { card ->
                                SharePickerRow(
                                    title = card.title,
                                    icon = Icons.Default.CreditCard,
                                    selected = state.selectedCardId == card.id,
                                    onClick = { onCardSelected(card.id) }
                                )
                            }
                        }
                    }
                }

                ShareActions(
                    error = state.error,
                    isSaving = state.isSaving,
                    saveEnabled = if (state.appending) {
                        state.description.isNotBlank() && state.selectedCardId != null
                    } else {
                        state.title.isNotBlank() && state.selectedStackId != null
                    },
                    onSave = onSave,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

/** The board color comes as hex without `#` ("0082c9"). */
private fun parseHexColor(hex: String): Color? =
    hex.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
