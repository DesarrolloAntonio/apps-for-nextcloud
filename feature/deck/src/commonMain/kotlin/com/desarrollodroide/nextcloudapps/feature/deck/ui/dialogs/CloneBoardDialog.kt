package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class CloneBoardOptions(
    val cloneCards: Boolean = true,
    val cloneAssignments: Boolean = true,
    val cloneLabels: Boolean = true,
    val cloneDueDates: Boolean = true,
    val includeArchivedCards: Boolean = false,
    val moveAllCardsToFirstStack: Boolean = false
) {
    // Compatibility properties for API mapping
    val moveCardsToTop: Boolean get() = moveAllCardsToFirstStack
    val archiveCards: Boolean get() = includeArchivedCards
    // Note: cloneDescriptions is not supported by the API, 
    // descriptions are always cloned when cloneCards is true
    val cloneDescriptions: Boolean get() = cloneCards
}

@Composable
fun CloneBoardDialog(
    boardTitle: String,
    onDismiss: () -> Unit,
    onClone: (CloneBoardOptions) -> Unit
) {
    var options by remember { mutableStateOf(CloneBoardOptions()) }
    var showAdvancedOptions by remember { mutableStateOf(false) }
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Clone $boardTitle",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                // Online-only notice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudQueue,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Requires internet connection",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloneOption(
                        label = "Clone cards",
                        subtitle = "Include all cards with their descriptions",
                        checked = options.cloneCards,
                        onCheckedChange = { 
                            options = options.copy(cloneCards = it)
                            if (!it) {
                                options = options.copy(
                                    cloneAssignments = false,
                                    cloneLabels = false,
                                    cloneDueDates = false,
                                    includeArchivedCards = false,
                                    moveAllCardsToFirstStack = false
                                )
                            }
                        }
                    )
                    
                    CloneOption(
                        label = "Clone user assignments",
                        checked = options.cloneAssignments,
                        enabled = options.cloneCards,
                        onCheckedChange = { 
                            options = options.copy(cloneAssignments = it)
                        }
                    )
                    
                    CloneOption(
                        label = "Clone labels",
                        checked = options.cloneLabels,
                        enabled = options.cloneCards,
                        onCheckedChange = { 
                            options = options.copy(cloneLabels = it)
                        }
                    )
                    
                    CloneOption(
                        label = "Clone due dates",
                        checked = options.cloneDueDates,
                        enabled = options.cloneCards,
                        onCheckedChange = { 
                            options = options.copy(cloneDueDates = it)
                        }
                    )
                }
                
                if (options.cloneCards) {
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    TextButton(
                        onClick = { showAdvancedOptions = !showAdvancedOptions },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (showAdvancedOptions) "▼ Advanced options" else "▶ Advanced options",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp
                        )
                    }
                    
                    AnimatedVisibility(
                        visible = showAdvancedOptions,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CloneOption(
                                label = "Move all cards to first stack",
                                subtitle = "All cards will be placed in the leftmost stack",
                                checked = options.moveAllCardsToFirstStack,
                                onCheckedChange = { 
                                    options = options.copy(moveAllCardsToFirstStack = it)
                                }
                            )
                            
                            CloneOption(
                                label = "Include archived cards",
                                subtitle = "Restore archived cards as active in the clone",
                                checked = options.includeArchivedCards,
                                onCheckedChange = { 
                                    options = options.copy(includeArchivedCards = it)
                                }
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = "Cancel",
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    
                    Button(
                        onClick = { onClone(options) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            text = "Clone",
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloneOption(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (enabled) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(vertical = 8.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                }
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    }
                )
            }
        }
        
        Checkbox(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledCheckedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                disabledUncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            )
        )
    }
}
