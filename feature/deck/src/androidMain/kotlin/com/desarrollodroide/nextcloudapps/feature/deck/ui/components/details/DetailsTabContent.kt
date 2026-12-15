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
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.mikepenz.markdown.m3.Markdown
import kotlin.math.abs

/** Which attribute has its editor open; `null`, none. */
private enum class CardAttribute { Labels, Assignees, DueDate, StartDate, Color }

/** The name of the Deck palette colour, so the user is not shown a hex. */
private fun cardColorName(hex: String): String = when (hex.uppercase()) {
    "31CC7C" -> "Green"
    "317CCC" -> "Blue"
    "FF7A66" -> "Coral"
    "F1DB50" -> "Yellow"
    "7C31CC" -> "Purple"
    "CC317C" -> "Pink"
    "31CCC7" -> "Cyan"
    "CC7C31" -> "Orange"
    "808080" -> "Gray"
    "000000" -> "Black"
    else -> "Custom"
}

/**
 * The assignees as a row value: overlapping avatars with the names after them. Removing someone
 * is done in the dialog, so the chips here have no X.
 */
@Composable
private fun AssigneesValue(assignedUsers: List<AssignedUser>) {
    val names = assignedUsers.map { it.participant.displayname ?: it.participant.uid }

    Row(verticalAlignment = Alignment.CenterVertically) {
        // The overlap is in the spacing and not in a per-avatar `offset`: the text used to compensate
        // the shift with a padding of `10 - 8·(n-1)` dp, which with THREE assignees is -6 and Compose
        // throws "Padding must be non-negative" (the app crashed on opening the card, and since the
        // destination is restored, on relaunch too).
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            assignedUsers.take(3).forEachIndexed { index, assigned ->
                val name = names[index]
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(generateUserColor(assigned.participant.uid)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Text(
            text = names.joinToString(", "),
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailsTabContent(
    /**
     * What goes ABOVE the tab content (header, main action and the tabs themselves), drawn INSIDE
     * this tab's scroll.
     *
     * This is deliberate: if the header lives outside, it stays pinned and only the part below
     * scrolls, which on a phone is a small window. Drawn in here, the whole page scrolls and the
     * header moves up with it. Each tab has its own scroll, so each one has to draw it.
     */
    header: @Composable () -> Unit = {},
    /**
     * The tab's scroll state, hoisted: each tab keeps its position when you switch to another
     * and back.
     */
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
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
    var editing by remember { mutableStateOf<CardAttribute?>(null) }
    val selectedLabels = card.labels ?: emptyList()
    val assignedUsers = card.assignedUsers ?: emptyList()
    val isArchived = card.archived

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
    ) {
        header()

        // The tab content has margins; the header does NOT, it goes edge to edge (its colour reaches
        // the screen borders).
        Column(modifier = Modifier.padding(16.dp)) {
            // ALL the attributes in ONE panel. They used to be four cards (labels, assignees, dates,
            // colour), each with a bold header, 16dp of padding and another 16 of spacing to the next:
            // half a screen to say the card has no date or colour. And the colour ALWAYS showed its
            // eleven circles.
            //
            // Also, **what is empty does not take a row**: it goes down to the pile of chips at the end.
            // A new card used to have four rows saying "Nobody", "No due date", "No start date" and
            // "None" (four icons, four titles and no data); now it is a line of chips to set them.
            val due = card.duedate?.takeIf { it.isNotBlank() }
            val start = card.startdate?.takeIf { it.isNotBlank() }
            val colorHex = card.color?.takeIf { it.isNotBlank() }
            val editable = !isArchived

            // The labels are shown in the header, so they get NO row here: only the chip that opens
            // their dialog. Repeating them in the panel showed the same thing twice.
            val chips = buildList<Pair<String, CardAttribute>> {
                if (editable) add("Add labels" to CardAttribute.Labels)
                if (editable && assignedUsers.isEmpty()) add("Add assignee" to CardAttribute.Assignees)
                if (editable && due == null) add("Add due date" to CardAttribute.DueDate)
                if (editable && start == null) add("Add start date" to CardAttribute.StartDate)
                if (editable && colorHex == null) add("Add color" to CardAttribute.Color)
            }
            val hasRows = assignedUsers.isNotEmpty() || due != null || start != null || colorHex != null

            if (hasRows || chips.isNotEmpty()) {
                CardAttributesPanel {
                    if (assignedUsers.isNotEmpty()) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Group,
                            label = "Assigned to",
                            testTag = "card_attr_assignees",
                            restShape = ExpressiveShape.Cookie,
                            pressShape = ExpressiveShape.Clover,
                            onEdit = if (editable) ({ editing = CardAttribute.Assignees }) else null,
                        ) {
                            AssigneesValue(assignedUsers)
                        }
                    }

                    if (due != null) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Event,
                            label = "Due",
                            testTag = "card_attr_due",
                            restShape = ExpressiveShape.Clover,
                            pressShape = ExpressiveShape.Squircle,
                            onEdit = if (editable) ({ editing = CardAttribute.DueDate }) else null,
                        ) {
                            CardDateValue(due)
                        }
                    }

                    if (start != null) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Schedule,
                            label = "Start",
                            testTag = "card_attr_start",
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Cookie,
                            onEdit = if (editable) ({ editing = CardAttribute.StartDate }) else null,
                        ) {
                            CardDateValue(start)
                        }
                    }

                    if (colorHex != null) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Palette,
                            label = "Color",
                            testTag = "card_attr_color",
                            restShape = ExpressiveShape.Burst,
                            pressShape = ExpressiveShape.Clover,
                            onEdit = if (editable) ({ editing = CardAttribute.Color }) else null,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(ColorUtils.parseColorString(colorHex))
                                )
                                Text(
                                    text = cardColorName(colorHex),
                                    modifier = Modifier.padding(start = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    if (chips.isNotEmpty()) {
                        // With its title: the buttons hanging under the rows did not say what they were for.
                        // "ADD TO CARD" presents them as what the card does NOT have yet.
                        CardAttributeActionsLabel(
                            modifier = Modifier.padding(
                                start = 14.dp,
                                end = 14.dp,
                                top = if (hasRows) 6.dp else 14.dp,
                            )
                        )
                        FlowRow(
                            modifier = Modifier.padding(
                                start = 14.dp,
                                end = 14.dp,
                                top = 8.dp,
                                bottom = 14.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            chips.forEach { (label, attribute) ->
                                CardAttributeChip(
                                    label = label,
                                    testTag = "card_attr_add_${attribute.name.lowercase()}",
                                    onClick = { editing = attribute },
                                )
                            }
                        }
                    }
                }
            }

            when (editing) {
                CardAttribute.Labels -> CardLabelsDialog(
                    availableLabels = availableLabels,
                    selectedLabels = selectedLabels,
                    onToggleLabel = onToggleLabel,
                    onDismiss = { editing = null },
                )
                CardAttribute.Assignees -> CardAssigneesDialog(
                    availableUsers = availableUsers,
                    assignedUsers = assignedUsers,
                    onAssignUser = onAssignUser,
                    onUnassignUser = onUnassignUser,
                    onDismiss = { editing = null },
                )
                CardAttribute.DueDate -> CardDateTimePickerDialog(
                    value = card.duedate,
                    onValueChange = onDueDateChange,
                    onDismiss = { editing = null },
                )
                CardAttribute.StartDate -> CardDateTimePickerDialog(
                    value = card.startdate,
                    onValueChange = onStartDateChange,
                    onDismiss = { editing = null },
                )
                CardAttribute.Color -> CardColorDialog(
                    currentColor = card.color,
                    onColorSelected = onColorChange,
                    onDismiss = { editing = null },
                )
                null -> Unit
            }

            Spacer(modifier = Modifier.height(16.dp))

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

            // Description section
            DescriptionSection(
                description = description,
                onDescriptionChange = onDescriptionChange,
                isArchived = isArchived
            )
        }
    }
}

