package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConflictChoice
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConflictOption
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.notes.R

/**
 * Resolution tray for deferred 412s (offline-first).
 *
 * One [ConflictChoice] per note. It **scrolls** (`LazyColumn`): with three or four conflicts the last rows do not fit
 * on the screen.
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
                ConflictChoice(
                    title = conflict.title.ifBlank { stringResource(R.string.notes_untitled_note) },
                    mine = conflict.localContent,
                    server = conflict.remoteContent,
                    isResolving = resolvingId == conflict.id,
                    onResolve = { option ->
                        triedId = conflict.id
                        onResolve(conflict.id, option.toResolution())
                    },
                    error = resolveError.takeIf { resolvingId == null && triedId == conflict.id }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

private fun ConflictOption.toResolution(): NoteConflictResolution = when (this) {
    ConflictOption.MINE -> NoteConflictResolution.KEEP_LOCAL
    ConflictOption.SERVER -> NoteConflictResolution.KEEP_REMOTE
    ConflictOption.BOTH -> NoteConflictResolution.KEEP_BOTH
}
