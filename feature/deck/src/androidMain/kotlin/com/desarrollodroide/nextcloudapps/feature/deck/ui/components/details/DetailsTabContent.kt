package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.mikepenz.markdown.m3.Markdown
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailsTabContent(
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    description: String,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onToggleLabel: (Label) -> Unit,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onDueDateChange: (String?) -> Unit,
    onStartDateChange: (String?) -> Unit,
    onColorChange: (String?) -> Unit
) {
    var isLabelSelectorExpanded by remember { mutableStateOf(false) }
    var isUserSelectorExpanded by remember { mutableStateOf(false) }
    val selectedLabels = card.labels ?: emptyList()
    val assignedUsers = card.assignedUsers ?: emptyList()
    val isDone = !card.done.isNullOrEmpty()
    val isArchived = card.archived

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // «Mark as done» arriba del todo: es LA acción de la tarjeta, y estaba enterrada al
        // final, después de las etiquetas, los asignados, las dos fechas y el selector de
        // color — había que bajar media pantalla para marcar algo como hecho.
        // Mark as done / Completed section (only show if not archived)
        if (!isArchived) {
            if (isDone) {
                // Show completed date and unmark button
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF4CAF50).copy(alpha = 0.1f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = Color(0xFF4CAF50)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Completed",
                                    color = Color(0xFF4CAF50),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                card.done?.let { doneDate ->
                                    Text(
                                        text = DateUtils.formatDateTime(doneDate),
                                        color = Color(0xFF4CAF50).copy(alpha = 0.7f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        // Unmark button (X)
                        IconButton(
                            onClick = onMarkAsDone,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Unmark as done",
                                modifier = Modifier.size(20.dp),
                                tint = Color(0xFF4CAF50)
                            )
                        }
                    }
                }

                // Archive card button (only shown when completed)
                OutlinedButton(
                    onClick = onArchiveCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Archive card")
                }
            } else {
                // Mark as done button
                OutlinedButton(
                    onClick = onMarkAsDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mark as done")
                }
            }
        }

        // Labels section
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            val unselectedLabels = availableLabels.filter { available ->
                selectedLabels.none { it.id == available.id }
            }

            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                // Header row with title and expand/collapse icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isArchived) Modifier.clickable { isLabelSelectorExpanded = !isLabelSelectorExpanded }
                            else Modifier
                        )
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Label,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Labels",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    // Add label icon (only show if not archived)
                    if (unselectedLabels.isNotEmpty() && !isArchived) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isLabelSelectorExpanded)
                                    Icons.Outlined.Close
                                else
                                    Icons.Outlined.Add,
                                contentDescription = if (isLabelSelectorExpanded) "Close" else "Add label",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Active labels
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                ) {
                    selectedLabels.forEach { label ->
                        key(label.id) {
                            SelectableLabelChip(
                                label = label,
                                showRemoveIcon = !isArchived,
                                onClick = if (!isArchived) {{ onToggleLabel(label) }} else {{}}
                            )
                        }
                    }
                }

                // Available labels (expandable)
                AnimatedVisibility(
                    visible = isLabelSelectorExpanded && unselectedLabels.isNotEmpty(),
                    enter = expandVertically(tween(200)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap to add:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                        ) {
                            unselectedLabels.forEach { label ->
                                key(label.id) {
                                    SelectableLabelChip(
                                        label = label,
                                        showRemoveIcon = false,
                                        onClick = { onToggleLabel(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Assigned to section
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            // Users not yet assigned to the card
            val unassignedUsers = availableUsers.filter { user ->
                assignedUsers.none { it.participant.uid == user.uid }
            }

            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                // Header row with title and expand/collapse icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isArchived) Modifier.clickable { isUserSelectorExpanded = !isUserSelectorExpanded }
                            else Modifier
                        )
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Assigned to",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    // Add user icon (only show if not archived)
                    if (unassignedUsers.isNotEmpty() && !isArchived) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isUserSelectorExpanded)
                                    Icons.Outlined.Close
                                else
                                    Icons.Outlined.Add,
                                contentDescription = if (isUserSelectorExpanded) "Close" else "Add user",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Assigned users
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                ) {
                    assignedUsers.forEach { assignedUser ->
                        key(assignedUser.participant.uid) {
                            SelectableUserChip(
                                userId = assignedUser.participant.uid,
                                displayName = assignedUser.participant.displayname ?: assignedUser.participant.uid,
                                showRemoveIcon = !isArchived,
                                onClick = if (!isArchived) {{ onUnassignUser(assignedUser.participant.uid) }} else {{}}
                            )
                        }
                    }
                }

                // Available users (expandable)
                AnimatedVisibility(
                    visible = isUserSelectorExpanded && unassignedUsers.isNotEmpty(),
                    enter = expandVertically(tween(200)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap to assign:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                        ) {
                            unassignedUsers.forEach { user ->
                                key(user.uid) {
                                    SelectableUserChip(
                                        userId = user.uid,
                                        displayName = user.displayname ?: user.uid,
                                        showRemoveIcon = false,
                                        onClick = { onAssignUser(user) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Due date section
        DueDateSection(
            dueDate = card.duedate,
            onDueDateChange = onDueDateChange,
            isReadOnly = isArchived
        )

        // Start date section (Deck 1.18.0+)
        StartDateSection(
            startDate = card.startdate,
            onStartDateChange = onStartDateChange,
            isReadOnly = isArchived
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Card color section
        CardColorSection(
            currentColor = card.color,
            onColorSelected = onColorChange,
            isReadOnly = isArchived
        )

        // Archived card notice
        if (isArchived) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "This card is archived",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                }
            }

            // Unarchive card button
            OutlinedButton(
                onClick = onUnarchiveCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Unarchive,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Unarchive card")
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

        // Description section
        DescriptionSection(
            description = description,
            onDescriptionChange = onDescriptionChange,
            isArchived = isArchived
        )
    }
}

@Composable
private fun DescriptionSection(
    description: String,
    onDescriptionChange: (String) -> Unit,
    isArchived: Boolean
) {
    var isEditing by remember { mutableStateOf(false) }
    // Local state for editing - only sync to server when user saves
    var editingDescription by remember(description) { mutableStateOf(description) }

    // Avisar antes de tirar la descripción.
    //
    // Se editaba en un buffer local y tanto la X como el botón atrás lo descartaban en silencio:
    // escribías medio párrafo, salías sin darte cuenta, y no había ni aviso ni forma de recuperarlo.
    // Aquí NO se autoguarda como en Notes a propósito: la descripción de una card es un campo con
    // botón de guardar explícito, y guardar a escondidas sería igual de sorprendente que perderlo.
    val hasUnsavedDescription = isEditing && editingDescription != description
    var showDiscardDialog by remember { mutableStateOf(false) }

    // El atrás no saca de la pantalla mientras haya texto sin guardar: pregunta primero.
    InterceptBackWhile(enabled = hasUnsavedDescription) { showDiscardDialog = true }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("The description has changes that haven't been saved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        editingDescription = description
                        isEditing = false
                        showDiscardDialog = false
                    }
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Keep editing") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Header with title and edit button - OUTSIDE the card
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Description",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            if (!isArchived) {
                Row {
                    if (isEditing) {
                        // Cancel button
                        IconButton(
                            onClick = {
                                if (hasUnsavedDescription) {
                                    showDiscardDialog = true
                                } else {
                                    editingDescription = description
                                    isEditing = false
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Cancel",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (isEditing) {
                                // Save the description
                                if (editingDescription != description) {
                                    onDescriptionChange(editingDescription)
                                }
                                isEditing = false
                            } else {
                                isEditing = true
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Outlined.Check else Icons.Outlined.Edit,
                            contentDescription = if (isEditing) "Save" else "Edit",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                if (isEditing && !isArchived) {
                    // Markdown toolbar
                    MarkdownToolbar(
                        onInsertMarkdown = { markdown ->
                            editingDescription = editingDescription + markdown
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Edit mode - simple TextField without border
                    BasicTextField(
                        value = editingDescription,
                        onValueChange = { editingDescription = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 150.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp
                        ),
                        decorationBox = { innerTextField ->
                            Box {
                                if (editingDescription.isEmpty()) {
                                    Text(
                                        text = "Add a description (supports Markdown)...",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 14.sp
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                } else {
                    // View mode - rendered Markdown, con las casillas de tarea clicables.
                    if (description.isNotEmpty()) {
                        TaskListMarkdown(
                            content = description,
                            modifier = Modifier.fillMaxWidth(),
                            // Marcar una casilla guarda al momento: es un gesto de un toque, no una
                            // edición de texto, así que pedir "guardar" después sería absurdo.
                            // En archivada se pasa null y quedan como estaban: sólo lectura.
                            onToggleTask = if (isArchived) null else onDescriptionChange
                        )
                    } else {
                        Text(
                            text = if (isArchived) "No description" else "Tap edit to add a description...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownToolbar(
    onInsertMarkdown: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Bold
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatBold,
            contentDescription = "Bold",
            onClick = { onInsertMarkdown("**text**") }
        )

        // Italic
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatItalic,
            contentDescription = "Italic",
            onClick = { onInsertMarkdown("*text*") }
        )

        // Strikethrough
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatStrikethrough,
            contentDescription = "Strikethrough",
            onClick = { onInsertMarkdown("~~text~~") }
        )

        // Heading
        MarkdownToolbarButton(
            icon = Icons.Outlined.Title,
            contentDescription = "Heading",
            onClick = { onInsertMarkdown("\n# Heading\n") }
        )

        // Bullet list
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListBulleted,
            contentDescription = "Bullet list",
            onClick = { onInsertMarkdown("\n- Item\n") }
        )

        // Numbered list
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListNumbered,
            contentDescription = "Numbered list",
            onClick = { onInsertMarkdown("\n1. Item\n") }
        )

        // Code
        MarkdownToolbarButton(
            icon = Icons.Outlined.Code,
            contentDescription = "Code",
            onClick = { onInsertMarkdown("`code`") }
        )

        // Link
        MarkdownToolbarButton(
            icon = Icons.Outlined.Link,
            contentDescription = "Link",
            onClick = { onInsertMarkdown("[text](url)") }
        )
    }
}

@Composable
private fun MarkdownToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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

@Composable
private fun SelectableUserChip(
    userId: String,
    displayName: String,
    showRemoveIcon: Boolean,
    onClick: () -> Unit
) {
    val userColor = generateUserColor(userId)

    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = displayName,
                fontSize = 13.sp
            )
        },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(userColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayName.first().uppercase(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        trailingIcon = if (showRemoveIcon) {
            {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove",
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null,
        colors = AssistChipDefaults.assistChipColors(
            containerColor = userColor.copy(alpha = 0.12f)
        ),
        border = AssistChipDefaults.assistChipBorder(
            enabled = true,
            borderColor = userColor.copy(alpha = 0.3f)
        )
    )
}

private fun generateUserColor(username: String): Color {
    val colors = listOf(
        Color(0xFFE91E63), // Pink
        Color(0xFF9C27B0), // Purple
        Color(0xFF673AB7), // Deep Purple
        Color(0xFF3F51B5), // Indigo
        Color(0xFF2196F3), // Blue
        Color(0xFF00BCD4), // Cyan
        Color(0xFF009688), // Teal
        Color(0xFF4CAF50), // Green
        Color(0xFF8BC34A), // Light Green
        Color(0xFFFF9800), // Orange
        Color(0xFFFF5722), // Deep Orange
        Color(0xFF795548), // Brown
        Color(0xFF607D8B)  // Blue Grey
    )

    val hash = username.hashCode()
    val index = abs(hash) % colors.size
    return colors[index]
}
