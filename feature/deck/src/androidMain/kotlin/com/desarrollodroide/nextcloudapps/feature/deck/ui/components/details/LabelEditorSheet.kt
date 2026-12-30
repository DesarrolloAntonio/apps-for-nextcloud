package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The name and the color of a label. @param label null for a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelEditorSheet(label: Label?, onDismiss: () -> Unit, onSave: (title: String, color: String) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LabelEditor(label, onSave)
    }
}

@Composable
private fun LabelEditor(label: Label?, onSave: (title: String, color: String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(label?.title.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(label?.color ?: cardColorPalette.first()) }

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
            modifier = Modifier.padding(bottom = 24.dp).semantics { heading() }
        )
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
        EditorSection(stringResource(R.string.deck_color)) {
            LabelColors(selected = color, onSelect = { color = it })
        }
        EditorSection(stringResource(UiR.string.common_preview)) {
            LabelPreview(title.ifEmpty { stringResource(R.string.deck_label_preview) }, color)
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = { onSave(title.trim(), color) },
            modifier = Modifier.fillMaxWidth(),
            enabled = title.isNotBlank()
        ) {
            Text(stringResource(if (label == null) UiR.string.common_create else UiR.string.common_save))
        }
    }
}

@Composable
private fun EditorSection(name: String, content: @Composable () -> Unit) {
    Text(
        text = name,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(bottom = 12.dp)
    )
    content()
}

@Composable
private fun LabelColors(selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(bottom = 24.dp)
    ) {
        cardColorPalette.forEach { hex ->
            ColorOption(hex, isSelected = selected.equals(hex, ignoreCase = true), onClick = { onSelect(hex) })
        }
    }
}

@Composable
private fun LabelPreview(title: String, color: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ColorUtils.parseColorString(color).copy(alpha = 0.2f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ColorOption(hex: String, isSelected: Boolean, onClick: () -> Unit) {
    val name = stringResource(ColorUtils.nameOf(hex))
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(ColorUtils.parseColorString(hex))
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.3f),
                shape = CircleShape
            )
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@ThemePreviews
@Composable
private fun LabelEditorPreview() {
    AppTheme { Surface { LabelEditor(DeckPreviewData.sampleLabel2, onSave = { _, _ -> }) } }
}
