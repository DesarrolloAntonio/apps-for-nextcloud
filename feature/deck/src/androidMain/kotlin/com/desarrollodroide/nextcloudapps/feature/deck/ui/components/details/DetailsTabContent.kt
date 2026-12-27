package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeActionsLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeChip
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributePanel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownSection
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.ui.R as UiR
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
                AttributePanel {
                    if (assignedUsers.isNotEmpty()) {
                        AttributeRow(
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
                        AttributeRow(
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
                        AttributeRow(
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
                        AttributeRow(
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
                        AttributeActionsLabel(
                            text = stringResource(R.string.deck_add_to_card_upper),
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
                                AttributeChip(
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
            MarkdownSection(
                title = stringResource(UiR.string.common_description),
                content = description,
                draft = descriptionDraft,
                onDraftChange = onDescriptionDraftChange,
                onEdit = onEditDescription,
                onSave = onSaveDescription,
                onCancel = onCancelDescription,
                placeholder = stringResource(R.string.deck_add_a_description_supports_markdown),
                emptyText = stringResource(
                    if (editable) R.string.deck_tap_edit_to_add_a_description else R.string.deck_no_description
                ),
                readOnly = !editable,
                onToggleTask = onToggleTask,
                inputTestTag = "card_description_input"
            )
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
