package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.SimpleColorPicker
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The colors offered for a board, without the '#'. The first one is the blue of Nextcloud. */
internal val presetColors = listOf(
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

private const val COLORS_PER_ROW = 5

@Composable
fun CreateBoardDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, color: String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(presetColors.first()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.deck_create_new_board),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.deck_board_name)) },
                        placeholder = { Text(stringResource(R.string.deck_enter_board_name)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    ColorSection(color, onColorChange = { color = it })
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = { onCreate(title.trim(), color) }, enabled = title.isNotBlank()) {
                            Text(stringResource(UiR.string.common_create))
                        }
                    }
                }
            }
        }
    }
}

/** One of the [presetColors] or, with the picker, any other. */
@Composable
private fun ColorSection(color: String, onColorChange: (String) -> Unit) {
    var isPickerOpen by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.deck_board_color),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
        }
        TextButton(onClick = { isPickerOpen = !isPickerOpen }) {
            Text(
                text = stringResource(if (isPickerOpen) R.string.deck_presets else R.string.deck_custom),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    AnimatedContent(
        targetState = isPickerOpen,
        transitionSpec = {
            // The picker comes from below, and the presets from above.
            val direction = if (targetState) 1 else -1
            slideInVertically { height -> height * direction } + fadeIn() togetherWith
                slideOutVertically { height -> -height * direction } + fadeOut()
        }
    ) { showsPicker ->
        if (showsPicker) {
            SimpleColorPicker(currentColor = color, onColorSelected = onColorChange, modifier = Modifier.fillMaxWidth())
        } else {
            PresetColors(color, onColorChange)
        }
    }
}

@Composable
private fun PresetColors(selected: String, onSelect: (String) -> Unit) {
    Column(modifier = Modifier.selectableGroup()) {
        presetColors.chunked(COLORS_PER_ROW).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { color ->
                    ColorCircle(color, isSelected = color == selected, onClick = { onSelect(color) })
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ColorCircle(color: String, isSelected: Boolean, onClick: () -> Unit) {
    val name = stringResource(ColorUtils.nameOf(color))
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(ColorUtils.parseColorString(color))
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                },
                shape = CircleShape
            )
    )
}

@ThemePreviews
@Composable
private fun CreateBoardDialogPreview() {
    AppTheme { CreateBoardDialog(onDismiss = {}, onCreate = { _, _ -> }) }
}
