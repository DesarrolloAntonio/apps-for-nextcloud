package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Resolution tray for deferred 412s (offline-first).
 *
 * It is the **only screen in the app that can destroy the user's text**: two of the three options throw a version
 * away. That is why it:
 *
 * - **Shows both versions**, so that nobody has to choose blind.
 * - **Scrolls** (`LazyColumn`): with three or four conflicts the last rows do not fit on the screen.
 * - **Says it is working.** Resolving is a network call that can take many seconds, and without a sign of it the
 *   button gets pressed again.
 * - **Wraps the buttons** (`FlowRow`): on a phone the three do not fit in a row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteConflictSheet(
    conflicts: List<NoteConflict>,
    onResolve: (noteId: Int, resolution: NoteConflictResolution) -> Unit,
    /**
     * Which note is being resolved, according to the ViewModel.
     *
     * The sheet cannot know it: if the resolution fails (a note you do not have permission to write, for example),
     * the row stays in `conflicts` and "Resolving…" would keep spinning forever.
     */
    resolvingId: Int? = null,
    /** Why the last attempt failed. It goes inside the sheet: the snackbar sits below it. */
    resolveError: String? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // The error is of the last one that was tried, not of all.
    var triedId by rememberSaveable { mutableStateOf<Int?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.notes_sync_conflicts),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.notes_these_notes_changed_on_the_server_and_on),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
            }

            items(conflicts, key = { it.id }) { conflict ->
                ConflictRow(
                    conflict = conflict,
                    isResolving = resolvingId == conflict.id,
                    error = resolveError.takeIf { resolvingId == null && triedId == conflict.id },
                    onResolve = { resolution ->
                        triedId = conflict.id
                        onResolve(conflict.id, resolution)
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConflictRow(
    conflict: NoteConflict,
    isResolving: Boolean,
    error: String? = null,
    onResolve: (NoteConflictResolution) -> Unit
) {
    Text(
        text = conflict.title.ifBlank { stringResource(R.string.notes_untitled_note) },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(12.dp))

    VersionPreview(label = stringResource(R.string.notes_yours), body = conflict.localContent)
    Spacer(Modifier.height(8.dp))
    VersionPreview(label = stringResource(R.string.notes_server), body = conflict.remoteContent)

    Spacer(Modifier.height(12.dp))

    if (isResolving) {
        // Without this the sheet does not change when tapped, and it looks like the button does not work.
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.notes_resolving),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        if (error != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        // "Keep mine" and "Keep server" **throw a version away for good**, so they ask for confirmation and say what
        // is lost. In the row itself: a dialog on top of the sheet would cover exactly what has to be read. "Keep
        // both", which destroys nothing, stays at one tap.
        var pendingConfirmation by remember { mutableStateOf<NoteConflictResolution?>(null) }
        when (val pendingResolution = pendingConfirmation) {
            null -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { pendingConfirmation = NoteConflictResolution.KEEP_LOCAL }) {
                    Text(stringResource(R.string.notes_keep_mine))
                }
                OutlinedButton(onClick = { pendingConfirmation = NoteConflictResolution.KEEP_REMOTE }) {
                    Text(stringResource(R.string.notes_keep_server))
                }
                // "Keep both" is the non-destructive option, and that is why it is the highlighted one.
                Button(onClick = { onResolve(NoteConflictResolution.KEEP_BOTH) }) {
                    Text(stringResource(R.string.notes_keep_both))
                }
            }
            else -> Column {
                Text(
                    text = if (pendingResolution == NoteConflictResolution.KEEP_LOCAL) {
                        stringResource(R.string.notes_keeping_yours_deletes_the_server_version)
                    } else {
                        stringResource(R.string.notes_keeping_the_server_version_deletes_yours)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { pendingConfirmation = null; onResolve(pendingResolution) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(
                            stringResource(
                                if (pendingResolution == NoteConflictResolution.KEEP_LOCAL) {
                                    R.string.notes_delete_server_version
                                } else {
                                    R.string.notes_delete_mine
                                }
                            )
                        )
                    }
                    OutlinedButton(onClick = { pendingConfirmation = null }) {
                        Text(stringResource(UiR.string.common_cancel))
                    }
                }
            }
        }
    }
}

/** A glimpse of one of the two versions. Trimmed: here you decide, you do not read the whole note. */
@Composable
private fun VersionPreview(label: String, body: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body.ifBlank { stringResource(R.string.notes_empty_body) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 720)
@Composable
private fun NoteConflictSheetPreview() {
    MaterialTheme {
        // Without the `ModalBottomSheet`, which is not rendered in a preview.
        Column(modifier = Modifier.padding(20.dp)) {
            ConflictRow(
                conflict = NoteConflict(
                    note = Note(
                        id = 1,
                        title = "Shopping list",
                        content = "- Bread\n- Milk\n- Good coffee"
                    ),
                    remoteContent = "- Bread\n- Milk\n- Tea"
                ),
                isResolving = false,
                onResolve = {}
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            ConflictRow(
                conflict = NoteConflict(
                    note = Note(id = 2, title = "Meeting", content = "Local"),
                    remoteContent = "Server"
                ),
                isResolving = true,
                onResolve = {}
            )
        }
    }
}
