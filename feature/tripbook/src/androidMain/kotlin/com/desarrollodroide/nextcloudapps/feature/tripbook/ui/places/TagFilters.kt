package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.placeCountText
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.model.tripbook.TAGS_AT_HAND
import com.desarrollodroide.nextcloudapps.model.tripbook.atHand
import com.desarrollodroide.nextcloudapps.model.tripbook.withText
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The tags at hand, and the way to all of them. */
@Composable
internal fun TagFilters(tags: List<PlaceTag>, chosen: Set<String>, onChange: (Set<String>) -> Unit) {
    var isPickerOpen by rememberSaveable { mutableStateOf(false) }
    // The ones there were on opening: touching one does not move it from under the finger.
    var first by remember { mutableStateOf(chosen) }
    val toggle = { tag: PlaceTag -> onChange(if (tag.key in chosen) chosen - tag.key else chosen + tag.key) }
    Column {
        Chips {
            tags.atHand(first).forEach { tag ->
                val spoken = "${tag.name}, ${placeCountText(tag.placeCount)}"
                AppChip(
                    text = "${tag.name} · ${tag.placeCount}",
                    selected = tag.key in chosen,
                    onClick = { toggle(tag) },
                    modifier = Modifier.semantics { contentDescription = spoken }.testTag("tb_filter_tag_${tag.key}")
                )
            }
        }
        if (tags.size > TAGS_AT_HAND) {
            TextButton(onClick = { isPickerOpen = true }, modifier = Modifier.testTag("tb_all_tags")) {
                Text(stringResource(R.string.tripbook_see_all_tags, tags.size))
            }
        }
    }
    if (isPickerOpen) {
        TagPickerSheet(tags, chosen, toggle, onDismiss = {
            isPickerOpen = false
            first = chosen
        })
    }
}

/** All the tags, the most used first, to look for one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagPickerSheet(
    tags: List<PlaceTag>,
    chosen: Set<String>,
    onToggle: (PlaceTag) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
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
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("tb_tag_search")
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
                    val isOn = tag.key in chosen
                    val places = placeCountText(tag.placeCount)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = isOn, role = Role.Checkbox) { onToggle(tag) }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 20.dp)
                            .testTag("tb_tag_${tag.key}")
                    ) {
                        Checkbox(checked = isOn, onCheckedChange = null)
                        Text(tag.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            places,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 52.dp).testTag("tb_tags_done")
            ) { Text(stringResource(UiR.string.common_close)) }
        }
    }
}
