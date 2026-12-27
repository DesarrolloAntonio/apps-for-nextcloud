package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.ui.R as UiR

// What the dialogs to create a bookmark and to edit it have in common.

@Composable
internal fun BookmarkForm(fields: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Height cap: without it the column grows and pushes the buttons off screen when the keyboard
            // appears.
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = fields
    )
}

@Composable
internal fun BookmarkTitleField(value: String, onValueChange: (String) -> Unit, testTag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.bookmarks_title)) },
        placeholder = { Text(stringResource(R.string.bookmarks_bookmark_title)) },
        modifier = Modifier.fillMaxWidth().testTag(testTag),
        singleLine = true
    )
}

@Composable
internal fun BookmarkDescriptionField(value: String, onValueChange: (String) -> Unit, testTag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(UiR.string.common_description)) },
        placeholder = { Text(stringResource(R.string.bookmarks_optional_description)) },
        modifier = Modifier.fillMaxWidth().testTag(testTag),
        minLines = 2,
        maxLines = 3
    )
}

/**
 * The tags, separated by commas, and under the field how they are going to be.
 *
 * @param known see [parseTags].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookmarkTagsField(
    value: String,
    onValueChange: (String) -> Unit,
    known: List<String>,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(UiR.string.common_tags)) },
        placeholder = { Text(stringResource(R.string.bookmarks_separate_with_commas)) },
        supportingText = { Text(stringResource(R.string.bookmarks_e_g_work_important_reading)) },
        modifier = Modifier.fillMaxWidth().testTag(testTag),
        singleLine = true
    )
    if (value.isNotEmpty()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            parseTags(value, known).forEach { TagChip(it) }
        }
    }
}
