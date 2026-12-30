package com.desarrollodroide.nextcloudapps.feature.cospend.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.InfoBanner
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What a list leaves around it, inside a pane whose bars take up [room]. The system can also have something beside. */
@Composable
fun aroundList(room: PaddingValues, bottom: Dp = 16.dp): PaddingValues {
    val direction = LocalLayoutDirection.current
    val system = WindowInsets.safeDrawing.asPaddingValues()
    return PaddingValues(
        start = system.calculateStartPadding(direction) + 16.dp,
        end = system.calculateEndPadding(direction) + 16.dp,
        top = room.calculateTopPadding() + 8.dp,
        bottom = room.calculateBottomPadding() + bottom
    )
}

/** How many expenses are waiting to go up, and a way to try now. */
@Composable
fun PendingButton(state: CospendUiState, onClick: () -> Unit) {
    if (state.pendingCount == 0) return
    SyncIconButton(
        isSyncing = state.isRefreshing,
        onClick = onClick,
        icon = Icons.Filled.Sync,
        contentDescription = stringResource(UiR.string.common_sync_pending_changes),
        modifier = Modifier.testTag("co_pending"),
        count = state.pendingCount
    )
}

/** Leads to the changes that need an answer. */
@Composable
fun AttentionBanner(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) = InfoBanner(
    text = pluralStringResource(R.plurals.cospend_expenses_need_you, count, count),
    icon = Icons.Filled.SyncProblem,
    actionText = stringResource(UiR.string.common_see_them),
    onAction = onClick,
    modifier = modifier.testTag("co_attention")
)

@Composable
fun MessageSnackbar(message: UiText?, onShown: () -> Unit, modifier: Modifier = Modifier) {
    val host = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(message) {
        if (message != null) {
            host.showSnackbar(message.asString(resources))
            onShown()
        }
    }
    SnackbarHost(host, modifier)
}
