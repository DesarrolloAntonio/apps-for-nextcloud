package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils

/**
 * Deck's standard card/label palette (hex without '#'), matching the web app's swatches.
 * Reused for per-card colour (Deck 1.18.0+).
 */
val cardColorPalette = listOf(
    "31CC7C", // Green
    "317CCC", // Blue
    "FF7A66", // Red/Coral
    "F1DB50", // Yellow
    "7C31CC", // Purple
    "CC317C", // Pink
    "31CCC7", // Cyan
    "CC7C31", // Orange
    "808080", // Gray
    "000000"  // Black
)

/**
 * A "Colour" section for the card detail's Details tab: a row of predefined swatches.
 * Tapping a swatch calls [onColorSelected] with the hex (without '#'). Clearing a colour
 * is not yet exposed (see repository preserve-on-update guard).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardColorSection(
    currentColor: String?,
    onColorSelected: (String) -> Unit,
    isReadOnly: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Palette,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Color",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                cardColorPalette.forEach { hex ->
                    CardColorSwatch(
                        colorHex = hex,
                        isSelected = currentColor?.equals(hex, ignoreCase = true) == true,
                        enabled = !isReadOnly,
                        onClick = { onColorSelected(hex) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CardColorSwatch(
    colorHex: String,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val color = ColorUtils.parseColorString(colorHex)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.3f),
                shape = CircleShape
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
    )
}
