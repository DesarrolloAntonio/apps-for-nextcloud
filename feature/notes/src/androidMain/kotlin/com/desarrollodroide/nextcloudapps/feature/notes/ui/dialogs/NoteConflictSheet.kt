package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution

/**
 * Resolution tray for deferred 412s (offline-first).
 *
 * It is the **only screen in the app that can destroy the user's text**: two of the three options
 * write to the server. That is why it:
 *
 * - **Shows both versions.** It used to show only the note title, so you chose blind
 *   which one to keep.
 * - **Scrolls** (`LazyColumn`). It was a bare `Column` inside the `ModalBottomSheet`: with three
 *   or four conflicts the last rows ended up off screen, with no way to reach them.
 * - **Says it is working.** Resolving is a 20-30 s network call;
 *   you pressed "Keep server" and the sheet stayed identical, so you pressed again. iOS already did this.
 * - **Wraps the buttons** (`FlowRow`). At 411 dp the three in a row do not fit and "Keep both"
 *   split into two lines inside its own pill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteConflictSheet(
    conflicts: List<NoteConflict>,
    onResolve: (noteId: Int, resolution: NoteConflictResolution) -> Unit,
    /**
     * Which note is being resolved, according to the ViewModel.
     *
     * The sheet used to hold it: it was set on tap and it was assumed that "when it finishes, that note
     * leaves `conflicts`". That only happens **if it goes well**. If the resolution fails (a note you
     * do not have permission to write, for example) the row stays in the list and "Resolving…"
     * kept spinning forever.
     */
    resolvingId: Int? = null,
    /** Why the last attempt failed. It goes inside the sheet: the snackbar sits below it. */
    resolveError: String? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            item {
                Text(
                    text = "Sync conflicts",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "These notes changed on the server and on this device. " +
                        "Choose which version to keep for each.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
            }

            items(conflicts, key = { it.id }) { conflict ->
                ConflictRow(
                    conflict = conflict,
                    isResolving = resolvingId == conflict.id,
                    error = resolveError.takeIf { resolvingId == null },
                    onResolve = { resolution -> onResolve(conflict.id, resolution) }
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
        text = conflict.title.ifBlank { "Untitled note" },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(12.dp))

    VersionPreview(label = "Yours", body = conflict.localContent)
    Spacer(Modifier.height(8.dp))
    VersionPreview(label = "Server", body = conflict.remoteContent)

    Spacer(Modifier.height(12.dp))

    if (isResolving) {
        // Without this the sheet did not change when tapped and it looked like the button did not work.
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Resolving…",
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
        // "Keep mine" and "Keep server" **throw a version away for good** and used to do it on the
        // first tap, deciding on a four-line preview. Now they ask for confirmation
        // in the row itself (a dialog on top of the sheet covers exactly what has to be read) and say
        // what is lost. "Keep both", which destroys nothing, stays at one tap.
        var pendingConfirmation by remember { mutableStateOf<NoteConflictResolution?>(null) }
        when (val pendingResolution = pendingConfirmation) {
            null -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { pendingConfirmation = NoteConflictResolution.KEEP_LOCAL }) {
                    Text("Keep mine")
                }
                OutlinedButton(onClick = { pendingConfirmation = NoteConflictResolution.KEEP_REMOTE }) {
                    Text("Keep server")
                }
                // "Keep both" is the non-destructive option, and that is why it is the highlighted one.
                Button(onClick = { onResolve(NoteConflictResolution.KEEP_BOTH) }) {
                    Text("Keep both")
                }
            }
            else -> Column {
                Text(
                    text = if (pendingResolution == NoteConflictResolution.KEEP_LOCAL) {
                        "Keeping yours deletes the server version. This can't be undone."
                    } else {
                        "Keeping the server version deletes yours. This can't be undone."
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
                        Text(if (pendingResolution == NoteConflictResolution.KEEP_LOCAL) "Delete server version" else "Delete mine")
                    }
                    OutlinedButton(onClick = { pendingConfirmation = null }) { Text("Cancel") }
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
                text = body.ifBlank { "(empty)" },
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
