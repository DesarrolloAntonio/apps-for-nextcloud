package com.desarrollodroide.nextcloudapps.feature.cospend.ui.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.AttentionBanner
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.PendingButton
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.aroundList
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MemberStack
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.balanceColors
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.balanceText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.moneyText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.isSettled
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlin.math.abs

data class ProjectsActions(
    val onProjectClick: (String) -> Unit,
    val onRefresh: () -> Unit,
    val onAttentionClick: () -> Unit,
    val onBackClick: () -> Unit,
)

/** The projects, each one with what the user gets back or owes. */
@Composable
fun ProjectsContent(state: CospendUiState, actions: ProjectsActions, modifier: Modifier = Modifier) {
    AppPane(
        bar = {
            AppPaneBar(
                title = stringResource(R.string.cospend_title),
                onBackClick = actions.onBackClick,
                actions = { PendingButton(state, actions.onRefresh) }
            )
        },
        modifier = modifier,
        isUnderSystemBar = true
    ) { room ->
        PullToRefresh(state.isRefreshing, actions.onRefresh, room) {
            val error = state.error
            when {
                state.projects.isEmpty() && state.isLoading ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                state.projects.isEmpty() && error != null ->
                    ErrorContent(error.asString(), actions.onRefresh, Modifier.padding(room))
                else -> ProjectsGrid(state, actions, aroundList(room))
            }
        }
    }
}

@Composable
private fun ProjectsGrid(state: CospendUiState, actions: ProjectsActions, contentPadding: PaddingValues) {
    var isArchiveOpen by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    StayAtTop(gridState, listOf(state.attention.isNotEmpty(), state.active.firstOrNull()?.id))
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 320.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize().testTag("co_projects")
    ) {
        if (state.attention.isNotEmpty()) {
            item(key = "attention", span = { GridItemSpan(maxLineSpan) }) {
                AttentionBanner(state.attention.size, actions.onAttentionClick)
            }
        }
        if (state.projects.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyContent(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    title = stringResource(R.string.cospend_no_projects),
                    subtitle = stringResource(R.string.cospend_no_projects_hint),
                    modifier = Modifier.padding(top = 48.dp)
                )
            }
        }
        items(state.active, key = { it.id }) { project ->
            ProjectCard(project, { actions.onProjectClick(project.id) }, Modifier.animateItem())
        }
        if (state.archived.isNotEmpty()) {
            item(key = "archived", span = { GridItemSpan(maxLineSpan) }) {
                ArchivedRow(state.archived.size, isArchiveOpen) { isArchiveOpen = !isArchiveOpen }
            }
        }
        if (isArchiveOpen) {
            items(state.archived, key = { it.id }) { project ->
                ProjectCard(project, { actions.onProjectClick(project.id) }, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun ProjectCard(project: CospendProject, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val balance = project.myBalance
    val colors = balanceColors(balance)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(32.dp),
        color = colors.container,
        contentColor = colors.onContainer,
        modifier = modifier.fillMaxWidth().testTag("co_project_${project.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.heightIn(min = if (balance.isSettled) 124.dp else 184.dp).padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    project.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                MemberStack(project.activeMembers, colors.container)
            }
            // With large letters the two do not fit side by side, and neither can be cut.
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                Column {
                    if (project.isGone) {
                        Text(stringResource(R.string.cospend_project_gone), style = MaterialTheme.typography.bodyLarge)
                    } else if (balance != null) {
                        Text(balanceText(balance), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (balance != null && !balance.isSettled) {
                        Text(
                            moneyText(abs(balance), project.currency),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Text(
                    stringResource(R.string.cospend_spent, moneyText(project.totalSpent, project.currency)),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ArchivedRow(count: Int, isOpen: Boolean, onClick: () -> Unit) {
    OutlinedCard(onClick, shape = RoundedCornerShape(24.dp), modifier = Modifier.testTag("co_archived")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp)
        ) {
            Icon(Icons.Outlined.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.cospend_archived),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(count.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(
                if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = stringResource(
                    if (isOpen) UiR.string.common_collapse else UiR.string.common_expand
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ProjectsPreview() = AppTheme {
    ProjectsContent(PreviewData.state, ProjectsActions({}, {}, {}, {}))
}
