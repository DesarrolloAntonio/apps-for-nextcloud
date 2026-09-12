package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BulkEditingBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDelete: () -> Unit,
    onMoveToFolder: () -> Unit,
    onAddTags: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * QA-A3-15: dentro de la **papelera** las tres acciones son imposibles —borrar, mover y
     * etiquetar exigen la fila en la caché local, y lo borrado no está ahí: el repositorio contesta
     * «it isn't in the local cache»—. Se dejan sólo *Seleccionar todo* y *Cancelar*, que sí valen.
     */
    permiteEditar: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("bm_bulk_bar"),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClearSelection, modifier = Modifier.testTag("bm_bulk_cancel")) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel selection"
                )
            }

            Text(
                text = "$selectedCount selected",
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onSelectAll, modifier = Modifier.testTag("bm_bulk_select_all")) {
                Icon(
                    imageVector = Icons.Default.SelectAll,
                    contentDescription = "Select all"
                )
            }

            if (permiteEditar) {
                IconButton(onClick = onAddTags, modifier = Modifier.testTag("bm_bulk_add_tags")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = "Add tags"
                    )
                }

                IconButton(onClick = onMoveToFolder, modifier = Modifier.testTag("bm_bulk_move")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                        contentDescription = "Move to folder"
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.testTag("bm_bulk_delete")) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete selected",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
