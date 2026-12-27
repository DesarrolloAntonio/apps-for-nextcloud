package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConflictChoice
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConflictOption
import com.desarrollodroide.nextcloudapps.feature.ui.components.InfoBanner
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionField
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookThing
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Leads to [AttentionSheet], from the top of the lists. */
@Composable
fun AttentionBanner(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) = InfoBanner(
    text = pluralStringResource(R.plurals.tripbook_changes_need_you, count, count),
    icon = Icons.Filled.SyncProblem,
    actionText = stringResource(R.string.tripbook_see_them),
    onAction = onClick,
    modifier = modifier.testTag("tb_attention")
)

/** The changes that could not go up on their own. Nothing is lost while they wait here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttentionSheet(
    state: TripbookUiState,
    onAnswer: (TripbookAttention, AttentionAnswer) -> Unit,
    onDismiss: () -> Unit,
) {
    // The error is the one of the last that was tried, not of all.
    var triedRef by rememberSaveable { mutableStateOf<Long?>(null) }
    val count = state.attention.size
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
                Text(
                    pluralStringResource(R.plurals.tripbook_changes_need_you, count, count),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.tripbook_changes_need_you_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.attention, key = { it.ref }) { item ->
                val answer = { answer: AttentionAnswer ->
                    triedRef = item.ref
                    onAnswer(item, answer)
                }
                val isAnswering = state.answeringRef == item.ref
                val error = state.answerError?.takeIf { triedRef == item.ref && !isAnswering }?.asString()
                if (item.kind == AttentionKind.CONFLICT) {
                    ConflictChoice(
                        title = item.title(),
                        mine = item.fields.text { it.mine },
                        server = item.fields.text { it.server },
                        isResolving = isAnswering,
                        error = error,
                        canKeepBoth = item.canKeepBoth,
                        onResolve = { option ->
                            answer(
                                when (option) {
                                    ConflictOption.MINE -> AttentionAnswer.MINE
                                    ConflictOption.SERVER -> AttentionAnswer.SERVER
                                    ConflictOption.BOTH -> AttentionAnswer.BOTH
                                }
                            )
                        },
                        modifier = Modifier.testTag("tb_attention_${item.ref}")
                    )
                } else {
                    Problem(item, isAnswering, error, answer)
                }
                HorizontalDivider(Modifier.padding(top = 16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Problem(
    item: TripbookAttention,
    isAnswering: Boolean,
    error: String?,
    onAnswer: (AttentionAnswer) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("tb_attention_${item.ref}")) {
        Text(item.title(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(
                when (item.kind) {
                    AttentionKind.DELETED_ELSEWHERE -> R.string.tripbook_attention_deleted
                    AttentionKind.REFUSED -> R.string.tripbook_attention_refused
                    else -> R.string.tripbook_attention_stuck
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.fields.isNotEmpty()) {
            Text(item.fields.text { it.mine }, style = MaterialTheme.typography.bodyMedium)
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isDeleted = item.kind == AttentionKind.DELETED_ELSEWHERE
            Button(
                onClick = { onAnswer(if (isDeleted) AttentionAnswer.CREATE_AGAIN else AttentionAnswer.RETRY) },
                enabled = !isAnswering
            ) {
                Text(stringResource(if (isDeleted) R.string.tripbook_create_again else UiR.string.common_try_again))
            }
            TextButton(onClick = { onAnswer(AttentionAnswer.DISCARD) }, enabled = !isAnswering) {
                Text(stringResource(R.string.tripbook_discard_my_change), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TripbookAttention.title(): String =
    name.ifBlank { stringResource(if (thing == TripbookThing.STOP) R.string.tripbook_stop else R.string.tripbook_no_name) }

/** The text on its own when there is only one. With several, each one after the name of its field. */
@Composable
private fun List<AttentionField>.text(value: (AttentionField) -> String): String {
    val single = singleOrNull()
    if (single != null && single.day == null) return value(single)
    return map { field ->
        val name = field.day?.let(::dateText) ?: fieldName(field.field)?.let { stringResource(it) } ?: field.field
        "$name: ${value(field)}"
    }.joinToString("\n")
}

@StringRes
private fun fieldName(field: String): Int? = when (field) {
    "name" -> R.string.tripbook_name
    "description", "note", "notes", "dayNotes" -> R.string.tripbook_notes
    "caption" -> R.string.tripbook_caption
    "locationText", "latitude", "longitude" -> R.string.tripbook_location
    "category" -> R.string.tripbook_category
    "status" -> R.string.tripbook_status
    "rating" -> R.string.tripbook_rating
    "link", "sourceUrl" -> R.string.tripbook_link
    "tags" -> UiR.string.common_tags
    "startDate" -> R.string.tripbook_starts
    "endDate" -> R.string.tripbook_ends
    "date" -> R.string.tripbook_date
    else -> null
}

@ThemePreviews
@Composable
private fun ProblemPreview() = AppTheme {
    Problem(
        TripbookAttention(
            ref = 1, kind = AttentionKind.REFUSED, thing = TripbookThing.PLACE, thingId = "hallstatt",
            name = "Hallstatt",
            fields = listOf(AttentionField(field = "link", mine = "https://hallstatt", server = ""))
        ),
        isAnswering = false,
        error = null,
        onAnswer = {}
    )
}
