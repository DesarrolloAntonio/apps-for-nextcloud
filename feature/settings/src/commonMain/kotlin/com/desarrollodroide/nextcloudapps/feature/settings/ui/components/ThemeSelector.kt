package com.desarrollodroide.nextcloudapps.feature.settings.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * Represents a theme color palette with primary, secondary, and tertiary colors
 */
data class ThemeColor(
    val name: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color
)

/**
 * Predefined theme colors available in the app
 */
val ThemeColors = listOf(
    ThemeColor("Rose", Color(0xFFE91E63), Color(0xFFF48FB1), Color(0xFFCE93D8)),
    ThemeColor("Crimson", Color(0xFFF44336), Color(0xFFEF9A9A), Color(0xFFFFAB91)),
    ThemeColor("Orange", Color(0xFFFF9800), Color(0xFFFFCC80), Color(0xFFFFF59D)),
    ThemeColor("Emerald", Color(0xFF4CAF50), Color(0xFFA5D6A7), Color(0xFF80CBC4)),
    ThemeColor("Ocean", Color(0xFF2196F3), Color(0xFF90CAF9), Color(0xFF80DEEA)),
    ThemeColor("Indigo", Color(0xFF3F51B5), Color(0xFF9FA8DA), Color(0xFFB39DDB)),
    ThemeColor("Violet", Color(0xFF9C27B0), Color(0xFFCE93D8), Color(0xFFF48FB1)),
    ThemeColor("Mocha", Color(0xFF795548), Color(0xFFBCAAA4), Color(0xFFD7CCC8)),
    ThemeColor("Slate", Color(0xFF607D8B), Color(0xFFB0BEC5), Color(0xFFCFD8DC)),
)

/**
 * A grid selector for choosing theme colors.
 *
 * @param dynamicColorsActive cuando el usuario tiene "Wallpaper Colors" activado, la paleta elegida
 *   NO está en uso — el esquema sale del fondo de pantalla. En ese caso ningún color se marca como
 *   seleccionado (ver AND-730).
 */
@Composable
fun ThemeSelector(
    currentSeedColor: Int?,
    onColorSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dynamicColorsActive: Boolean = false
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Grid of 3 columns
        ThemeColors.chunked(3).forEach { rowColors ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowColors.forEach { themeColor ->
                    val colorInt = themeColor.primary.toArgb()
                    val isSelected = !dynamicColorsActive && currentSeedColor == colorInt

                    ColorPaletteButton(
                        themeColor = themeColor,
                        isSelected = isSelected,
                        onClick = { onColorSelected(colorInt) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // Fill empty spaces if row is not complete
                repeat(3 - rowColors.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ColorPaletteButton(
    themeColor: ThemeColor,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.5.dp else 1.dp,
        animationSpec = tween(200),
        label = "border"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isSelected)
            MaterialTheme.colorScheme.primary
        else
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        animationSpec = tween(200),
        label = "borderColor"
    )

    val cornerRadius = 12.dp
    val innerCornerRadius = 8.dp

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(cornerRadius))
            .border(
                width = borderWidth,
                color = borderColor,
                shape = RoundedCornerShape(cornerRadius)
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        // Color container with rounded corners
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(innerCornerRadius))
        ) {
            // Primary on top (takes more space)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.5f)
                    .background(themeColor.primary)
            )
            // Bottom row with secondary and tertiary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(themeColor.secondary)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(themeColor.tertiary)
                )
            }
        }

        // Check indicator
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = themeColor.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
