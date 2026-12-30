package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.UserAvatar
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.avatarRing
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.NoCardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.previewCard
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeActionsLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeChip
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributePanel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownSection
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The description while it is being written. */
data class DescriptionEditing(
    /** What is being typed, or null if it is not being edited. */
    val draft: String?,
    val hasChanges: Boolean,
    val onDraftChange: (String) -> Unit,
    val onEdit: () -> Unit,
    val onSave: () -> Unit,
    /** It asks first if something would be lost. */
    val onCancel: () -> Unit
)

/** What a card can have besides its title and its description. Also what has its editor open. */
private enum class CardAttribute(@param:StringRes val addLabel: Int) {
    Labels(R.string.deck_add_labels),
    Assignees(R.string.deck_add_assignee),
    DueDate(R.string.deck_add_due_date),
    StartDate(R.string.deck_add_start_date),
    Color(R.string.deck_add_color)
}

/** The ones that take a row of the panel. The labels are already shown in the header. */
private val Card.filledAttributes: Set<CardAttribute>
    get() = setOfNotNull(
        CardAttribute.Assignees.takeIf { !assignedUsers.isNullOrEmpty() },
        CardAttribute.DueDate.takeIf { !duedate.isNullOrBlank() },
        CardAttribute.StartDate.takeIf { !startdate.isNullOrBlank() },
        CardAttribute.Color.takeIf { !color.isNullOrBlank() }
    )

/**
 * The attributes of a card and its description.
 *
 * @param header what goes above, inside the scroll of this tab.
 */
@Composable
fun DetailsTabContent(
    state: CardDetailsState,
    actions: CardActions,
    editing: DescriptionEditing,
    scrollState: ScrollState = rememberScrollState(),
    header: @Composable () -> Unit = {}
) {
    // Saveable, so that turning the device does not close the editor.
    var openEditor by rememberSaveable { mutableStateOf<CardAttribute?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
    ) {
        header()

        // The tab content has margins; the header does NOT, it goes edge to edge (its colour reaches
        // the screen borders).
        Column(modifier = Modifier.padding(16.dp)) {
            CardAttributes(state, onEdit = { openEditor = it })
            Spacer(modifier = Modifier.height(16.dp))
            if (state.card.archived) {
                ArchivedNotice()
                if (state.canEdit) UnarchiveButton(onClick = { actions.onUnarchive(state.card) })
            }
            MarkdownSection(
                title = stringResource(UiR.string.common_description),
                content = state.description,
                draft = editing.draft,
                onDraftChange = editing.onDraftChange,
                onEdit = editing.onEdit,
                onSave = editing.onSave,
                onCancel = editing.onCancel,
                placeholder = stringResource(R.string.deck_add_a_description_supports_markdown),
                emptyText = stringResource(
                    if (state.isEditable) R.string.deck_tap_edit_to_add_a_description else R.string.deck_no_description
                ),
                readOnly = !state.isEditable,
                // The whole text, with the task ticked.
                onToggleTask = { actions.onDescriptionChange(state.card, it) },
                inputTestTag = "card_description_input"
            )
        }
    }
    openEditor?.let { AttributeEditor(it, state, actions, onDismiss = { openEditor = null }) }
}

/**
 * ALL the attributes in ONE panel. **What is empty does not take a row**: it goes down to the pile of chips at the end.
 */
@Composable
private fun CardAttributes(state: CardDetailsState, onEdit: (CardAttribute) -> Unit) {
    val card = state.card
    val filled = card.filledAttributes
    val missing = if (state.isEditable) CardAttribute.entries - filled else emptyList()
    if (filled.isEmpty() && missing.isEmpty()) return

    // Null if it cannot be changed, and then the row has no pencil.
    val editorOf = { attribute: CardAttribute -> { onEdit(attribute) }.takeIf { state.isEditable } }
    AttributePanel {
        if (CardAttribute.Assignees in filled) {
            AttributeRow(
                icon = Icons.Outlined.Group,
                label = stringResource(R.string.deck_assigned_to),
                testTag = "card_attr_assignees",
                restShape = ExpressiveShape.Cookie,
                pressShape = ExpressiveShape.Clover,
                onEdit = editorOf(CardAttribute.Assignees),
            ) { AssigneesValue(card.assignedUsers.orEmpty()) }
        }
        if (CardAttribute.DueDate in filled) {
            AttributeRow(
                icon = Icons.Outlined.Event,
                label = stringResource(R.string.deck_due),
                testTag = "card_attr_due",
                restShape = ExpressiveShape.Clover,
                pressShape = ExpressiveShape.Squircle,
                onEdit = editorOf(CardAttribute.DueDate),
            ) { CardDateValue(card.duedate.orEmpty()) }
        }
        if (CardAttribute.StartDate in filled) {
            AttributeRow(
                icon = Icons.Outlined.Schedule,
                label = stringResource(R.string.deck_start),
                testTag = "card_attr_start",
                restShape = ExpressiveShape.Sunny,
                pressShape = ExpressiveShape.Cookie,
                onEdit = editorOf(CardAttribute.StartDate),
            ) { CardDateValue(card.startdate.orEmpty()) }
        }
        if (CardAttribute.Color in filled) {
            AttributeRow(
                icon = Icons.Outlined.Palette,
                label = stringResource(R.string.deck_color),
                testTag = "card_attr_color",
                restShape = ExpressiveShape.Burst,
                pressShape = ExpressiveShape.Clover,
                onEdit = editorOf(CardAttribute.Color),
            ) { ColorValue(card.color.orEmpty()) }
        }
        if (missing.isNotEmpty()) MissingAttributes(missing, isFirst = filled.isEmpty(), onAdd = onEdit)
    }
}

