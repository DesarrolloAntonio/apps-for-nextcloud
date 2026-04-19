package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateBookmarkDialog(
    onDismiss: () -> Unit,
    onCreate: (url: String, title: String, description: String, tags: List<String>) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }
    
    AlertDialog(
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
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("Bookmark title") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Optional description") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 3
                )
                
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags") },
                    placeholder = { Text("Separate with commas") },
                    supportingText = { Text("e.g., work, important, reading") },
                    modifier = Modifier.fillMaxWidth(),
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
                            tags
                        )
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun isValidUrl(url: String): Boolean {
    return url.startsWith("http://") || url.startsWith("https://") || url.contains(".")
}
