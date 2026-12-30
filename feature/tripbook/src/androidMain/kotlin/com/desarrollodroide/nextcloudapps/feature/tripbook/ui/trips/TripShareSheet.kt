package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripShareViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** The public link of a trip and what is seen with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripShareSheet(tripId: String, tripName: String, isHomeSet: Boolean, onDismiss: () -> Unit) {
    val viewModel = koinViewModel<TripShareViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(tripId) { viewModel.open(tripId) }
    // Both leave without the trip whoever has the link of now.
    var asked by rememberSaveable { mutableStateOf<ShareChange?>(null) }
    asked?.let { change ->
        val isStop = change == ShareChange.STOP
        ConfirmDeleteDialog(
            title = stringResource(if (isStop) R.string.tripbook_stop_sharing_title else R.string.tripbook_new_link_title),
            text = stringResource(if (isStop) R.string.tripbook_stop_sharing_text else R.string.tripbook_new_link_text),
            confirmText = stringResource(if (isStop) R.string.tripbook_stop_sharing else R.string.tripbook_new_link),
            icon = Icons.Filled.Link,
            confirmTestTag = "tb_share_confirm",
            onDismiss = { asked = null },
            onConfirm = {
                asked = null
                if (isStop) viewModel.stopSharing() else viewModel.renewLink()
            }
        )
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .exposeTestTags()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
        ) {
            Text(
                stringResource(R.string.tripbook_share_trip),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.tripbook_share_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // The server leaves out what is near home, but only if it knows where home is.
            val home = if (isHomeSet) R.string.tripbook_share_home_hidden else R.string.tripbook_share_home_unknown
            Text(
                stringResource(home),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isHomeSet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("tb_share_home")
            )
            state.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
            val share = state.share
            when {
                state.isLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
                !state.isKnown -> OutlinedButton(
                    onClick = { viewModel.open(tripId) }, modifier = Modifier.fillMaxWidth().testTag("tb_share_retry")
                ) { Text(stringResource(UiR.string.common_try_again)) }
                share == null -> Button(
                    onClick = viewModel::createLink,
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("tb_share_create")
                ) { Text(stringResource(R.string.tripbook_create_link)) }
                else -> {
                    LinkRow(share.url, tripName)
                    Options(share, enabled = !state.isSaving, onChange = viewModel::setOptions)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { asked = ShareChange.RENEW },
                            enabled = !state.isSaving,
                            modifier = Modifier.testTag("tb_share_renew")
                        ) { Text(stringResource(R.string.tripbook_new_link)) }
                        TextButton(
                            onClick = { asked = ShareChange.STOP },
                            enabled = !state.isSaving,
                            modifier = Modifier.testTag("tb_share_stop")
                        ) { Text(stringResource(R.string.tripbook_stop_sharing), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

private enum class ShareChange { RENEW, STOP }

@Composable
private fun LinkRow(url: String, tripName: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Text(url, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("tb_share_url"))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { context.shareLink(url, tripName) }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(UiR.string.common_share), Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(tripName, url))) } },
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.tripbook_copy_link), Modifier.padding(start = 8.dp))
        }
    }
    TextButton(onClick = { context.openOutside(url.toUri()) }, modifier = Modifier.testTag("tb_share_open")) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.tripbook_open_public_link), Modifier.padding(start = 8.dp))
    }
}

private fun Context.shareLink(url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_SUBJECT, title)
    startActivity(Intent.createChooser(intent, null))
}

@Composable
private fun Options(share: TripShare, enabled: Boolean, onChange: (TripShare) -> Unit) {
    Column {
        Text(
            stringResource(R.string.tripbook_what_is_seen),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Option(R.string.tripbook_map, share.showMap, enabled) { onChange(share.copy(showMap = it)) }
        Option(R.string.tripbook_figures, share.showFigures, enabled) { onChange(share.copy(showFigures = it)) }
        Option(R.string.tripbook_day_by_day, share.showDays, enabled) { onChange(share.copy(showDays = it)) }
        Option(R.string.tripbook_notes, share.showNotes, enabled) { onChange(share.copy(showNotes = it)) }
        Option(R.string.tripbook_photos_label, share.showPhotos, enabled) { onChange(share.copy(showPhotos = it)) }
    }
}

@Composable
private fun Option(text: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp)
    ) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