/** "ADD TO CARD" presents the buttons under the rows as what the card does NOT have yet. */
@Composable
private fun MissingAttributes(attributes: List<CardAttribute>, isFirst: Boolean, onAdd: (CardAttribute) -> Unit) {
    AttributeActionsLabel(
        text = stringResource(R.string.deck_add_to_card_upper),
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = if (isFirst) 14.dp else 6.dp)
    )
    FlowRow(
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attributes.forEach { attribute ->
            AttributeChip(
                label = stringResource(attribute.addLabel),
                testTag = "card_attr_add_${attribute.name.lowercase()}",
                onClick = { onAdd(attribute) },
            )
        }
    }
}

@Composable
private fun AttributeEditor(
    attribute: CardAttribute,
    state: CardDetailsState,
    actions: CardActions,
    onDismiss: () -> Unit
) {
    val card = state.card
    when (attribute) {
        CardAttribute.Labels -> CardLabelsDialog(
            availableLabels = state.availableLabels,
            selectedLabels = card.labels.orEmpty(),
            onToggleLabel = { actions.onToggleLabel(card, it) },
            onDismiss = onDismiss,
        )
        CardAttribute.Assignees -> CardAssigneesDialog(
            availableUsers = state.availableUsers,
            assignedUsers = card.assignedUsers.orEmpty(),
            onToggleUser = { actions.onToggleAssignee(card, it) },
            onDismiss = onDismiss,
        )
        CardAttribute.DueDate -> CardDateTimePickerDialog(
            value = card.duedate,
            onValueChange = { actions.onDueDateChange(card, it) },
            onDismiss = onDismiss,
        )
        CardAttribute.StartDate -> CardDateTimePickerDialog(
            value = card.startdate,
            onValueChange = { actions.onStartDateChange(card, it) },
            onDismiss = onDismiss,
        )
        CardAttribute.Color -> CardColorDialog(
            currentColor = card.color,
            onColorSelected = { actions.onColorChange(card, it) },
            onDismiss = onDismiss,
        )
    }
}

/**
 * The assignees as a row value: overlapping avatars with the names after them. Removing someone
 * is done in the dialog, so the chips here have no X.
 */
@Composable
private fun AssigneesValue(assignedUsers: List<AssignedUser>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The overlap is in the spacing and not in a per-avatar `offset`, which does not move the text: compensating
        // it with a padding goes negative from three assignees on, and Compose throws "Padding must be non-negative".
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            assignedUsers.take(3).forEach { assigned ->
                UserAvatar(
                    uid = assigned.participant.uid,
                    name = assigned.participant.displayname,
                    size = 22.dp,
                    fontSize = 11.sp,
                    modifier = Modifier.avatarRing(MaterialTheme.colorScheme.surfaceContainerLow, 2.dp)
                )
            }
        }
        Text(
            text = assignedUsers.joinToString(", ") { it.participant.displayname ?: it.participant.uid },
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ColorValue(hex: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(ColorUtils.parseColorString(hex))
        )
        Text(
            text = stringResource(ColorUtils.nameOf(hex)),
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ArchivedNotice() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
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
}

@Composable
private fun UnarchiveButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Icon(imageVector = Icons.Outlined.Unarchive, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.deck_unarchive_card))
    }
}

@Composable
private fun TabPreview(state: CardDetailsState) {
    AppTheme {
        DetailsTabContent(
            state = state,
            actions = NoCardActions,
            editing = DescriptionEditing(
                draft = null,
                hasChanges = false,
                onDraftChange = {},
                onEdit = {},
                onSave = {},
                onCancel = {}
            )
        )
    }
}

@ThemePreviews
@Composable
private fun DetailsPreview() = TabPreview(previewCard.copy(card = previewCard.card.copy(color = "FF7A66")))

@ThemePreviews
@Composable
private fun DetailsEmptyPreview() =
    TabPreview(previewCard.copy(card = DeckPreviewData.sampleCardSimple, description = ""))
