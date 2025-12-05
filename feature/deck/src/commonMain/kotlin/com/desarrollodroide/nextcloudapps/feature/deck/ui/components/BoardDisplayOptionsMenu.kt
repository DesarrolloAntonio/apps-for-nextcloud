package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun BoardDisplayOptionsMenu(
    showArchivedCards: Boolean,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    hasActiveFilters: Boolean,
    onToggleArchivedCards: () -> Unit,
    onToggleCompactMode: () -> Unit,
    onToggleCardCoverImages: () -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    
    Box(modifier = modifier) {
        IconButton(onClick = { expanded = true }) {
            if (hasActiveFilters) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FilterList,
                        contentDescription = "View options",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "View options",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        
        MaterialTheme(
            shapes = MaterialTheme.shapes.copy(
                extraSmall = RoundedCornerShape(16.dp)
            )
        ) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .widthIn(min = 280.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                ViewMenuContent(
                    showArchivedCards = showArchivedCards,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    hasActiveFilters = hasActiveFilters,
                    onToggleArchivedCards = onToggleArchivedCards,
                    onToggleCompactMode = onToggleCompactMode,
                    onToggleCardCoverImages = onToggleCardCoverImages,
                    onOpenFilters = {
                        onOpenFilters()
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ViewMenuContent(
    showArchivedCards: Boolean,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    hasActiveFilters: Boolean,
    onToggleArchivedCards: () -> Unit,
    onToggleCompactMode: () -> Unit,
    onToggleCardCoverImages: () -> Unit,
    onOpenFilters: () -> Unit
) {
    // Filters option
    ViewMenuItem(
        text = "Filters",
        icon = Icons.Outlined.FilterList,
        iconBackgroundColor = MaterialTheme.colorScheme.primary,
        onClick = onOpenFilters,
        trailing = {
            if (hasActiveFilters) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "Active",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    )
    
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    )
    
    // Show archived cards
    ViewMenuItem(
        text = "Show archived cards",
        icon = Icons.Outlined.Archive,
        iconBackgroundColor = Color(0xFFFF9800),
        onClick = onToggleArchivedCards,
        trailing = {
            Switch(
                checked = showArchivedCards,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFFFF9800),
                    checkedTrackColor = Color(0xFFFF9800).copy(alpha = 0.5f)
                )
            )
        }
    )
    
    // Compact mode
    ViewMenuItem(
        text = "Compact mode",
        icon = Icons.Outlined.ViewCompact,
        iconBackgroundColor = Color(0xFF2196F3),
        onClick = onToggleCompactMode,
        trailing = {
            Switch(
                checked = isCompactMode,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF2196F3),
                    checkedTrackColor = Color(0xFF2196F3).copy(alpha = 0.5f)
                )
            )
        }
    )
    
    // Show card cover images
    ViewMenuItem(
        text = "Show cover images",
        icon = Icons.Outlined.Image,
        iconBackgroundColor = Color(0xFF4CAF50),
        onClick = onToggleCardCoverImages,
        trailing = {
            Switch(
                checked = showCardCoverImages,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF4CAF50),
                    checkedTrackColor = Color(0xFF4CAF50).copy(alpha = 0.5f)
                )
            )
        }
    )
    
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun ViewMenuItem(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBackgroundColor: Color,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    DropdownMenuItem(
        text = { 
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(16.dp))
                trailing?.invoke()
            }
        },
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBackgroundColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconBackgroundColor
                )
            }
        },
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Preview
@Composable
fun ViewMenuContentPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                ViewMenuContent(
                    showArchivedCards = false,
                    isCompactMode = true,
                    showCardCoverImages = true,
                    hasActiveFilters = true,
                    onToggleArchivedCards = {},
                    onToggleCompactMode = {},
                    onToggleCardCoverImages = {},
                    onOpenFilters = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun ViewMenuContentNoFiltersPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                ViewMenuContent(
                    showArchivedCards = true,
                    isCompactMode = false,
                    showCardCoverImages = false,
                    hasActiveFilters = false,
                    onToggleArchivedCards = {},
                    onToggleCompactMode = {},
                    onToggleCardCoverImages = {},
                    onOpenFilters = {}
                )
            }
        }
    }
}
