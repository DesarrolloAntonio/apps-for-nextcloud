package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be chosen to see only some cards of a board. */
data class BoardFilterActions(
    val onToggleTag: (Label) -> Unit,
    val onToggleUser: (Owner) -> Unit,
    val onStatusChange: (CardFilterStatus) -> Unit,
    val onDueDateChange: (DueDateFilter) -> Unit,
    val onClear: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterPanel(state: BoardUiState, actions: BoardFilterActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        FilterPanelContent(state, actions, onDismiss)
    }
}

@Composable
private fun FilterPanelContent(state: BoardUiState, actions: BoardFilterActions, onDismiss: () -> Unit) {
    // From the whole board, not from what the filters let through: the ones left out could not be added.
    val labels = remember(state.allStacks) { state.allStacks.labelsInUse }
    val people = remember(state.allStacks) { state.allStacks.peopleInUse }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Header(state.activeFiltersCount)
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            if (labels.isNotEmpty()) {
                LabelsSection(labels, selected = state.filterByTags, onToggle = actions.onToggleTag)
                Spacer(modifier = Modifier.height(24.dp))
            }
            if (people.isNotEmpty()) {
                PeopleSection(people, selected = state.filterByUsers, onToggle = actions.onToggleUser)
                Spacer(modifier = Modifier.height(24.dp))
            }
            StatusSection(selected = state.filterByStatus, onSelect = actions.onStatusChange)
            Spacer(modifier = Modifier.height(24.dp))
            DueDateSection(selected = state.filterByDueDate, onSelect = actions.onDueDateChange)
        }
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        Spacer(modifier = Modifier.height(16.dp))
        Buttons(onClear = actions.onClear, onApply = onDismiss)
    }
}

/** The labels that some card has, each one once. */
internal val List<Stack>.labelsInUse: List<Label>
    get() = flatMap { it.cards }.flatMap { it.labels.orEmpty() }.distinctBy { it.id }

/** Whoever has some card assigned, each one once. */
internal val List<Stack>.peopleInUse: List<Owner>
    get() = flatMap { it.cards }.flatMap { it.assignedUsers.orEmpty() }.map { it.participant }.distinctBy { it.uid }

@Composable
private fun Header(activeCount: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.deck_filters),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        if (activeCount > 0) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = pluralStringResource(R.plurals.deck_active_filters, activeCount, activeCount),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LabelsSection(labels: List<Label>, selected: Set<Label>, onToggle: (Label) -> Unit) {
    FilterSection(
        title = stringResource(UiR.string.common_tags),
        icon = Icons.AutoMirrored.Outlined.Label,
        iconColor = Color(0xFF9C27B0),
        spacing = 4.dp
    ) {
        labels.forEach { label ->
            CheckableRow(name = label.title, isSelected = label in selected, onToggle = { onToggle(label) }) {
                val shape = RoundedCornerShape(4.dp)
                val edge = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(shape)
                        .background(ColorUtils.parseColorString(label.color))
                        .border(width = 1.dp, color = edge, shape = shape)
                )
            }
        }
    }
}

