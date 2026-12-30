package com.desarrollodroide.nextcloudapps.feature.cospend.ui.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.AttentionBanner
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.BillRow
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MAX_LIST_WIDTH
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.balanceColors
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.balanceText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.dayOf
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.dayText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.moneyText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.isSettled
import java.time.LocalDate
import kotlin.math.abs

/** The expenses of a project by day, the latest first. */
@Composable
internal fun ExpensesList(
    project: CospendProject,
    state: CospendUiState,
    actions: ProjectActions,
    contentPadding: PaddingValues,
    onBalanceClick: () -> Unit,
) {
    val bills = state.bills
    // Until they are read nobody knows whether there are none.
    if (bills == null || (bills.isEmpty() && !project.isRead && (state.isLoading || state.isRefreshing))) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val days = remember(bills) { bills.groupBy { dayOf(it.timestamp) }.toList() }
    val listState = rememberLazyListState()
    val attention = state.attentionIn(project.id)
    StayAtTop(listState, listOf(attention.isNotEmpty(), bills.firstOrNull()?.id))
    val width = Modifier.widthIn(max = MAX_LIST_WIDTH).fillMaxWidth()
    LazyColumn(
        state = listState,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize().testTag("co_bills")
    ) {
        if (attention.isNotEmpty()) {
            item(key = "attention") {
                AttentionBanner(attention.size, actions.onAttentionClick, width.padding(bottom = 9.dp))
            }
        }
        item(key = "summary") { Summary(project, onBalanceClick, width) }
        if (bills.isEmpty()) {
            item(key = "empty") {
                val isNobodyThere = project.activeMembers.isEmpty()
                EmptyContent(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    title = stringResource(
                        if (isNobodyThere) R.string.cospend_no_people else R.string.cospend_no_expenses
                    ),
                    subtitle = when {
                        isNobodyThere -> stringResource(R.string.cospend_no_people_hint)
                        project.canAddBills -> stringResource(R.string.cospend_no_expenses_hint)
                        else -> ""
                    },
                    actionText = stringResource(R.string.cospend_new_expense).takeIf { project.canAddBills },
                    actionIcon = Icons.Filled.Add,
                    onAction = actions.onNewBill.takeIf { project.canAddBills },
                    modifier = Modifier.padding(top = 32.dp)
                )
            }
        }
        days.forEach { (day, ofDay) ->
            item(key = "day $day") { DayHeader(day, ofDay.sumOf { it.amount }, project, width) }
            itemsIndexed(ofDay, key = { _, bill -> bill.id }) { index, bill ->
                BillRow(
                    bill, project, index, ofDay.size, width.testTag("co_bill_${bill.id}"),
                    onClick = { actions.onBillClick(bill.id) }
                )
            }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate, total: Double, project: CospendProject, modifier: Modifier) = Row(
    modifier.padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 5.dp),
    horizontalArrangement = Arrangement.SpaceBetween
) {
    Text(
        dayText(day),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() }
    )
    Text(
        moneyText(total, project.currency),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** What the user gets back or owes, and what everybody has spent. */
@Composable
private fun Summary(project: CospendProject, onClick: () -> Unit, modifier: Modifier) {
    val balance = project.myBalance
    val colors = balanceColors(balance)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = colors.container,
        contentColor = colors.onContainer,
        modifier = modifier.testTag("co_summary")
    ) {
        // With large letters the two do not fit side by side, and neither can be cut.
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column {
                if (balance != null) Text(balanceText(balance), style = MaterialTheme.typography.bodyMedium)
                if (balance != null && !balance.isSettled) {
                    Text(
                        moneyText(abs(balance), project.currency),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.cospend_spent_together), style = MaterialTheme.typography.bodySmall)
                Text(
                    moneyText(project.totalSpent, project.currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
