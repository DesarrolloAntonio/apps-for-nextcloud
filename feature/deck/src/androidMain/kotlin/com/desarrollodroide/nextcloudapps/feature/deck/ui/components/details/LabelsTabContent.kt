package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.io.Serializable

/** What can be done with the labels of a board. The colors go in hexadecimal, without the '#'. */
data class LabelActions(
    val onCreate: (title: String, color: String) -> Unit,
    val onUpdate: (labelId: Int, title: String, color: String) -> Unit,
    val onDelete: (labelId: Int) -> Unit
)

/** What is open over the labels. It is saved when the Activity is recreated, so they go by their id. */
private sealed interface LabelDialog : Serializable {
    data object New : LabelDialog
    data class Edit(val labelId: Int) : LabelDialog
    data class Delete(val labelId: Int) : LabelDialog
}

/** The labels of a board. @param canManage without it they are only seen. */
@Composable
fun LabelsTabContent(labels: List<Label>, canManage: Boolean, actions: LabelActions) {
    var dialog by rememberSaveable { mutableStateOf<LabelDialog?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { Introduction(canManage, onCreate = { dialog = LabelDialog.New }) }
        if (labels.isEmpty()) {
            item { NoLabels() }
        } else {
            items(items = labels, key = { it.id }) { label ->
                LabelItem(
                    label = label,
                    canManage = canManage,
                    onEdit = { dialog = LabelDialog.Edit(label.id) },
                    onDelete = { dialog = LabelDialog.Delete(label.id) },
                    modifier = Modifier.animateItem()
                )
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    LabelDialogs(dialog, labels, actions, onDismiss = { dialog = null })
}

@Composable
private fun LabelDialogs(dialog: LabelDialog?, labels: List<Label>, actions: LabelActions, onDismiss: () -> Unit) {
    when (dialog) {
        null -> Unit
        LabelDialog.New -> LabelEditorSheet(
            label = null,
            onDismiss = onDismiss,
            onSave = { title, color ->
                actions.onCreate(title, color)
                onDismiss()
            }
        )
        is LabelDialog.Edit -> labels.find { it.id == dialog.labelId }?.let { label ->
            LabelEditorSheet(
                label = label,
                onDismiss = onDismiss,
                onSave = { title, color ->
                    actions.onUpdate(label.id, title, color)
                    onDismiss()
                }
            )
        }
        is LabelDialog.Delete -> labels.find { it.id == dialog.labelId }?.let { label ->
            ConfirmDeleteDialog(
                title = stringResource(R.string.deck_delete_label),
                text = stringResource(R.string.deck_are_you_sure_you_want_to_delete_this_will, label.title),
                icon = null,
                onDismiss = onDismiss,
                onConfirm = {
                    actions.onDelete(label.id)
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun Introduction(canManage: Boolean, onCreate: () -> Unit) {
    Column {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (canManage) R.string.deck_manage_labels_for_this_board else R.string.deck_labels_for_this_board
            ),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        if (canManage) AddButton(Icons.Outlined.Add, stringResource(R.string.deck_create_label), onCreate)
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** The button at the top of a tab of the board: a new label, another person… */
@Composable
internal fun AddButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text)
    }
}

@Composable
private fun NoLabels() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.LocalOffer,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = muted.copy(alpha = 0.5f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = stringResource(R.string.deck_no_labels_yet), color = muted)
        Text(
            text = stringResource(R.string.deck_create_labels_to_organize_your_cards),
            fontSize = 13.sp,
            color = muted.copy(alpha = 0.7f)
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
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LabelMark(label.color)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label.title,
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                // Not in the color of the label, which can be any and would not always be read: the mark has it.
                color = MaterialTheme.colorScheme.onSurface
            )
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

@Composable
private fun LabelMark(hex: String) {
    val color = ColorUtils.parseColorString(hex)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.LocalOffer,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = color
        )
    }
}

/** For the previews of whatever has labels. */
internal val NoLabelActions = LabelActions(onCreate = { _, _ -> }, onUpdate = { _, _, _ -> }, onDelete = {})

@ThemePreviews
@Composable
private fun LabelsPreview() {
    AppTheme { LabelsTabContent(DeckPreviewData.sampleBoard.labels, canManage = true, NoLabelActions) }
}

@ThemePreviews
@Composable
private fun LabelsEmptyPreview() {
    AppTheme { LabelsTabContent(emptyList(), canManage = false, NoLabelActions) }
}