@Composable
private fun PeopleSection(people: List<Owner>, selected: Set<Owner>, onToggle: (Owner) -> Unit) {
    FilterSection(
        title = stringResource(R.string.deck_assigned_users),
        icon = Icons.Outlined.Person,
        iconColor = Color(0xFF2196F3),
        spacing = 4.dp
    ) {
        people.forEach { person ->
            CheckableRow(
                name = person.displayname ?: person.uid,
                isSelected = person in selected,
                onToggle = { onToggle(person) }
            ) { UserAvatar(person.uid, person.displayname, size = 28.dp, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun StatusSection(selected: CardFilterStatus, onSelect: (CardFilterStatus) -> Unit) {
    FilterSection(
        title = stringResource(R.string.deck_status),
        icon = Icons.Outlined.CheckCircle,
        iconColor = Color(0xFF4CAF50),
        spacing = 8.dp
    ) {
        CardFilterStatus.entries.forEach { status ->
            ChoiceChip(stringResource(status.label), isSelected = status == selected, onClick = { onSelect(status) })
        }
    }
}

@get:StringRes
private val CardFilterStatus.label: Int
    get() = when (this) {
        CardFilterStatus.ALL -> R.string.deck_filter_all
        CardFilterStatus.ACTIVE -> R.string.deck_active
        CardFilterStatus.COMPLETED -> R.string.deck_completed
        CardFilterStatus.ARCHIVED -> R.string.deck_filter_archived
    }

/** In the order they are drawn, from the most urgent. */
private val dueDateChoices = listOf(
    DueDateFilter.ALL to R.string.deck_all_dates,
    DueDateFilter.OVERDUE to R.string.deck_overdue,
    DueDateFilter.TODAY to UiR.string.common_today,
    DueDateFilter.WEEK to R.string.deck_this_week,
    DueDateFilter.MONTH to R.string.deck_this_month,
    DueDateFilter.NO_DUE_DATE to R.string.deck_no_due_date
)

@Composable
private fun DueDateSection(selected: DueDateFilter, onSelect: (DueDateFilter) -> Unit) {
    FilterSection(
        title = stringResource(R.string.deck_due_date_title_case),
        icon = Icons.Outlined.CalendarToday,
        iconColor = Color(0xFFFF9800),
        spacing = 8.dp
    ) {
        dueDateChoices.forEach { (filter, label) ->
            ChoiceChip(
                label = stringResource(label),
                isSelected = filter == selected,
                onClick = { onSelect(filter) },
                accent = if (filter == DueDateFilter.OVERDUE) MaterialTheme.colorScheme.error else null
            )
        }
    }
}

/** @param spacing between the options. */
@Composable
private fun FilterSection(
    title: String,
    icon: ImageVector,
    iconColor: Color,
    spacing: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(iconColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = iconColor)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

/** An option of the ones that can be ticked together. @param picture what goes before its [name]. */
@Composable
private fun CheckableRow(
    name: String,
    isSelected: Boolean,
    onToggle: () -> Unit,
    picture: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else Color.Transparent
            )
            // On the row and not on the box: they would be two stops for the same thing, and the one of the box is read
            // without its name.
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = null,
            // The room that it has by itself when it can be tapped.
            modifier = Modifier.minimumInteractiveComponentSize(),
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(12.dp))
        picture()
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** An option of the ones that exclude each other. @param accent its color while it is chosen, or null for the usual. */
@Composable
private fun ChoiceChip(label: String, isSelected: Boolean, onClick: () -> Unit, accent: Color? = null) {
    val color = accent.takeIf { isSelected }
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(text = label, fontSize = 14.sp) },
        modifier = Modifier.fillMaxWidth(),
        leadingIcon = if (isSelected) {
            {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null,
        shape = RoundedCornerShape(12.dp),
        colors = if (color != null) {
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = color.copy(alpha = 0.15f),
                selectedLabelColor = color,
                selectedLeadingIconColor = color
            )
        } else {
            FilterChipDefaults.filterChipColors()
        },
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = isSelected,
            borderColor = (color ?: MaterialTheme.colorScheme.outline).copy(alpha = 0.3f)
        )
    )
}

@Composable
private fun Buttons(onClear: () -> Unit, onApply: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = onClear,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
        ) {
            Icon(imageVector = Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.deck_clear_all))
        }
        Button(
            onClick = onApply,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(imageVector = Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(UiR.string.common_apply))
        }
    }
}

/** For the previews of whatever has filters. */
internal val NoBoardFilterActions = BoardFilterActions(
    onToggleTag = {},
    onToggleUser = {},
    onStatusChange = {},
    onDueDateChange = {},
    onClear = {}
)

@Composable
private fun ContentPreview(state: BoardUiState) {
    AppTheme { Surface { FilterPanelContent(state, NoBoardFilterActions, onDismiss = {}) } }
}

@ThemePreviews
@Composable
private fun FilterPanelPreview() = ContentPreview(
    BoardUiState(
        allStacks = DeckPreviewData.stacks,
        filterByTags = setOf(DeckPreviewData.sampleLabel1),
        filterByDueDate = DueDateFilter.OVERDUE,
        activeFiltersCount = 2
    )
)

/** Nobody has been assigned to anything and there are no labels: only the filters that are always there. */
@ThemePreviews
@Composable
private fun FilterPanelWithoutLabelsPreview() = ContentPreview(BoardUiState())
