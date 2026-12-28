package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.AttentionBanner
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.CategoryIcon
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.GroupRow
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MAX_LIST_WIDTH
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MemberAvatar
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PendingText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.balanceColors
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.billName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.memberName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.momentText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.moneyText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.text
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.whoPaidText
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.isSettled
import com.desarrollodroide.nextcloudapps.model.cospend.isSharedEqually
import com.desarrollodroide.nextcloudapps.model.cospend.myBalanceIn
import com.desarrollodroide.nextcloudapps.model.cospend.sharesOf
import kotlin.math.abs
import com.desarrollodroide.nextcloudapps.ui.R as UiR

data class BillActions(
    val onEdit: () -> Unit,
    val onDuplicate: () -> Unit,
    val onMoveToBin: () -> Unit,
    val onAttentionClick: () -> Unit,
    val onBackClick: () -> Unit,
)

/** An expense: who paid it, what part of it is for each one and the rest of what is known. */
@Composable
fun BillDetailContent(bill: CospendBill, project: CospendProject, actions: BillActions, modifier: Modifier = Modifier) {
    AppPane(
        bar = { AppPaneBar(title = "", onBackClick = actions.onBackClick, actions = { BarActions(project, actions) }) },
        modifier = modifier.testTag("co_bill"),
        isUnderSystemBar = true,
        floatingButton = {
            if (project.canEditBills) {
                ExtendedFloatingActionButton(
                    onClick = actions.onEdit,
                    icon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    text = { Text(stringResource(UiR.string.common_edit)) },
                    modifier = Modifier.testTag("co_edit_bill")
                )
            }
        }
    ) { room ->
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(room)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.widthIn(max = MAX_LIST_WIDTH).fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)
            ) {
                if (bill.needsAnswer) AttentionBanner(1, actions.onAttentionClick)
                Heading(bill, project)
                WhatItMeans(bill, project)
                Parts(bill, project)
                Details(bill, project)
            }
        }
    }
}

@Composable
private fun BarActions(project: CospendProject, actions: BillActions) {
    if (project.canEditBills) {
        TopBarButton(
            Icons.Outlined.ContentCopy, stringResource(R.string.cospend_duplicate), actions.onDuplicate,
            Modifier.testTag("co_duplicate")
        )
    }
    if (project.canDeleteBills) {
        TopBarButton(
            Icons.Outlined.Delete, stringResource(R.string.cospend_move_to_bin), actions.onMoveToBin,
            Modifier.testTag("co_move_to_bin")
        )
    }
}

@Composable
private fun Heading(bill: CospendBill, project: CospendProject) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        CategoryIcon(project.category(bill.categoryId), size = 72.dp)
        Column(Modifier.weight(1f)) {
            SelectionContainer {
                Text(
                    billName(bill.what),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Text(
                moneyText(bill.amount, project.currency),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold
            )
            if (bill.isPending && !bill.needsAnswer) PendingText(needsAnswer = false)
        }
    }

/** Who paid and what that leaves for the user. */
@Composable
private fun WhatItMeans(bill: CospendBill, project: CospendProject) {
    val difference = project.myBalanceIn(bill)
    val colors = balanceColors(difference)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.container,
        contentColor = colors.onContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(whoPaidText(bill, project), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (difference != null) {
                val amount = moneyText(abs(difference), project.currency)
                Text(
                    when {
                        difference.isSettled -> stringResource(R.string.cospend_nothing_owed)
                        difference > 0 -> stringResource(R.string.cospend_others_owe_you, amount)
                        else -> stringResource(R.string.cospend_you_owe_for_this, amount)
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Composable
private fun Parts(bill: CospendBill, project: CospendProject) {
    val shares = project.sharesOf(bill)
    val owers = project.members.filter { it.id in shares }
    if (owers.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.padding(horizontal = 4.dp).padding(bottom = 5.dp)) {
            Text(
                pluralStringResource(R.plurals.cospend_for_people, owers.size, owers.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            val isEqual = project.isSharedEqually(bill.owerIds)
            Text(
                stringResource(if (isEqual) R.string.cospend_equal_parts else R.string.cospend_by_weight),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        owers.forEachIndexed { index, member ->
            GroupRow(index, owers.size, Modifier.semantics(mergeDescendants = true) { }) {
                MemberAvatar(member)
                Text(
                    memberName(member, project),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    moneyText(shares.getValue(member.id), project.currency),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun Details(bill: CospendBill, project: CospendProject) {
    val labels = listOfNotNull(project.category(bill.categoryId)?.text(), project.paymentMode(bill.paymentModeId)?.name)
        .filter { it.isNotBlank() }
    val rows = buildList<@Composable RowScope.() -> Unit> {
        add { Detail(Icons.Outlined.CalendarMonth, stringResource(R.string.cospend_date), momentText(bill.timestamp)) }
        if (labels.isNotEmpty()) {
            add {
                Detail(
                    Icons.Outlined.Sell, stringResource(R.string.cospend_category_and_payment),
                    labels.joinToString(" · ")
                )
            }
        }
        if (bill.isRepeated) {
            add {
                Detail(
                    Icons.Outlined.Repeat, stringResource(R.string.cospend_repeats),
                    stringResource(R.string.cospend_repeats_text)
                )
            }
        }
        if (bill.comment.isNotBlank()) {
            add { Detail(Icons.AutoMirrored.Outlined.Notes, stringResource(R.string.cospend_comment), bill.comment) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { index, content -> GroupRow(index, rows.size, content = content) }
    }
}

@Composable
private fun RowScope.Detail(icon: ImageVector, label: String, value: String) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge) }
    }
}

@ThemePreviews
@Composable
private fun BillPreview() = AppTheme {
    BillDetailContent(PreviewData.dinner, PreviewData.trip, BillActions({}, {}, {}, {}, {}))
}