@Composable
private fun DescriptionSection(
    description: String,
    onDescriptionChange: (String) -> Unit,
    isArchived: Boolean
) {
    // With a plain `remember`, rotating the phone wiped a half-written description (the
    // Activity is recreated, the manifest declares no `configChanges`) and the back guard does
    // not cover rotation: there was no warning and no way to recover it. `rememberSaveable`
    // keeps it in the `Bundle`, which survives recreation.
    var isEditing by rememberSaveable { mutableStateOf(false) }
    // Local state for editing - only sync to server when user saves
    var editingDescription by rememberSaveable(description) { mutableStateOf(description) }

    // Warn before throwing the description away.
    //
    // It is edited in a local buffer, and both the X and the back button used to discard it
    // silently. It is NOT autosaved as in Notes on purpose: a card description is a field with an
    // explicit save button, and saving behind the user's back would be as surprising as losing it.
    val hasUnsavedDescription = isEditing && editingDescription != description
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    // Back does not leave the screen while there is unsaved text: it asks first.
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

    // The header goes INSIDE the panel. Outside, it separated the title from the block it titles,
    // and added another gap to a page that already had plenty.
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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

            if (isEditing && !isArchived) {
                // Markdown toolbar
                MarkdownToolbar(
                    onInsertMarkdown = { markdown ->
                        editingDescription = editingDescription + markdown
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Tapping "Edit" opened the field without focus or keyboard: you had to tap it again, and
                // what was typed before that tap went nowhere.
                val descriptionFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { descriptionFocus.requestFocus() }

                // Edit mode - simple TextField without border
                BasicTextField(
                    value = editingDescription,
                    onValueChange = { editingDescription = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(descriptionFocus)
                        // Own tag and name: the hint text of the `decorationBox` does not reach the accessibility
                        // tree, and a test that fell on "the first EditText" typed the description into the TITLE.
                        .testTag("card_description_input")
                        .semantics { contentDescription = "Description" }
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
                // View mode - rendered Markdown, with clickable task checkboxes.
                if (description.isNotEmpty()) {
                    TaskListMarkdown(
                        content = description,
                        modifier = Modifier.fillMaxWidth(),
                        // Ticking a checkbox saves at once: it is a one-tap gesture, not a text edit, so asking
                        // for "save" afterwards would make no sense.
                        // On an archived card null is passed and they stay as they were: read-only.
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
            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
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

internal fun generateUserColor(username: String): Color {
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
