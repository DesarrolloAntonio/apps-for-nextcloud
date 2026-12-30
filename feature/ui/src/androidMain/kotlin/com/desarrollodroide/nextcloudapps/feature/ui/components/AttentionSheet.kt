package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * The changes that could not go up on their own. Nothing is lost while they wait here.
 *
 * Each one is a [ConflictChoice], when there are two versions to choose from, or an [AttentionProblem].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> AttentionSheet(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    onDismiss: () -> Unit,
    content: @Composable (T) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .exposeTestTags()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            item {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.common_changes_need_you_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(items, key = key) { item ->
                content(item)
                HorizontalDivider(Modifier.padding(top = 16.dp))
            }
        }
    }
}

/**
 * A change that cannot go up as it is: what happened, what can be done and a way to let it go.
 *
 * @param text what happened.
 * @param detail what the user had written.
 * @param actionText null if the only thing left is to let it go.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttentionProblem(
    title: String,
    text: String,
    isAnswering: Boolean,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    error: String? = null,
    actionText: String? = null,
    onAction: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!detail.isNullOrEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium)
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (actionText != null) Button(onClick = onAction, enabled = !isAnswering) { Text(actionText) }
            TextButton(onClick = onDiscard, enabled = !isAnswering) {
                Text(stringResource(R.string.common_discard_my_change), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
