package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikepenz.markdown.m3.Markdown

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditor(
    title: String,
    content: String,
    category: String,
    isFavorite: Boolean = false,
    isNewNote: Boolean = false,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onCategoryClick: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    /** Hide the back arrow when the editor is a permanently-visible pane
     *  (tablet 3-pane), where there is nothing to navigate back from. */
    showBackButton: Boolean = true
) {
    var isPreviewMode by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(if (isNewNote) "New Note" else "Edit Note")
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    navigationIcon = {
                        if (showBackButton) {
                            FilledIconButton(
                                onClick = onCancel,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Cancel"
                                )
                            }
                        }
                    },
                    actions = {
                        FilledIconButton(
                            onClick = { isPreviewMode = !isPreviewMode },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = if (isPreviewMode) Icons.Default.Edit
                                else Icons.Default.Visibility,
                                contentDescription = if (isPreviewMode) "Edit" else "Preview"
                            )
                        }
                        if (onToggleFavorite != null) {
                            FilledIconButton(
                                onClick = onToggleFavorite,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isFavorite) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Star
                                    else Icons.Outlined.StarBorder,
                                    contentDescription = if (isFavorite) "Remove from favorites"
                                    else "Add to favorites"
                                )
                            }
                        }
                        if (onDelete != null) {
                            FilledIconButton(
                                onClick = onDelete,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete note"
                                )
                            }
                        }
                        FilledIconButton(
                            onClick = onSave,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save note"
                            )
                        }
                    }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Title field (always editable)
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                placeholder = {
                    Text(
                        "Title",
                        style = TextStyle(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                },
                textStyle = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Category chip
            SuggestionChip(
                onClick = onCategoryClick,
                label = {
                    Text(
                        text = category.ifBlank { "No category" },
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Label,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (isPreviewMode) {
                // Preview mode - rendered Markdown
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    if (content.isNotEmpty()) {
                        Markdown(
                            content = content,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "Nothing to preview",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            } else {
                // Edit mode - Markdown toolbar + text editor
                MarkdownToolbar(
                    onInsertMarkdown = { markdown ->
                        onContentChange(content + markdown)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Content editor
                OutlinedTextField(
                    value = content,
                    onValueChange = onContentChange,
                    placeholder = {
                        Text("Write your note (supports Markdown)...")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
                    ),
                    maxLines = Int.MAX_VALUE
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    } // Surface
}

@Composable
private fun MarkdownToolbar(
    onInsertMarkdown: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatBold,
            contentDescription = "Bold",
            onClick = { onInsertMarkdown("**text**") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatItalic,
            contentDescription = "Italic",
            onClick = { onInsertMarkdown("*text*") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatStrikethrough,
            contentDescription = "Strikethrough",
            onClick = { onInsertMarkdown("~~text~~") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Title,
            contentDescription = "Heading",
            onClick = { onInsertMarkdown("\n# Heading\n") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListBulleted,
            contentDescription = "Bullet list",
            onClick = { onInsertMarkdown("\n- Item\n") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListNumbered,
            contentDescription = "Numbered list",
            onClick = { onInsertMarkdown("\n1. Item\n") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Code,
            contentDescription = "Code",
            onClick = { onInsertMarkdown("`code`") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Link,
            contentDescription = "Link",
            onClick = { onInsertMarkdown("[text](url)") }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.CheckBox,
            contentDescription = "Checkbox",
            onClick = { onInsertMarkdown("\n- [ ] Task\n") }
        )
    }
}

@Composable
private fun MarkdownToolbarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
