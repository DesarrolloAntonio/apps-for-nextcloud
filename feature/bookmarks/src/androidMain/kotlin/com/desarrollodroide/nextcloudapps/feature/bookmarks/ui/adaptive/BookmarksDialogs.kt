package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkDetailSheet
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.*
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.common.utils.countOf
import kotlinx.coroutines.launch

/**
 * All dialogs shared between the adaptive screen panes.
 * Extracted to reduce duplication between adaptive and standard screens.
 */
@Composable
fun BookmarksDialogs(
    uiState: BookmarksUiState,
    viewModel: BookmarksViewModel,
    showCreateDialog: Boolean,
    onDismissCreate: () -> Unit,
    editingBookmark: Bookmark?,
    onDismissEdit: () -> Unit,
    bookmarkToDelete: Bookmark?,
    onDismissDelete: () -> Unit,
    bookmarkToMove: Bookmark?,
    onDismissMove: () -> Unit,
    tagToDelete: String?,
    onDismissTagDelete: () -> Unit,
    showBulkDeleteConfirm: Boolean,
    onDismissBulkDelete: () -> Unit,
    showBulkMoveDialog: Boolean,
    onDismissBulkMove: () -> Unit,
    showBulkTagDialog: Boolean,
    onDismissBulkTag: () -> Unit,
    showBulkFolderMoveDialog: Boolean = false,
    onDismissBulkFolderMove: () -> Unit = {},
    showBulkFolderDeleteConfirm: Boolean = false,
    onDismissBulkFolderDelete: () -> Unit = {},
    /** QA-A3-10: la hoja de detalle pide confirmación por el mismo sitio que el menú ⋮. */
    onRequestDelete: (Bookmark) -> Unit = {},
    onBookmarkClick: (Bookmark) -> Unit
) {
    val portapapeles = LocalClipboard.current
    val scope = rememberCoroutineScope()

    if (showCreateDialog) {
        CreateBookmarkDialog(
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            // Preselect the folder the user is currently viewing (if any), like the iOS sheet.
            initialFolderId = uiState.selectedFolder?.id,
            onDismiss = onDismissCreate,
            onCreate = { url, title, description, tags, folderId ->
                // folderId null = root ("No folder"); -1 tells the VM to force root explicitly.
                viewModel.createBookmark(url, title, description, tags, folderIdOverride = folderId ?: -1)
                onDismissCreate()
            }
        )
    }

    editingBookmark?.let { bookmark ->
        EditBookmarkDialog(
            bookmark = bookmark,
            onDismiss = onDismissEdit,
            onSave = { title, url, description, tags ->
                viewModel.updateBookmark(bookmark, title, description, tags, url)
                onDismissEdit()
            }
        )
    }

    bookmarkToDelete?.let { bookmark ->
        DeleteBookmarkDialog(
            bookmarkTitle = bookmark.title,
            onDismiss = onDismissDelete,
            onConfirm = {
                viewModel.deleteBookmark(bookmark.id)
                onDismissDelete()
            }
        )
    }

    bookmarkToMove?.let { bookmark ->
        FolderPickerDialog(
            title = "Move bookmark",
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            onDismiss = onDismissMove,
            onFolderSelected = { folderId ->
                viewModel.moveBookmarkToFolder(bookmark, folderId)
                onDismissMove()
            }
        )
    }

    // Folder dialogs
    if (uiState.showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { viewModel.dismissCreateFolderDialog() },
            onCreate = { title -> viewModel.createFolder(title) }
        )
    }

    uiState.editingFolder?.let { folder ->
        RenameFolderDialog(
            currentTitle = folder.title,
            onDismiss = { viewModel.dismissEditFolder() },
            onRename = { newTitle -> viewModel.renameFolder(folder, newTitle) }
        )
    }

    uiState.folderToDelete?.let { folder ->
        DeleteFolderDialog(
            folderTitle = folder.title,
            onDismiss = { viewModel.dismissDeleteFolder() },
            onConfirm = { viewModel.deleteFolder(folder) }
        )
    }

    if (uiState.showMoveFolderPicker) {
        uiState.movingFolder?.let { folder ->
            FolderPickerDialog(
                title = "Move folder",
                folders = uiState.folders,
                currentUserId = uiState.currentUserId,
                writableSharedFolders = uiState.writableSharedFolders,
                excludeFolderId = folder.id,
                // REG-09: fuera también sus DESCENDIENTES. Excluir sólo la carpeta que mueves deja
                // ofrecer sus hijas como destino, que es meter una carpeta dentro de sí misma. El
                // servidor lo rechaza —comprobado el 2026-09-02: `PUT /folder/{id}` con un
                // `parent_folder` descendiente devuelve `Unsupported operation`—, así que no se
                // corrompe nada, pero la app te deja elegir algo que siempre va a fallar.
                excludeFolderIds = descendientesDe(folder.id, uiState.folders),
                onDismiss = { viewModel.dismissMoveFolderPicker() },
                onFolderSelected = { targetId ->
                    viewModel.moveFolder(folder, targetId)
                }
            )
        }
    }

    // Tag dialogs
    uiState.editingTag?.let { tag ->
        RenameTagDialog(
            currentTag = tag,
            onDismiss = { viewModel.dismissEditTag() },
            onRename = { newTag -> viewModel.renameTag(tag, newTag) }
        )
    }

    tagToDelete?.let { tag ->
        AlertDialog(
            onDismissRequest = onDismissTagDelete,
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete Tag") },
            text = { Text("Are you sure you want to delete the tag \"$tag\"? It will be removed from all bookmarks.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTag(tag)
                        onDismissTagDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissTagDelete) {
                    Text("Cancel")
                }
            }
        )
    }

    // Folder details dialog
    uiState.folderToShowDetails?.let { folder ->
        FolderDetailsDialog(
            folder = folder,
            bookmarkCount = uiState.folderCounts[folder.id] ?: 0,
            onDismiss = { viewModel.dismissFolderDetails() }
        )
    }

    // Share folder dialog
    uiState.sharingFolder?.let { folder ->
        ShareFolderDialog(
            folderTitle = folder.title,
            shares = uiState.folderShares,
            publicLink = uiState.folderPublicLink,
            isLoading = uiState.isLoadingShares,
            onDismiss = { viewModel.dismissShareFolder() },
            onShareWithUser = { username, canWrite, canShare ->
                viewModel.shareWithUser(username, canWrite, canShare)
            },
            onUpdatePermissions = { shareId, canWrite, canShare ->
                viewModel.updateSharePermissions(shareId, canWrite, canShare)
            },
            onDeleteShare = { viewModel.deleteShare(it) },
            onTogglePublicLink = { viewModel.togglePublicLink() },
            // QA-A3-02: el botón estaba puesto y no hacía NADA (callback vacío). El enlace
            // público no se puede seleccionar ni ver entero en el diálogo, así que copiarlo era
            // la única forma de usarlo.
            onCopyPublicLink = { enlace ->
                // Misma etiqueta que ponía el `ClipboardManager` antiguo.
                val clip = ClipData.newPlainText("plain text", enlace)
                scope.launch { portapapeles.setClipEntry(clip.toClipEntry()) }
            }
        )
    }

    // Bookmark detail sheet
    uiState.selectedBookmark?.let { bookmark ->
SelectionContainer {
            BookmarkDetailSheet(
                bookmark = bookmark,
                availableTags = uiState.tags,
                allFolders = uiState.folders,
                onDismiss = { viewModel.selectBookmark(null) },
                onSave = { title, description, tags, url ->
                    viewModel.updateBookmark(bookmark, title, description, tags, url)
                },
                onOpenUrl = {
                    viewModel.clickBookmark(bookmark)
                    onBookmarkClick(bookmark)
                },
                // QA-A3-10: «Delete Bookmark» borraba al primer toque, mientras que el mismo
                // borrado desde el menú ⋮ y desde el lote sí preguntan. Ahora pasa por el mismo
                // diálogo de confirmación.
                onDelete = {
                    viewModel.selectBookmark(null)
                    onRequestDelete(bookmark)
                }
            )
        }
    }

    // Bulk operation dialogs
    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = onDismissBulkDelete,
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Move " + countOf(uiState.selectedBookmarks.size, "bookmark") + " to trash?") },
            // QA 2026-08-11: el título ya decía «Move 1 bookmark» y el cuerpo seguía en plural
            // —«Selected bookmarks… restore them»— en la misma tarjeta. Con uno seleccionado,
            // singular entero.
            text = {
                val one = uiState.selectedBookmarks.size == 1
                Text(
                    if (one) {
                        "This bookmark will be moved to the trash. You can restore it from there."
                    } else {
                        "Selected bookmarks will be moved to the trash. " +
                            "You can restore them from there."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSelectedBookmarks()
                        onDismissBulkDelete()
                    }
                ) {
                    Text("Move to trash")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissBulkDelete) {
                    Text("Cancel")
                }
            }
        )
    }

    // QA-A3-03: borrar carpetas en lote NO preguntaba nada —y con la carpeta se va lo que tiene
    // dentro—, mientras que borrar una sola sí confirma.
    if (showBulkFolderDeleteConfirm) {
        AlertDialog(
            onDismissRequest = onDismissBulkFolderDelete,
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete " + countOf(uiState.selectedFolders.size, "folder") + "?") },
            text = {
                val una = uiState.selectedFolders.size == 1
                Text(
                    if (una) {
                        "The folder and the bookmarks inside it will be moved to the trash."
                    } else {
                        "The folders and the bookmarks inside them will be moved to the trash."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSelectedFolders()
                        onDismissBulkFolderDelete()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissBulkFolderDelete) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBulkMoveDialog) {
        FolderPickerDialog(
            title = "Move " + countOf(uiState.selectedBookmarks.size, "bookmark"),
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            onDismiss = onDismissBulkMove,
            onFolderSelected = { folderId ->
                viewModel.moveSelectedToFolder(folderId)
                onDismissBulkMove()
            }
        )
    }

    if (showBulkFolderMoveDialog) {
        FolderPickerDialog(
            title = "Move " + countOf(uiState.selectedFolders.size, "folder"),
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            excludeFolderIds = uiState.selectedFolders,
            onDismiss = onDismissBulkFolderMove,
            onFolderSelected = { folderId ->
                viewModel.moveSelectedFolders(folderId)
                onDismissBulkFolderMove()
            }
        )
    }

    if (showBulkTagDialog) {
        BulkTagDialog(
            availableTags = uiState.tags,
            onDismiss = onDismissBulkTag,
            onApply = { tags ->
                viewModel.addTagsToSelected(tags)
                onDismissBulkTag()
            }
        )
    }
}

@Composable
private fun BulkTagDialog(
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>) -> Unit
) {
    var tagsText by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        // `imePadding`: sin esto los botones se van DEBAJO del teclado (`BM-A3`).
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text("Add Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma separated)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (availableTags.isNotEmpty()) {
                    Text(
                        "Suggestions:",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(availableTags.take(10)) { tag ->
                            AssistChip(
                                onClick = {
                                    tagsText = if (tagsText.isBlank()) tag
                                    else "$tagsText, $tag"
                                },
                                label = { Text(tag, fontSize = 12.sp) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (tags.isNotEmpty()) onApply(tags)
                },
                enabled = tagsText.isNotBlank()
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Los ids de todo lo que cuelga de [raiz], a cualquier profundidad.
 *
 * Se recorre por `parentFolder` sobre la lista plana en vez de por `children`, que en `uiState`
 * puede venir a null. El bucle para cuando una vuelta no añade nada, así que un ciclo en los datos
 * —que el servidor no deja crear, pero la caché local podría traer— no lo cuelga.
 */
private fun descendientesDe(raiz: Int, todas: List<Folder>): Set<Int> {
    val encontrados = mutableSetOf(raiz)
    do {
        val antes = encontrados.size
        todas.forEach { if (it.parentFolder in encontrados) encontrados += it.id }
    } while (encontrados.size != antes)
    return encontrados - raiz
}
