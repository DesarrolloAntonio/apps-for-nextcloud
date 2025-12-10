package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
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
    onToggleLabel: (Label) -> Unit,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit
) {
    var isLabelSelectorExpanded by remember { mutableStateOf(false) }
    var isUserSelectorExpanded by remember { mutableStateOf(false) }
    val selectedLabels = card.labels ?: emptyList()
    val assignedUsers = card.assignedUsers ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Labels section
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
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
                        .clickable { isLabelSelectorExpanded = !isLabelSelectorExpanded }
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

                    // Expand/collapse icon
                    if (unselectedLabels.isNotEmpty()) {
                        Icon(
                            imageVector = if (isLabelSelectorExpanded)
                                Icons.Outlined.KeyboardArrowUp
                            else
                                Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (isLabelSelectorExpanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                                showRemoveIcon = true,
                                onClick = { onToggleLabel(label) }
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
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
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
                        .clickable { isUserSelectorExpanded = !isUserSelectorExpanded }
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

                    // Expand/collapse icon
                    if (unassignedUsers.isNotEmpty()) {
                        Icon(
                            imageVector = if (isUserSelectorExpanded)
                                Icons.Outlined.KeyboardArrowUp
                            else
                                Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (isUserSelectorExpanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                                showRemoveIcon = true,
                                onClick = { onUnassignUser(assignedUser.participant.uid) }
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
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = { /* TODO: Set due date */ }) {
                    Text("+ Add due date")
                }
            }
        }

        // Mark as done button
        OutlinedButton(
            onClick = onMarkAsDone,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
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

        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

        // Description section
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Description",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp),
                    placeholder = { Text("Add a description...") },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )
            }
        }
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
