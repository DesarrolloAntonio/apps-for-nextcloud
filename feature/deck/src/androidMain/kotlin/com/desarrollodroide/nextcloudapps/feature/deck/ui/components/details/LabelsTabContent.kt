@file:OptIn(ExperimentalMaterial3Api::class)

package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.ui.R as UiR

private val predefinedColors = listOf(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelsTabContent(
    labels: List<Label>,
    canManage: Boolean,
    onCreateLabel: (title: String, color: String) -> Unit,
    onUpdateLabel: (labelId: Int, title: String, color: String) -> Unit,
    onDeleteLabel: (labelId: Int) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingLabel by remember { mutableStateOf<Label?>(null) }
    var showDeleteConfirmation by remember { mutableStateOf<Label?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(
                    if (canManage) R.string.deck_manage_labels_for_this_board else R.string.deck_labels_for_this_board
                ),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (canManage) {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.deck_create_label))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (labels.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalOffer,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.deck_no_labels_yet),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.deck_create_labels_to_organize_your_cards),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        } else {
            items(
                items = labels,
                key = { it.id }
            ) { label ->
                LabelItem(
                    label = label,
                    canManage = canManage,
                    onEdit = { editingLabel = label },
                    onDelete = { showDeleteConfirmation = label },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Create Label Dialog
    if (showCreateDialog) {
        LabelEditorSheet(
            label = null,
            onDismiss = { showCreateDialog = false },
            onSave = { title, color ->
                onCreateLabel(title, color)
                showCreateDialog = false
            }
        )
    }

    // Edit Label Dialog
    editingLabel?.let { label ->
        LabelEditorSheet(
            label = label,
            onDismiss = { editingLabel = null },
            onSave = { title, color ->
                onUpdateLabel(label.id, title, color)
                editingLabel = null
            }
        )
    }

    // Delete Confirmation Dialog
    showDeleteConfirmation?.let { label ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = null },
            title = { Text(stringResource(R.string.deck_delete_label)) },
            text = {
                Text(stringResource(R.string.deck_are_you_sure_you_want_to_delete_this_will, label.title))
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = null }) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteLabel(label.id)
                        showDeleteConfirmation = null
                    }
                ) {
                    Text(stringResource(UiR.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

@Composable
private fun LabelItem(
    label: Label,
    canManage: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val labelColor = ColorUtils.parseColorString(label.color)
    val textColor = ColorUtils.darkenColor(labelColor, 0.4f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Color indicator
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(labelColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocalOffer,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = labelColor
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Label title
            Text(
                text = label.title,
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            )

            // Actions - only show if user can manage
            if (canManage) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(UiR.string.common_edit),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(UiR.string.common_delete),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelEditorSheet(
    label: Label?,
    onDismiss: () -> Unit,
    onSave: (title: String, color: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(label?.title ?: "") }
    var selectedColor by remember { mutableStateOf(label?.color ?: predefinedColors.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
        ) {
            Text(
                text = stringResource(if (label == null) R.string.deck_create_label else R.string.deck_edit_label),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            // Title input
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                label = { Text(stringResource(R.string.deck_label_name)) },
                placeholder = { Text(stringResource(R.string.deck_enter_label_name)) },
                singleLine = true
            )

            // Color selection
            Text(
                text = stringResource(R.string.deck_color),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                // TODO: Replace with a proper color picker instead of a fixed list of colors.
                predefinedColors.forEach { colorHex ->
                    ColorOption(
                        colorHex = colorHex,
                        isSelected = selectedColor.equals(colorHex, ignoreCase = true),
                        onClick = { selectedColor = colorHex }
                    )
                }
            }

            // Preview
            Text(
                text = stringResource(UiR.string.common_preview),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            val previewColor = ColorUtils.parseColorString(selectedColor)
            val previewTextColor = ColorUtils.darkenColor(previewColor, 0.4f)

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(previewColor.copy(alpha = 0.2f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = title.ifEmpty { stringResource(R.string.deck_label_preview) },
                    color = previewTextColor,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Save button
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title.trim(), selectedColor)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = title.isNotBlank()
            ) {
                Text(stringResource(if (label == null) UiR.string.common_create else UiR.string.common_save))
            }
        }
    }
}

@Composable
private fun ColorOption(
    colorHex: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val color = ColorUtils.parseColorString(colorHex)

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (isSelected) {
                    Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                } else {
                    Modifier.border(1.dp, Color.Gray.copy(alpha = 0.3f), CircleShape)
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = stringResource(UiR.string.common_selected),
                tint = if (colorHex == "000000") Color.White else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
