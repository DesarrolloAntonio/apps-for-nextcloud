package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditBookmarkDialog(
    bookmark: Bookmark,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, description: String, tags: List<String>) -> Unit
) {
    var title by remember { mutableStateOf(bookmark.title) }
    var url by remember { mutableStateOf(bookmark.url) }
    var description by remember { mutableStateOf(bookmark.description) }
    var tagsText by remember { mutableStateOf(bookmark.tags.joinToString(", ")) }
    // QA-A3-06: aquí no se validaba nada. El caso de uso exige esquema (`^(https?|ftp|file)://`),
    // así que escribir «example.com» —que el diálogo de crear acepta y completa solo— cerraba el
    // diálogo, perdía lo escrito y sustituía la LISTA por un error a pantalla completa.
    var urlError by remember { mutableStateOf(false) }
    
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
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Edit Bookmark") },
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
                // URL (editable)
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    label = { Text("URL") },
                    isError = urlError,
                    supportingText = if (urlError) {
                        { Text("Enter a valid address, like example.com") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_url"),
                    enabled = true,
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("Bookmark title") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_title"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Optional description") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_description"),
                    minLines = 2,
                    maxLines = 3
                )
                
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags") },
                    placeholder = { Text("Separate with commas") },
                    supportingText = { Text("e.g., work, important, reading") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_tags"),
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
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // Mismo criterio que al crear: se completa el esquema que falte y, si aun así
                    // no vale, el diálogo se queda abierto con lo escrito y el error en el campo.
                    val normalizada = normalizarUrl(url)
                    if (normalizada == null) {
                        urlError = true
                    } else {
                        val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        onSave(title, normalizada, description, tags)
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_edit_bookmark_cancel")) {
                Text("Cancel")
            }
        }
    )
}


/**
 * La URL tal y como hay que mandarla, o `null` si no vale.
 *
 * `ManageBookmarksUseCase` exige esquema, así que «example.com» se completa a «https://example.com»
 * —es lo que hace el diálogo de crear— en vez de rebotar contra el caso de uso.
 */
internal fun normalizarUrl(url: String): String? {
    val limpia = url.trim()
    if (limpia.isBlank()) return null
    val conEsquema = when {
        limpia.startsWith("http://") || limpia.startsWith("https://") -> limpia
        // Un esquema distinto (ftp://, file://) se respeta: el caso de uso los acepta.
        Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(limpia) -> limpia
        else -> "https://$limpia"
    }
    // Detrás del esquema tiene que haber algo que parezca un host.
    val resto = conEsquema.substringAfter("://")
    return if (resto.isNotBlank() && !resto.startsWith("/")) conEsquema else null
}
