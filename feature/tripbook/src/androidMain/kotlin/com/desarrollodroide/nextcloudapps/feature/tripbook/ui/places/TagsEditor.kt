package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.placeCountText
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.model.tripbook.tagKey
import com.desarrollodroide.nextcloudapps.model.tripbook.withText
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** All the tags, to change the name of one, make two into one or take it away from every place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsEditorSheet(
    tags: List<PlaceTag>,
    onRename: (PlaceTag, String) -> Unit,
    onRemove: (PlaceTag) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var editedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var removedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = remember(tags, query) { tags.withText(query) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.exposeTestTags().fillMaxHeight(0.9f)) {
            Text(
                stringResource(UiR.string.common_tags),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            AppSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.tripbook_search_tags),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            if (shown.isEmpty()) {
                Text(
                    stringResource(R.string.tripbook_nothing_matches),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            }
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.key }) { tag ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { editedKey = tag.key }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 20.dp)
                            .testTag("tb_edit_tag_${tag.key}")
                    ) {
                        Text(tag.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            placeCountText(tag.placeCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            Icons.Filled.Edit,
                            stringResource(R.string.tripbook_rename_tag),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 52.dp)) {
                Text(stringResource(UiR.string.common_close))
            }
        }
    }
    tags.firstOrNull { it.key == editedKey }?.let { tag ->
        TagDialog(
            tag, tags,
            onRename = {
                editedKey = null
                onRename(tag, it)
            },
            onRemove = {
                editedKey = null
                removedKey = tag.key
            },
            onDismiss = { editedKey = null }
        )
    }
    tags.firstOrNull { it.key == removedKey }?.let { tag ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.tripbook_remove_tag_title, tag.name),
            text = stringResource(R.string.tripbook_remove_tag_text),
            confirmText = stringResource(R.string.tripbook_remove_tag),
            confirmTestTag = "tb_tag_remove_confirm",
            onDismiss = { removedKey = null },
            onConfirm = {
                removedKey = null
                onRemove(tag)
            }
        )
    }
}

@Composable
private fun TagDialog(
    tag: PlaceTag,
    all: List<PlaceTag>,
    onRename: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(tag.key) { mutableStateOf(tag.name) }
    // With the name of another one there is no way back: it is said before.
    val joined = all.firstOrNull { it.key != tag.key && it.key == name.tagKey() }
    AlertDialog(
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tripbook_rename_tag)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.tripbook_name)) },
                    singleLine = true,
                    supportingText = joined?.let { { Text(stringResource(R.string.tripbook_tag_joins, it.name)) } },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tb_tag_name")
                )
                TextButton(onClick = onRemove, modifier = Modifier.testTag("tb_tag_remove")) {
                    Text(stringResource(R.string.tripbook_remove_tag), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRename(name.trim()) },
                enabled = name.isNotBlank() && name.trim() != tag.name,
                modifier = Modifier.testTag("tb_tag_save")
            ) { Text(stringResource(UiR.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}
