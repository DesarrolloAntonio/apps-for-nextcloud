package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.applyMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownToolbar
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import com.mikepenz.markdown.m3.Markdown
import kotlin.math.abs

/** Which attribute has its editor open; `null`, none. */
private enum class CardAttribute { Labels, Assignees, DueDate, StartDate, Color }

/** The name of the Deck palette colour, so the user is not shown a hex. */
@Composable
private fun cardColorName(hex: String): String = stringResource(when (hex.uppercase()) {
    "31CC7C" -> R.string.deck_color_green
    "317CCC" -> R.string.deck_color_blue
    "FF7A66" -> R.string.deck_color_coral
    "F1DB50" -> R.string.deck_color_yellow
    "7C31CC" -> R.string.deck_color_purple
    "CC317C" -> R.string.deck_color_pink
    "31CCC7" -> R.string.deck_color_cyan
    "CC7C31" -> R.string.deck_color_orange
    "808080" -> R.string.deck_color_gray
    "000000" -> R.string.deck_color_black
    else -> R.string.deck_color_custom
})

/**
 * The assignees as a row value: overlapping avatars with the names after them. Removing someone
 * is done in the dialog, so the chips here have no X.
 */
@Composable
private fun AssigneesValue(assignedUsers: List<AssignedUser>) {
    val names = assignedUsers.map { it.participant.displayname ?: it.participant.uid }

    Row(verticalAlignment = Alignment.CenterVertically) {
        // The overlap is in the spacing and not in a per-avatar `offset`, which does not move the text: compensating
        // it with a padding goes negative from three assignees on, and Compose throws "Padding must be non-negative".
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
    /** What is being typed in the description, or null if it is not being edited. */
    descriptionDraft: String?,
    onDescriptionDraftChange: (String) -> Unit,
    onEditDescription: () -> Unit,
    onSaveDescription: () -> Unit,
    onCancelDescription: () -> Unit,
    /** A task of the description was ticked: the whole text with its new state. */
    onToggleTask: (String) -> Unit,
    /** The board is shared without permission to edit. */
    readOnly: Boolean = false,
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
            // ALL the attributes in ONE panel. **What is empty does not take a row**: it goes down to the pile of
            // chips at the end.
            val due = card.duedate?.takeIf { it.isNotBlank() }
            val start = card.startdate?.takeIf { it.isNotBlank() }
            val colorHex = card.color?.takeIf { it.isNotBlank() }
            val editable = !isArchived && !readOnly

            // The labels are shown in the header, so they get NO row here: only the chip that opens their dialog.
            val chips = buildList<Pair<String, CardAttribute>> {
                if (editable) add(stringResource(R.string.deck_add_labels) to CardAttribute.Labels)
                if (editable && assignedUsers.isEmpty()) add(
                    stringResource(R.string.deck_add_assignee) to CardAttribute.Assignees
                )
                if (editable && due == null) add(stringResource(R.string.deck_add_due_date) to CardAttribute.DueDate)
                if (editable && start == null) add(
                    stringResource(R.string.deck_add_start_date) to CardAttribute.StartDate
                )
                if (editable && colorHex == null) add(stringResource(R.string.deck_add_color) to CardAttribute.Color)
            }
            val hasRows = assignedUsers.isNotEmpty() || due != null || start != null || colorHex != null

            if (hasRows || chips.isNotEmpty()) {
                CardAttributesPanel {
                    if (assignedUsers.isNotEmpty()) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Group,
                            label = stringResource(R.string.deck_assigned_to),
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
                            label = stringResource(R.string.deck_due),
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
                            label = stringResource(R.string.deck_start),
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
                            label = stringResource(R.string.deck_color),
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
                        // "ADD TO CARD" presents the buttons under the rows as what the card does NOT have yet.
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
                            text = stringResource(R.string.deck_this_card_is_archived),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    }
                }

                if (!readOnly) OutlinedButton(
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
                    Text(stringResource(R.string.deck_unarchive_card))
                }
            }

            // Description section
            DescriptionSection(
                description = description,
                draft = descriptionDraft,
                onDraftChange = onDescriptionDraftChange,
                onEdit = onEditDescription,
                onSave = onSaveDescription,
                onCancel = onCancelDescription,
                onToggleTask = onToggleTask,
                readOnly = isArchived || readOnly
            )
        }
    }
}

@Composable
private fun DescriptionSection(
    description: String,
    draft: String?,
    onDraftChange: (String) -> Unit,
    onEdit: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onToggleTask: (String) -> Unit,
    readOnly: Boolean
) {
    // The header goes INSIDE the panel. Outside, it would separate the title from the block it titles.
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
                        text = stringResource(UiR.string.common_description),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                if (!readOnly) {
                    Row {
                        if (draft != null) {
                            IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(UiR.string.common_cancel),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(
                            onClick = if (draft != null) onSave else onEdit,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (draft != null) Icons.Outlined.Check else Icons.Outlined.Edit,
                                contentDescription = stringResource(
                                    if (draft != null) UiR.string.common_save else UiR.string.common_edit
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (draft != null && !readOnly) {
                // Not a `String`: the toolbar writes where the cursor is.
                var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue(draft))
                }
                val setField: (TextFieldValue) -> Unit = {
                    field = it
                    onDraftChange(it.text)
                }
                MarkdownToolbar(onAction = { setField(applyMarkdown(field, it)) })

                Spacer(modifier = Modifier.height(8.dp))

                // Without this, "Edit" opens the field without focus or keyboard, and you have to tap it again.
                val descriptionFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { descriptionFocus.requestFocus() }

                // Edit mode - simple TextField without border
                val fieldName = stringResource(UiR.string.common_description)
                BasicTextField(
                    value = field,
                    onValueChange = setField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(descriptionFocus)
                        // Own tag and name: the hint text of the `decorationBox` does not reach the accessibility
                        // tree, and a test looking for "the first EditText" would type the description into the
                        // TITLE.
                        .testTag("card_description_input")
                        .semantics { contentDescription = fieldName }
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
                            if (draft.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.deck_add_a_description_supports_markdown),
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
                        onToggleTask = if (readOnly) null else onToggleTask
                    )
                } else {
                    Text(
                        text = stringResource(
                            if (readOnly) R.string.deck_no_description else R.string.deck_tap_edit_to_add_a_description
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        fontSize = 14.sp
                    )
                }
            }
        }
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
