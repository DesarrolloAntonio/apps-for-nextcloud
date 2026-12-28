package com.desarrollodroide.nextcloudapps.feature.cospend.ui.project

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.PendingButton
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.aroundList
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTab
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTabs
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.ui.R as UiR

private enum class ProjectSection { EXPENSES, BALANCES }

data class ProjectActions(
    val onBillClick: (Long) -> Unit,
    val onNewBill: () -> Unit,
    val onBinClick: () -> Unit,
    val onRefresh: () -> Unit,
    val onAttentionClick: () -> Unit,
    val onBackClick: () -> Unit,
)

/** A project: its expenses, and who owes and who gets back. */
@Composable
fun ProjectContent(
    project: CospendProject,
    state: CospendUiState,
    actions: ProjectActions,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableStateOf(ProjectSection.EXPENSES) }
    Box(modifier.fillMaxSize()) {
        AppPane(bar = { ProjectBar(project, state, actions) }, isUnderSystemBar = true) { room ->
            PullToRefresh(state.isRefreshing, actions.onRefresh, room) {
                val content = aroundList(room, bottom = TABS_HEIGHT)
                when (section) {
                    ProjectSection.EXPENSES -> ExpensesList(project, state, actions, content) {
                        section = ProjectSection.BALANCES
                    }
                    ProjectSection.BALANCES -> BalancesList(project, content)
                }
            }
        }
        FloatingTabs(
            tabs = listOf(
                FloatingTab(
                    Icons.AutoMirrored.Outlined.ReceiptLong, stringResource(R.string.cospend_expenses),
                    section == ProjectSection.EXPENSES, onClick = { section = ProjectSection.EXPENSES },
                    testTag = "co_tab_expenses"
                ),
                FloatingTab(
                    Icons.Filled.Balance, stringResource(R.string.cospend_balances),
                    section == ProjectSection.BALANCES, onClick = { section = ProjectSection.BALANCES },
                    testTag = "co_tab_balances"
                )
            ),
            floatingActionButton = if (!project.canEditBills) null else {
                {
                    AppCreateFab(
                        contentDescription = stringResource(R.string.cospend_new_expense),
                        onClick = actions.onNewBill,
                        modifier = Modifier.testTag("co_new_bill")
                    )
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)
        )
    }
}

@Composable
private fun ProjectBar(project: CospendProject, state: CospendUiState, actions: ProjectActions) = AppPaneBar(
    title = { ProjectTitle(project) },
    onBackClick = actions.onBackClick,
    actions = {
        PendingButton(state, actions.onRefresh)
        ProjectMenu(project.binCount, actions.onBinClick)
    }
)

/** One line for each: the name is as long as whoever wrote it wanted. */
@Composable
private fun ProjectTitle(project: CospendProject) = Column {
    Text(project.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val count = project.activeMembers.size
    Text(
        pluralStringResource(R.plurals.cospend_people, count, count),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ProjectMenu(binCount: Int, onBinClick: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        TopBarButton(
            Icons.Filled.MoreVert, stringResource(UiR.string.common_more_options), { isOpen = true },
            Modifier.testTag("co_project_menu")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                text = stringResource(R.string.cospend_bin),
                icon = Icons.Outlined.Delete,
                onClick = {
                    isOpen = false
                    onBinClick()
                },
                modifier = Modifier.testTag("co_open_bin"),
                trailing = if (binCount == 0) null else {
                    { Text(binCount.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            )
        }
    }
}

/** What the tabs and their button cover at the bottom. */
internal val TABS_HEIGHT = 104.dp

@ThemePreviews
@Composable
private fun ProjectPreview() = AppTheme {
    ProjectContent(PreviewData.trip, PreviewData.state, ProjectActions({}, {}, {}, {}, {}, {}))
}
