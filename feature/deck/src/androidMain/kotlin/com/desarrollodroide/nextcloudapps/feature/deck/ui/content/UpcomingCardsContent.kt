package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.UpcomingCardsActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingSection
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.sections
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils.UpcomingCategory
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The upcoming cards in sections that fold, or what there is instead of them. */
@Composable
fun UpcomingCardsContent(
    state: UpcomingCardsUiState,
    actions: UpcomingCardsActions,
    topPadding: Dp,
    bottomPadding: Dp
) {
    val sections = state.sections
    when {
        state.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        sections.isEmpty() -> EmptyUpcomingContent()
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topPadding + 16.dp,
                bottom = bottomPadding + 16.dp
            )
        ) {
            item(key = "summary") {
                Summary(count = sections.sumOf { it.cards.size }, overdueCount = state.overdueCards.size)
            }
            sections.forEach { section(it, isExpanded = it.category in state.expandedSections, actions) }
        }
    }
}

/** Its header and, if it is open, one item for each card: there may be hundreds without a date. */
private fun LazyListScope.section(section: UpcomingSection, isExpanded: Boolean, actions: UpcomingCardsActions) {
    item(key = section.category, contentType = "header") {
        SectionHeader(
            section = section,
            isExpanded = isExpanded,
            onToggle = { actions.onToggleSection(section.category) },
            modifier = Modifier.animateItem().padding(top = 12.dp)
        )
    }
    if (!isExpanded) return
    itemsIndexed(section.cards, key = { _, card -> card.id }, contentType = { _, _ -> "card" }) { index, card ->
        CardItem(
            card = card,
            onClick = { actions.cards.onDetails(card) },
            modifier = Modifier
                .animateItem()
                .padding(top = 8.dp, bottom = if (index == section.cards.lastIndex) 4.dp else 0.dp),
            showImages = false,
            menuActions = actions.cards
        )
    }
}

/** How many there are and how many are late, the first thing one asks on opening the screen. */
@Composable
private fun Summary(count: Int, overdueCount: Int) {
    Row(
        modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            text = pluralStringResource(R.plurals.deck_cards, count, count),
            style = MaterialTheme.typography.bodyLarge,
            color = muted
        )
        if (overdueCount > 0) {
            Text(text = " · ", style = MaterialTheme.typography.bodyLarge, color = muted)
            Text(
                text = pluralStringResource(R.plurals.deck_overdue_count, overdueCount, overdueCount),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun SectionHeader(
    section: UpcomingSection,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val color = section.category.color
    val chevronRotation by animateFloatAsState(targetValue = if (isExpanded) 0f else -90f, label = "rotation")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onToggle)
            .semantics { heading() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = section.category.icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(section.category.title).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            color = color
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = section.cards.size.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = muted,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 9.dp, vertical = 2.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(
                if (isExpanded) UiR.string.common_collapse else UiR.string.common_expand
            ),
            modifier = Modifier
                .size(20.dp)
                .rotate(chevronRotation),
            tint = muted
        )
    }
}

@get:StringRes
private val UpcomingCategory.title: Int
    get() = when (this) {
        UpcomingCategory.OVERDUE -> R.string.deck_overdue
        UpcomingCategory.TODAY -> UiR.string.common_today
        UpcomingCategory.TOMORROW -> R.string.deck_tomorrow
        UpcomingCategory.NEXT_7_DAYS -> R.string.deck_next_7_days
        UpcomingCategory.LATER -> R.string.deck_later
        UpcomingCategory.NO_DUE_DATE -> R.string.deck_no_due_date
    }

private val UpcomingCategory.icon: ImageVector
    get() = when (this) {
        UpcomingCategory.OVERDUE -> Icons.Outlined.Warning
        UpcomingCategory.TODAY -> Icons.Outlined.Schedule
        UpcomingCategory.TOMORROW -> Icons.Outlined.CalendarToday
        else -> Icons.Outlined.Event
    }

/** From the theme and not fixed, to follow it in light, in dark and with the colors of the user. */
private val UpcomingCategory.color: Color
    @Composable get() = when (this) {
        UpcomingCategory.OVERDUE -> MaterialTheme.colorScheme.error
        UpcomingCategory.TODAY -> MaterialTheme.colorScheme.primary
        UpcomingCategory.TOMORROW -> MaterialTheme.colorScheme.tertiary
        UpcomingCategory.NEXT_7_DAYS -> MaterialTheme.colorScheme.secondary
        UpcomingCategory.LATER -> MaterialTheme.colorScheme.onSurfaceVariant
        UpcomingCategory.NO_DUE_DATE -> MaterialTheme.colorScheme.outline
    }

@Composable
private fun EmptyUpcomingContent() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.Event,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = muted.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.deck_no_upcoming_cards),
                style = MaterialTheme.typography.titleMedium,
                color = muted
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.deck_cards_with_due_dates_will_appear_here),
                style = MaterialTheme.typography.bodyMedium,
                color = muted.copy(alpha = 0.7f)
            )
        }
    }
}
