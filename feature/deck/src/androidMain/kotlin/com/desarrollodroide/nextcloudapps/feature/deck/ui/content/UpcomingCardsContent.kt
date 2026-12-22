package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Displays the upcoming cards organized by due date categories.
 *
 * @param uiState The UI state containing categorized cards
 * @param authHeader Authentication header for loading card images
 * @param serverUrl Server URL for loading card images
 * @param onCardClick Callback when a card is clicked
 * @param onToggleSection Callback when a section is expanded/collapsed
 */
@Composable
fun UpcomingCardsContent(
    uiState: UpcomingCardsUiState,
    authHeader: String,
    serverUrl: String,
    onCardClick: (Card) -> Unit,
    onToggleSection: (DateUtils.UpcomingCategory) -> Unit,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    /**
     * Overflow menu of each card. `null` = no menu, and then the button is not drawn.
     *
     * The web has the same actions here as on a board, so this should always be filled in; it is nullable so as not
     * to break the previews.
     */
    cardMenuActions: CardMenuActions? = null,
    /**
     * Without this the overflow menu always offers "Assign to me", also on cards already assigned to you (assigning
     * again returns 400), and never "Unassign myself".
     */
    currentUserId: String? = null
) {
    if (uiState.isLoading) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    } else {
        val totalCards = uiState.overdueCards.size +
                uiState.todayCards.size +
                uiState.tomorrowCards.size +
                uiState.next7DaysCards.size +
                uiState.laterCards.size +
                uiState.noDueDateCards.size

        if (totalCards == 0) {
            EmptyUpcomingContent(
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topPadding + 16.dp,
                    bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Summary: how many there are and how many are late, the first thing one asks on opening the screen.
                item {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.deck_cards, totalCards, totalCards),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.overdueCards.isNotEmpty()) {
                            Text(
                                text = " · ",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.deck_overdue_count,
                                    uiState.overdueCards.size,
                                    uiState.overdueCards.size
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // Overdue section — uses `error` token so the colour follows
                // the theme (light/dark/dynamic) instead of being hardcoded.
                if (uiState.overdueCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = stringResource(R.string.deck_overdue),
                            icon = Icons.Outlined.Warning,
                            iconTint = MaterialTheme.colorScheme.error,
                            count = uiState.overdueCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.OVERDUE),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.OVERDUE) },
                            cards = uiState.overdueCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }

                // Today section
                if (uiState.todayCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = stringResource(UiR.string.common_today),
                            icon = Icons.Outlined.Schedule,
                            iconTint = MaterialTheme.colorScheme.primary,
                            count = uiState.todayCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.TODAY),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.TODAY) },
                            cards = uiState.todayCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }

                // Tomorrow section
                if (uiState.tomorrowCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = stringResource(R.string.deck_tomorrow),
                            icon = Icons.Outlined.CalendarToday,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            count = uiState.tomorrowCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.TOMORROW),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.TOMORROW) },
                            cards = uiState.tomorrowCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }

                // Next 7 days section
                if (uiState.next7DaysCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = stringResource(R.string.deck_next_7_days),
                            icon = Icons.Outlined.Event,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            count = uiState.next7DaysCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.NEXT_7_DAYS),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.NEXT_7_DAYS) },
                            cards = uiState.next7DaysCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }

                // Later section
                if (uiState.laterCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = stringResource(R.string.deck_later),
                            icon = Icons.Outlined.Event,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            count = uiState.laterCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.LATER),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.LATER) },
                            cards = uiState.laterCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }

                // No due date section
                if (uiState.noDueDateCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = stringResource(R.string.deck_no_due_date),
                            icon = Icons.Outlined.Event,
                            iconTint = MaterialTheme.colorScheme.outline,
                            count = uiState.noDueDateCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.NO_DUE_DATE),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.NO_DUE_DATE) },
                            cards = uiState.noDueDateCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    count: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    cards: List<Card>,
    authHeader: String,
    serverUrl: String,
    onCardClick: (Card) -> Unit,
    cardMenuActions: CardMenuActions? = null,
    currentUserId: String? = null
) {
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 0f else -90f,
        label = "rotation"
    )

    // No `Card` wrapping the section, so that the cards inside are not boxed in a box within another box.
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .clickable { onToggle() }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = iconTint
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    .rotate(rotationAngle),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

            // Content
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cards.forEach { card ->
                        CardItem(
                            card = card,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            boardId = 0,
                            isCompact = false,
                            showImages = false,
                            onClick = { onCardClick(card) },
                            cardMenuActions = cardMenuActions,
                            currentUserId = currentUserId
                        )
                    }
                }
            }
    }
}

@Composable
private fun EmptyUpcomingContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.Event,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.deck_no_upcoming_cards),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.deck_cards_with_due_dates_will_appear_here),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}
