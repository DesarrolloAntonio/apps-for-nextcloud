package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.SimpleColorPicker
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun CreateBoardDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var selectedColor by rememberSaveable { mutableStateOf("0082c9") } // Without the # symbol
    var showAdvancedPicker by rememberSaveable { mutableStateOf(false) }
    
    val presetColors = listOf(
        "0082c9", // Nextcloud Blue
        "38ce3c", // Green
        "ff6347", // Red
        "ffa500", // Orange
        "9b59b6", // Purple
        "f39c12", // Yellow
        "1abc9c", // Teal
        "e91e63", // Pink
        "795548", // Brown
        "607d8b", // Blue Grey
    )
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        // The `Box` is what makes the inner scroll useful: it takes the window MINUS the keyboard, so the `Card`
        // cannot grow past that and its scroll reaches the end.
        //
        // With only `imePadding`, which just adds padding, the `Card` would be measured against the WHOLE window and
        // overflow at the bottom: the keyboard would hide the *Cancel*/*Create* buttons, and the scroll could not
        // reach them.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
        Card(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Title
                Text(
                    text = stringResource(R.string.deck_create_new_board),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(20.dp))
                
                // Board name input
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.deck_board_name)) },
                    placeholder = { Text(stringResource(R.string.deck_enter_board_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                
                Spacer(modifier = Modifier.height(20.dp))
                
                // Color section
                Column {
                    // Section header with toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.deck_board_color),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        
                        // Toggle button for advanced picker
                        TextButton(
                            onClick = { showAdvancedPicker = !showAdvancedPicker }
                        ) {
                            Text(
                                text = stringResource(
                                    if (showAdvancedPicker) R.string.deck_presets else R.string.deck_custom
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Animated content transition
                    AnimatedContent(
                        targetState = showAdvancedPicker,
                        transitionSpec = {
                            if (targetState) {
                                slideInVertically { height -> height } + fadeIn() togetherWith
                                slideOutVertically { height -> -height } + fadeOut()
                            } else {
                                slideInVertically { height -> -height } + fadeIn() togetherWith
                                slideOutVertically { height -> height } + fadeOut()
                            }
                        }
                    ) { showPicker ->
                        if (showPicker) {
                            // Advanced color picker
                            SimpleColorPicker(
                                currentColor = selectedColor,
                                onColorSelected = { selectedColor = it },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            // Preset colors grid
                            Column {
                                val rows = presetColors.chunked(5)
                                rows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        row.forEach { color ->
                                            ColorCircle(
                                                color = color,
                                                isSelected = selectedColor == color,
                                                onClick = { selectedColor = color }
                                            )
                                        }
                                        // Fill empty spaces
                                        repeat(5 - row.size) {
                                            Spacer(modifier = Modifier.size(40.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(UiR.string.common_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { 
                            onCreate(title.trim(), selectedColor)
                        },
                        enabled = title.trim().isNotBlank()
                    ) {
                        Text(stringResource(UiR.string.common_create))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ColorCircle(
    color: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(ColorUtils.parseColorString(color))
            .clickable { onClick() }
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        shape = CircleShape
                    )
                }
            )
    )
}