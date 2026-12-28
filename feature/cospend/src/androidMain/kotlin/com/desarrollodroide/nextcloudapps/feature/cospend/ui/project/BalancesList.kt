package com.desarrollodroide.nextcloudapps.feature.cospend.ui.project

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.GroupRow
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MAX_LIST_WIDTH
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MemberAvatar
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.memberName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.moneyText
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.isSettled
import kotlin.math.abs

/** What each one gets back or owes. */
@Composable
internal fun BalancesList(project: CospendProject, contentPadding: PaddingValues) {
    val members = project.membersWithBalance
    val largest = members.maxOfOrNull { abs(project.balances[it.id] ?: 0.0) } ?: 0.0
    LazyColumn(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize().testTag("co_balances")
    ) {
        item(key = "title") {
            Text(
                stringResource(R.string.cospend_who_is_owed_what),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .widthIn(max = MAX_LIST_WIDTH)
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 7.dp)
                    .semantics { heading() }
            )
        }
        itemsIndexed(members, key = { _, member -> member.id }) { index, member ->
            BalanceRow(
                member, project, largest, index, members.size,
                Modifier.widthIn(max = MAX_LIST_WIDTH).testTag("co_balance_${member.id}")
            )
        }
    }
}

@Composable
private fun BalanceRow(
    member: CospendMember,
    project: CospendProject,
    largest: Double,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
) = GroupRow(index, count, modifier.semantics(mergeDescendants = true) { }) {
    val balance = project.balances[member.id] ?: 0.0
    val isMe = member.id == project.myMemberId
    MemberAvatar(member, size = 40.dp)
    Column(Modifier.weight(1f)) {
        Text(
            memberName(member, project),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            stringResource(
                when {
                    balance.isSettled -> R.string.cospend_settled
                    balance > 0 -> if (isMe) R.string.cospend_get_back else R.string.cospend_gets_back
                    else -> if (isMe) R.string.cospend_owe else R.string.cospend_owes
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            moneyText(balance, project.currency, isSigned = true),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        BalanceBar(balance, largest)
    }
}

/** From the middle: to the right what comes back, to the left what is owed. */
@Composable
private fun BalanceBar(balance: Double, largest: Double) {
    val part = if (largest == 0.0) 0f else (abs(balance) / largest).toFloat().coerceIn(0f, 1f)
    val isOwed = balance > 0
    val color = (if (isOwed) ExpressiveAccent.Sage else ExpressiveAccent.Rose).colors().onContainer
    Row(
        Modifier.width(BAR_WIDTH).height(20.dp).clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (!isOwed) Bar(part, color, isOwed) }
        Box(Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (isOwed) Bar(part, color, isOwed) }
    }
}

@Composable
private fun Bar(part: Float, color: Color, growsRight: Boolean) {
    val shape = if (growsRight) RoundedCornerShape(4.dp, 12.dp, 12.dp, 4.dp)
        else RoundedCornerShape(12.dp, 4.dp, 4.dp, 12.dp)
    Box(Modifier.fillMaxWidth(part).height(14.dp).clip(shape).background(color))
}

private val BAR_WIDTH = 160.dp

@ThemePreviews
@Composable
private fun BalancesPreview() = AppTheme { BalancesList(PreviewData.trip, PaddingValues(16.dp)) }
