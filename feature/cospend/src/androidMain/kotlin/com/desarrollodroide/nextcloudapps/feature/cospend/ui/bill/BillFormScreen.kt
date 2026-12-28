package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MAX_LIST_WIDTH
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.BillFormUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.DiscardChangesDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.FormError
import com.desarrollodroide.nextcloudapps.feature.ui.components.InfoBanner
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.ui.R as UiR

data class BillFormActions(
    val onEdit: ((CospendBillDraft) -> CospendBillDraft) -> Unit,
    val onToggleOwer: (Long) -> Unit,
    val onSave: () -> Unit,
    val onClose: () -> Unit,
)

/** What an expense says. The amount goes first with the keyboard already up: it is meant to take ten seconds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillFormScreen(form: BillFormUiState, actions: BillFormActions, modifier: Modifier = Modifier) {
    var isLeaving by rememberSaveable { mutableStateOf(false) }
    val close = { if (form.hasChanges) isLeaving = true else actions.onClose() }
    BackHandler(onBack = close)
    val project = form.project
    Scaffold(
        modifier = modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        val title = if (form.isNew) R.string.cospend_new_expense else R.string.cospend_edit_expense
                        Text(
                            stringResource(title),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        TopBarButton(Icons.Filled.Close, stringResource(UiR.string.common_close), close)
                    },
                    actions = {
                        Button(
                            onClick = actions.onSave,
                            enabled = form.canSave,
                            modifier = Modifier.padding(end = 12.dp).testTag("co_save")
                        ) { Text(stringResource(UiR.string.common_save)) }
                    }
                )
                form.error?.let { FormError(it.asString(), Modifier.testTag("co_form_error")) }
            }
        }
    ) { padding ->
        if (!form.isReady || project == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.widthIn(max = MAX_LIST_WIDTH).fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)
            ) {
                if (form.isGone) {
                    InfoBanner(stringResource(R.string.cospend_gone_while_writing), Modifier.testTag("co_form_gone"))
                }
                Fields(form, project, actions)
                WhoPaid(form, project) { id -> actions.onEdit { it.copy(payerId = id) } }
                ForWhom(form, project, actions.onToggleOwer)
            }
        }
    }
    if (isLeaving) {
        DiscardChangesDialog(
            onKeepEditing = { isLeaving = false },
            onDiscard = {
                isLeaving = false
                actions.onClose()
            }
        )
    }
}

@ThemePreviews
@Composable
private fun BillFormPreview() = AppTheme {
    BillFormScreen(PreviewData.form, BillFormActions({}, {}, {}, {}))
}
