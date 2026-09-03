package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder as BookmarkFolder
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateBookmarkDialog(
    folders: List<BookmarkFolder>,
    initialFolderId: Int? = null,
    /** Logged-in username — folders owned by someone else (shared WITH me) aren't valid create destinations. */
    currentUserId: String? = null,
    /** Carpetas ajenas con permiso de escritura: también valen como destino. */
    writableSharedFolders: Set<Int> = emptySet(),
    onDismiss: () -> Unit,
    onCreate: (url: String, title: String, description: String, tags: List<String>, folderId: Int?) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }
    // Selected destination folder. null = root ("No folder"), matching the iOS "Save to" picker.
    var selectedFolderId by remember { mutableStateOf(initialFolderId) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    
    AlertDialog(
        // Un `Dialog` abre su propia raíz de composición, así que el
        // `testTagsAsResourceId` de MainActivity no llega: sin esto los testTag de
        // dentro son invisibles para UiAutomator aunque se vean en pantalla.
        // `imePadding`: con el teclado abierto los botones Add/Cancel se quedaban DEBAJO del
        // teclado y el diálogo sólo scrolleaba hasta «Save to», así que en un teléfono de 411 dp
        // no había forma de terminar de crear el marcador: Enter no cierra el teclado y el atrás
        // cierra el diálogo entero, perdiendo lo escrito (medido el 2026-09-02).
        modifier = Modifier
            .exposeTestTags()
            .imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Add Bookmark") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Tope de alto: sin él la columna crece y empuja los botones fuera de la
                    // pantalla en cuanto sube el teclado.
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    label = { Text("URL *") },
                    placeholder = { Text("example.com") },
                    isError = urlError,
                    supportingText = when {
                        urlError -> { { Text("Please enter a valid URL") } }
                        url.isNotBlank() && !url.startsWith("http://") && !url.startsWith("https://") ->
                            { { Text("https:// will be added automatically") } }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_url"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("Bookmark title") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_title"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Optional description") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_description"),
                    minLines = 2,
                    maxLines = 3
                )
                
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags") },
                    placeholder = { Text("Separate with commas") },
                    supportingText = { Text("e.g., work, important, reading") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_tags"),
                    singleLine = true
                )
                
                // Show tag chips
                if (tagsText.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tag ->
                            AssistChip(
                                onClick = { },
                                label = { Text(tag) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    labelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                // Destination folder picker ("Save to") — matches the iOS create sheet. null = root.
                ExposedDropdownMenuBox(
                    expanded = folderMenuExpanded,
                    onExpandedChange = { folderMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = folders.firstOrNull { it.id == selectedFolderId }?.title
                            ?: "No folder (root)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Save to") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (selectedFolderId == null) Icons.Default.FolderOff
                                else Icons.Default.Folder,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderMenuExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = folderMenuExpanded,
                        onDismissRequest = { folderMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("No folder (root)") },
                            leadingIcon = { Icon(Icons.Default.FolderOff, contentDescription = null) },
                            onClick = {
                                selectedFolderId = null
                                folderMenuExpanded = false
                            }
                        )
                        // Se saltan las ajenas SIN permiso de escritura: en las compartidas con
                        // `canWrite` el servidor sí deja crear, y la web las ofrece.
                        folders.filter {
                            it.userId == null || it.userId == currentUserId ||
                                it.id in writableSharedFolders
                        }.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.title) },
                                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                onClick = {
                                    selectedFolderId = folder.id
                                    folderMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = url.trim()
                    // Auto-prepend https:// when the user omits the scheme — avoids the
                    // server rejecting "example.com" with a 400 that used to crash the
                    // create flow silently.
                    val normalized = when {
                        trimmed.isBlank() -> ""
                        trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                        else -> "https://$trimmed"
                    }
                    if (normalized.isBlank() || !isValidUrl(normalized)) {
                        urlError = true
                    } else {
                        val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        onCreate(
                            normalized,
                            title.ifEmpty { normalized },
                            description,
                            tags,
                            selectedFolderId
                        )
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_create_bookmark_cancel")) {
                Text("Cancel")
            }
        }
    )
}

private fun isValidUrl(url: String): Boolean {
    return url.startsWith("http://") || url.startsWith("https://") || url.contains(".")
}
