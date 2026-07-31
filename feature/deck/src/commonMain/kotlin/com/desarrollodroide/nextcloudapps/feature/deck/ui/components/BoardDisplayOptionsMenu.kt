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
    onToggleArchivedCards: () -> Unit,
    onToggleCompactMode: () -> Unit,
    onToggleCardCoverImages: () -> Unit,
    onReorderStacks: () -> Unit = {},
    /** AND-754: recargar el tablero contra el servidor. Null = sin acción de refresco. */
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        FilledIconButton(
            onClick = { expanded = true },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "View options"
            )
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
                    onToggleArchivedCards = onToggleArchivedCards,
                    onToggleCompactMode = onToggleCompactMode,
                    onToggleCardCoverImages = onToggleCardCoverImages,
                    onReorderStacks = {
                        expanded = false
                        onReorderStacks()
                    },
                    onRefresh = onRefresh?.let {
                        {
                            expanded = false
                            it()
                        }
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
    onToggleArchivedCards: () -> Unit,
    onToggleCompactMode: () -> Unit,
    onToggleCardCoverImages: () -> Unit,
    onReorderStacks: () -> Unit = {},
    onRefresh: (() -> Unit)? = null
) {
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

    HorizontalDivider(
        modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )

    // Reorder lists
    ViewMenuItem(
        text = "Reorder lists",
        icon = Icons.Outlined.SwapVert,
        iconBackgroundColor = Color(0xFF9C27B0),
        onClick = onReorderStacks
    )

    // AND-754: recargar contra el servidor. Aquí y no como pull-to-refresh porque el gesto
    // vertical ya lo tienen las columnas del kanban y el drag & drop de tarjetas.
    onRefresh?.let { refresh ->
        ViewMenuItem(
            text = "Refresh board",
            icon = Icons.Outlined.Refresh,
            iconBackgroundColor = Color(0xFF00897B),
            onClick = refresh
        )
    }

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
                    onToggleArchivedCards = {},
                    onToggleCompactMode = {},
                    onToggleCardCoverImages = {}
                )
            }
        }
    }
}
