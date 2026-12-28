package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.positionOf
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.myPartOf

/** The width that the lists do not go over: on a tablet the amounts would be too far from their names. */
val MAX_LIST_WIDTH: Dp = 720.dp

/** The font scale up to which an expense and its amounts fit in the same line of a phone. */
private const val LARGEST_SIDE_BY_SIDE = 1.3f

/** A row of a group: the first and the last one have the round corners. */
@Composable
fun GroupRow(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = connectedListItemShape(positionOf(index, count), fullCorner = 24.dp)
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    val row: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            content = content
        )
    }
    if (onClick != null) Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = color, content = row)
    else Surface(modifier.fillMaxWidth(), shape, color, content = row)
}

/**
 * An expense in a list. What it has not said to the server yet goes before who paid it: it is what matters.
 *
 * @param trailing goes where the amounts do, which leave their place to it.
 */
@Composable
fun BillRow(
    bill: CospendBill,
    project: CospendProject,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = GroupRow(index, count, modifier, onClick) {
    // With large letters the amounts would leave no room for the name: they go below it.
    val isStacked = trailing == null && LocalDensity.current.fontScale > LARGEST_SIDE_BY_SIDE
    CategoryIcon(project.category(bill.categoryId))
    Column(Modifier.weight(1f)) {
        Text(
            billName(bill.what),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (bill.isPending) {
            PendingText(bill.needsAnswer)
        } else {
            val whoPaid = whoPaidText(bill, project)
            Text(
                if (trailing == null) whoPaid else "${moneyText(bill.amount, project.currency)} · $whoPaid",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isStacked) {
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) { BillAmounts(bill, project) }
        }
    }
    if (trailing != null) trailing()
    else if (!isStacked) Column(horizontalAlignment = Alignment.End) { BillAmounts(bill, project) }
}

/** How much it was, and how much of it is for the user. */
@Composable
private fun BillAmounts(bill: CospendBill, project: CospendProject) {
    Text(
        moneyText(bill.amount, project.currency),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1
    )
    yourPartText(bill, project)?.let {
        Text(
            it,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** Null if the user is not one of the members. */
@Composable
private fun yourPartText(bill: CospendBill, project: CospendProject): String? {
    if (project.myMemberId == null) return null
    val part = project.myPartOf(bill) ?: return stringResource(R.string.cospend_not_for_you)
    return stringResource(R.string.cospend_your_part, moneyText(part, project.currency))
}

@Composable
fun PendingText(needsAnswer: Boolean, modifier: Modifier = Modifier) {
    val color = if (needsAnswer) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(
            if (needsAnswer) Icons.Filled.SyncProblem else Icons.Filled.CloudOff,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(15.dp)
        )
        Text(
            stringResource(if (needsAnswer) R.string.cospend_needs_you else R.string.cospend_waiting_to_upload),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
