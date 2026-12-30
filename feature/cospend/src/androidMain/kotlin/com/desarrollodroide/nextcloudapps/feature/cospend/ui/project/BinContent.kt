package com.desarrollodroide.nextcloudapps.feature.cospend.ui.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.aroundList
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.BillRow
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MAX_LIST_WIDTH
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.billName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.InfoBanner
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.ui.R as UiR

data class BinActions(
    val onPutBack: (Long) -> Unit,
    val onDeleteForGood: (Long) -> Unit,
    val onEmpty: () -> Unit,
    val onRetry: () -> Unit,
    val onBackClick: () -> Unit,
)

/** What has been moved to the bin of a project, by anyone. */
@Composable
fun BinContent(project: CospendProject, state: CospendUiState, actions: BinActions, modifier: Modifier = Modifier) {
    var deletedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isEmptying by rememberSaveable { mutableStateOf(false) }
    // The bin is on the server: without knowing what it has, nothing in it is deleted for good.
    val canDelete = project.canDeleteBills && !state.isWorking && !state.isBinLoading && state.binError == null
    AppPane(
        bar = {
            AppPaneBar(
                title = stringResource(R.string.cospend_bin),
                onBackClick = actions.onBackClick,
                actions = {
                    if (state.bin.isNotEmpty() && project.canDeleteBills) {
                        TextButton({ isEmptying = true }, Modifier.testTag("co_empty_bin"), enabled = canDelete) {
                            Text(stringResource(R.string.cospend_empty_bin))
                        }
                    }
                }
            )
        },
        modifier = modifier,
        isUnderSystemBar = true
    ) { room ->
        val width = Modifier.widthIn(max = MAX_LIST_WIDTH).fillMaxWidth()
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            contentPadding = aroundList(room),
            modifier = Modifier.fillMaxSize().testTag("co_bin")
        ) {
            state.binError?.let { error ->
                item(key = "error") {
                    InfoBanner(
                        error.asString(), width.padding(bottom = 9.dp),
                        actionText = stringResource(UiR.string.common_retry), onAction = actions.onRetry
                    )
                }
            }
            if (state.bin.isEmpty()) {
                item(key = "empty") {
                    if (state.isBinLoading) {
                        Box(Modifier.padding(top = 64.dp)) { CircularProgressIndicator() }
                    } else if (state.binError == null) {
                        EmptyContent(
                            Icons.Outlined.Delete, stringResource(R.string.cospend_bin_is_empty),
                            stringResource(R.string.cospend_bin_is_empty_hint), Modifier.padding(top = 48.dp)
                        )
                    }
                }
            }
            itemsIndexed(state.bin, key = { _, bill -> bill.id }) { index, bill ->
                BillRow(bill, project, index, state.bin.size, width.testTag("co_binned_${bill.id}").animateItem()) {
                    Row {
                        if (project.canEditBills) {
                            IconButton({ actions.onPutBack(bill.id) }, Modifier.testTag("co_put_back")) {
                                Icon(Icons.Outlined.RestoreFromTrash, stringResource(R.string.cospend_put_back))
                            }
                        }
                        if (project.canDeleteBills) {
                            IconButton(
                                { deletedId = bill.id }, Modifier.testTag("co_delete_for_good"), enabled = canDelete
                            ) {
                                Icon(Icons.Outlined.DeleteForever, stringResource(R.string.cospend_delete_for_good))
                            }
                        }
                    }
                }
            }
        }
    }

    deletedId?.let { id -> state.bin.firstOrNull { it.id == id } }?.let { bill ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.cospend_delete_for_good_title),
            text = stringResource(R.string.cospend_delete_for_good_text, billName(bill.what)),
            onDismiss = { deletedId = null },
            onConfirm = {
                deletedId = null
                actions.onDeleteForGood(bill.id)
            },
            confirmTestTag = "co_confirm_delete"
        )
    }
    if (isEmptying) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.cospend_empty_bin_title),
            text = stringResource(R.string.cospend_empty_bin_text),
            onDismiss = { isEmptying = false },
            onConfirm = {
                isEmptying = false
                actions.onEmpty()
            },
            confirmText = stringResource(R.string.cospend_empty_bin),
            confirmTestTag = "co_confirm_empty"
        )
    }
}

@ThemePreviews
@Composable
private fun BinPreview() = AppTheme {
    BinContent(PreviewData.trip, PreviewData.state, BinActions({}, {}, {}, {}, {}))
}
