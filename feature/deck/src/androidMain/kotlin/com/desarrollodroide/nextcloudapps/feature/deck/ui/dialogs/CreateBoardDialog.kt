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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.SimpleColorPicker
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils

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
        // El `Box` es lo que hace que el scroll de dentro sirva para algo. `imePadding` sólo añade
        // relleno: la `Card` se seguía midiendo contra la ventana ENTERA y luego se salía por
        // abajo, así que con el teclado abierto el selector de color se cortaba y los botones
        // *Cancel*/*Create* desaparecían —y el `verticalScroll` de la `Column` no los alcanzaba,
        // porque nada limitaba el alto— (medido en el emulador el 2026-09-03).
        //
        // Con el `Box` ocupando la ventana MENOS el teclado, la `Card` no puede pasar de ahí y el
        // scroll de dentro llega al final.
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
                    text = "Create New Board",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(20.dp))
                
                // Board name input
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Board Name") },
                    placeholder = { Text("Enter board name") },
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
                                text = "Board Color",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        
                        // Toggle button for advanced picker
                        TextButton(
                            onClick = { showAdvancedPicker = !showAdvancedPicker }
                        ) {
                            Text(
                                text = if (showAdvancedPicker) "Presets" else "Custom",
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
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { 
                            onCreate(title.trim(), selectedColor)
                        },
                        enabled = title.trim().isNotBlank()
                    ) {
                        Text("Create")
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