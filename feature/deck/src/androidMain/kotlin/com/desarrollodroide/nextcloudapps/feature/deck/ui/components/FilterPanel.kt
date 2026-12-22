package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterPanel(
    isVisible: Boolean,
    availableTags: List<Label>,
    availableUsers: List<Owner>,
    selectedTags: Set<Label>,
    selectedUsers: Set<Owner>,
    statusFilter: CardFilterStatus,
    dueDateFilter: DueDateFilter,
    onToggleTag: (Label) -> Unit,
    onToggleUser: (Owner) -> Unit,
    onStatusFilterChange: (CardFilterStatus) -> Unit,
    onDueDateFilterChange: (DueDateFilter) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isVisible) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true
            ),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = modifier
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                // Title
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
                        fontWeight = FontWeight.Bold
                    )
                    
                    // Active filters count
                    val activeFiltersCount = selectedTags.size + selectedUsers.size +
                            (if (statusFilter != CardFilterStatus.ALL) 1 else 0) +
                            (if (dueDateFilter != DueDateFilter.ALL) 1 else 0)
                    
                    if (activeFiltersCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.deck_active_filters,
                                    activeFiltersCount,
                                    activeFiltersCount
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                
                // Scrollable content
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Filter by Tags
                    if (availableTags.isNotEmpty()) {
                        FilterSection(
                            title = stringResource(UiR.string.common_tags),
                            icon = Icons.AutoMirrored.Outlined.Label,
                            iconColor = Color(0xFF9C27B0)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                availableTags.forEach { label ->
                                    TagFilterItem(
                                        label = label,
                                        isSelected = selectedTags.contains(label),
                                        onToggle = { onToggleTag(label) }
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                    
                    // Filter by Users
                    if (availableUsers.isNotEmpty()) {
                        FilterSection(
                            title = stringResource(R.string.deck_assigned_users),
                            icon = Icons.Outlined.Person,
                            iconColor = Color(0xFF2196F3)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                availableUsers.forEach { user ->
                                    UserFilterItem(
                                        user = user,
                                        isSelected = selectedUsers.contains(user),
                                        onToggle = { onToggleUser(user) }
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                    
                    // Filter by Status
                    FilterSection(
                        title = stringResource(R.string.deck_status),
                        icon = Icons.Outlined.CheckCircle,
                        iconColor = Color(0xFF4CAF50)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusFilterChip(
                                label = stringResource(R.string.deck_filter_all),
                                isSelected = statusFilter == CardFilterStatus.ALL,
                                onClick = { onStatusFilterChange(CardFilterStatus.ALL) }
                            )
                            StatusFilterChip(
                                label = stringResource(R.string.deck_active),
                                isSelected = statusFilter == CardFilterStatus.ACTIVE,
                                onClick = { onStatusFilterChange(CardFilterStatus.ACTIVE) }
                            )
                            StatusFilterChip(
                                label = stringResource(R.string.deck_completed),
                                isSelected = statusFilter == CardFilterStatus.COMPLETED,
                                onClick = { onStatusFilterChange(CardFilterStatus.COMPLETED) }
                            )
                            StatusFilterChip(
                                label = stringResource(R.string.deck_filter_archived),
                                isSelected = statusFilter == CardFilterStatus.ARCHIVED,
                                onClick = { onStatusFilterChange(CardFilterStatus.ARCHIVED) }
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    // Filter by Due Date
                    FilterSection(
                        title = stringResource(R.string.deck_due_date_title_case),
                        icon = Icons.Outlined.CalendarToday,
                        iconColor = Color(0xFFFF9800)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DueDateFilterChip(
                                label = stringResource(R.string.deck_all_dates),
                                isSelected = dueDateFilter == DueDateFilter.ALL,
                                onClick = { onDueDateFilterChange(DueDateFilter.ALL) }
                            )
                            DueDateFilterChip(
                                label = stringResource(R.string.deck_overdue),
                                isSelected = dueDateFilter == DueDateFilter.OVERDUE,
                                onClick = { onDueDateFilterChange(DueDateFilter.OVERDUE) },
                                color = MaterialTheme.colorScheme.error
                            )
                            DueDateFilterChip(
                                label = stringResource(UiR.string.common_today),
                                isSelected = dueDateFilter == DueDateFilter.TODAY,
                                onClick = { onDueDateFilterChange(DueDateFilter.TODAY) }
                            )
                            DueDateFilterChip(
                                label = stringResource(R.string.deck_this_week),
                                isSelected = dueDateFilter == DueDateFilter.WEEK,
                                onClick = { onDueDateFilterChange(DueDateFilter.WEEK) }
                            )
                            DueDateFilterChip(
                                label = stringResource(R.string.deck_this_month),
                                isSelected = dueDateFilter == DueDateFilter.MONTH,
                                onClick = { onDueDateFilterChange(DueDateFilter.MONTH) }
                            )
                            DueDateFilterChip(
                                label = stringResource(R.string.deck_no_due_date),
                                isSelected = dueDateFilter == DueDateFilter.NO_DUE_DATE,
                                onClick = { onDueDateFilterChange(DueDateFilter.NO_DUE_DATE) }
                            )
                        }
                    }
                }
                
                // Bottom actions
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onClearFilters,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Clear,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.deck_clear_all))
                    }
                    
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(UiR.string.common_apply))
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(iconColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = iconColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        content()
    }
}

@Composable
private fun TagFilterItem(
    label: Label,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onToggle() },
        color = if (isSelected) 
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) 
        else 
            Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary
                )
            )
            
            Spacer(modifier = Modifier.width(12.dp))
            
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ColorUtils.parseColorString(label.color))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    )
            )
            
            Spacer(modifier = Modifier.width(12.dp))
            
            Text(
                text = label.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun UserFilterItem(
    user: Owner,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onToggle() },
        color = if (isSelected) 
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) 
        else 
            Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary
                )
            )
            
            Spacer(modifier = Modifier.width(12.dp))
            
            UserAvatar(
                owner = user,
                size = 28.dp
            )
            
            Spacer(modifier = Modifier.width(12.dp))
            
            Text(
                text = user.displayname ?: user.uid,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatusFilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 14.sp
            )
        },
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
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = isSelected,
            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        )
    )
}

@Composable
private fun DueDateFilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.primary
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 14.sp
            )
        },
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
        colors = if (label == stringResource(R.string.deck_overdue) && isSelected) {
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
            borderColor = if (label == stringResource(R.string.deck_overdue) && isSelected) 
                color.copy(alpha = 0.3f) 
            else 
                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        )
    )
}

@Preview
@Composable
fun FilterPanelPreview() {
    MaterialTheme {
        FilterPanel(
            isVisible = true,
            availableTags = emptyList(),
            availableUsers = emptyList(),
            selectedTags = emptySet(),
            selectedUsers = emptySet(),
            statusFilter = CardFilterStatus.ALL,
            dueDateFilter = DueDateFilter.ALL,
            onToggleTag = {},
            onToggleUser = {},
            onStatusFilterChange = {},
            onDueDateFilterChange = {},
            onClearFilters = {},
            onDismiss = {}
        )
    }
}
