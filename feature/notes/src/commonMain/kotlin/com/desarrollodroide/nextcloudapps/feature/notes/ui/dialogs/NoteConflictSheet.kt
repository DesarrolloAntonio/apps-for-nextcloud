package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution

/**
 * Resolution tray for notes parked in a deferred 412 conflict (offline-first F2). Each note was
 * edited both on the server and on this device; the local edit is preserved and the server's
 * version stashed until the user picks per note. "Keep both" is the safe, non-destructive default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteConflictSheet(
    conflicts: List<Note>,
    onResolve: (noteId: Int, resolution: NoteConflictResolution) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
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

            conflicts.forEachIndexed { index, note ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                }
                Text(
                    text = note.title.ifBlank { "Untitled note" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onResolve(note.id, NoteConflictResolution.KEEP_LOCAL) }
                    ) {
                        Text("Keep mine")
                    }
                    OutlinedButton(
                        onClick = { onResolve(note.id, NoteConflictResolution.KEEP_REMOTE) }
                    ) {
                        Text("Keep server")
                    }
                    Button(
                        onClick = { onResolve(note.id, NoteConflictResolution.KEEP_BOTH) }
                    ) {
                        Text("Keep both")
                    }
                }
            }
        }
    }
}
