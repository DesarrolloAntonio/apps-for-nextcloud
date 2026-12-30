package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.MemberAvatar
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.memberName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.moneyText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.BillFormUiState
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject

@Composable
private fun SectionTitle(text: String, detail: String = "") = Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.weight(1f).semantics { heading() }
    )
    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun WhoPaid(form: BillFormUiState, project: CospendProject, onChoose: (Long) -> Unit) {
    SectionTitle(stringResource(R.string.cospend_who_paid))
    PeopleGrid(
        form.members, form.members.map { memberName(it, project) }, MaterialTheme.typography.labelLarge,
        padding = PAYER_PADDING, modifier = Modifier.selectableGroup()
    ) { member, modifier ->
        val isPayer = member.id == form.draft.payerId
        val colors = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(if (isPayer) 24.dp else 14.dp),
            color = if (isPayer) colors.primary else colors.surfaceContainer,
            contentColor = if (isPayer) colors.onPrimary else colors.onSurface,
            modifier = modifier.testTag("co_payer_${member.id}")
                .selectable(isPayer, role = Role.RadioButton) { onChoose(member.id) }
        ) {
            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = PAYER_PADDING), Alignment.Center) {
                Text(
                    memberName(member, project), style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
internal fun ForWhom(form: BillFormUiState, project: CospendProject, onToggle: (Long) -> Unit) {
    val count = form.draft.owerIds.distinct().size
    val parts = when {
        count == 0 -> ""
        form.isEqual -> pluralStringResource(R.plurals.cospend_equal_parts_count, count, count)
        else -> stringResource(R.string.cospend_by_weight)
    }
    SectionTitle(stringResource(R.string.cospend_for_whom), parts)
    val amounts = if (form.draft.amount == null) emptyMap() else form.shares.mapValues { (_, share) ->
        moneyText(share, project.currency)
    }
    PeopleGrid(
        form.members, form.members.map { memberName(it, project) }, MaterialTheme.typography.labelLarge,
        padding = OWER_PADDING, amounts = amounts.values.toList(), amountStyle = MaterialTheme.typography.labelMedium
    ) { member, modifier ->
        OwerToggle(
            member, memberName(member, project), member.id in form.draft.owerIds, amounts[member.id],
            modifier.testTag("co_ower_${member.id}")
        ) { onToggle(member.id) }
    }
}

@Composable
private fun OwerToggle(
    member: CospendMember,
    name: String,
    isOn: Boolean,
    part: String?,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
) = Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = if (isOn) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    modifier = modifier.toggleable(isOn, role = Role.Checkbox) { onToggle() }
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        modifier = Modifier.heightIn(min = 104.dp).padding(horizontal = OWER_PADDING, vertical = 8.dp)
    ) {
        MemberAvatar(member, size = 38.dp)
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Always there, or everything would move with each tap.
        Text(
            part.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val PAYER_PADDING = 8.dp
private val OWER_PADDING = 4.dp
