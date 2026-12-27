package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CATEGORY_COLORS
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CATEGORY_ICONS
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryMark
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.placeCountText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.styleOf
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.tooLong
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.NameDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun CollectionHeader(
    collection: PlaceCollection,
    count: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth().padding(start = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(collection.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                collection.description?.takeIf { it.isNotBlank() } ?: placeCountText(count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { isMenuOpen = true }, modifier = Modifier.testTag("tb_collection_menu")) {
                Icon(Icons.Filled.MoreVert, stringResource(UiR.string.common_more_options))
            }
            AppDropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                AppDropdownMenuItem(
                    text = stringResource(UiR.string.common_rename),
                    icon = Icons.Filled.Edit,
                    accent = AppMenuAccent.Blue,
                    onClick = {
                        isMenuOpen = false
                        onEdit()
                    }
                )
                AppDropdownMenuItem(
                    text = stringResource(UiR.string.common_delete),
                    icon = Icons.Filled.Delete,
                    isDestructive = true,
                    onClick = {
                        isMenuOpen = false
                        onDelete()
                    }
                )
            }
        }
    }
}

/** For a new one, [collection] has no id. */
@Composable
fun CollectionDialog(
    collection: PlaceCollection,
    onDismiss: () -> Unit,
    /** What is written and what it started from. */
    onSave: (collection: PlaceCollection, before: PlaceCollection) -> Unit,
) {
    val before = remember { collection }
    val isNew = collection.id.isEmpty()
    NameDialog(
        title = stringResource(if (isNew) R.string.tripbook_new_collection else R.string.tripbook_rename_collection),
        icon = Icons.Filled.CreateNewFolder,
        label = stringResource(R.string.tripbook_name),
        emptyError = stringResource(UiR.string.message_collection_name_required),
        confirmText = stringResource(if (isNew) UiR.string.common_create else UiR.string.common_save),
        initialName = collection.name,
        inputTestTag = "tb_collection_name",
        confirmTestTag = "tb_collection_save",
        onDismiss = onDismiss,
        onConfirm = { name -> onSave(before.copy(name = name), before) }
    )
}

@Composable
fun DeleteCollectionDialog(collection: PlaceCollection, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    ConfirmDeleteDialog(
        title = stringResource(R.string.tripbook_delete_collection_title, collection.name),
        text = stringResource(R.string.tripbook_delete_collection_text),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        confirmTestTag = "tb_collection_delete"
    )

/** The name, the icon and the colour of a category of the user's. For a new one, [category] has no id. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    category: PlaceCategory,
    onDismiss: () -> Unit,
    /** What is written and what it started from. */
    onSave: (category: PlaceCategory, before: PlaceCategory) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val before = remember { category }
    val isNew = category.id.isEmpty()
    var name by rememberSaveable { mutableStateOf(category.name) }
    var icon by rememberSaveable { mutableStateOf(category.icon.ifEmpty { CATEGORY_ICONS.keys.first() }) }
    var color by rememberSaveable { mutableStateOf(category.color.ifEmpty { CATEGORY_COLORS.keys.first() }) }
    val iconText = stringResource(R.string.tripbook_icon)
    val colorText = stringResource(R.string.tripbook_color)

    AlertDialog(
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = { CategoryMark(styleOf(PlaceCategory(icon = icon, color = color)), size = 56.dp) },
        title = {
            Text(stringResource(if (isNew) R.string.tripbook_new_category else R.string.tripbook_edit_category))
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.tripbook_name)) },
                    supportingText = tooLong(name, TripbookLimits.SHORT_NAME),
                    isError = name.length > TripbookLimits.SHORT_NAME,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tb_category_name")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CATEGORY_COLORS.keys.forEachIndexed { index, option ->
                        Choice(color == option, "$colorText ${index + 1}", onClick = { color = option }) {
                            CategoryMark(styleOf(PlaceCategory(icon = icon, color = option)), size = 36.dp)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CATEGORY_ICONS.entries.forEachIndexed { index, (option, vector) ->
                        Choice(icon == option, "$iconText ${index + 1}", onClick = { icon = option }) {
                            Icon(vector, contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            stringResource(R.string.tripbook_delete_category),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(before.copy(name = name.trim(), icon = icon, color = color), before) },
                enabled = name.isNotBlank() && name.length <= TripbookLimits.SHORT_NAME,
                modifier = Modifier.testTag("tb_category_save")
            ) { Text(stringResource(if (isNew) UiR.string.common_create else UiR.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}

@Composable
private fun Choice(selected: Boolean, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
    ) { content() }
}
