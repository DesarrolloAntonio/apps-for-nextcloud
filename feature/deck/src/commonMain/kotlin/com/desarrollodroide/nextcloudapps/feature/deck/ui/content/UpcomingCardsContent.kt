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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.model.deck.Card

/**
 * Reusable content for displaying upcoming cards organized by due date categories.
 * This composable can be used in both the full UpcomingCardsScreen and the adaptive layout's detail pane.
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
     * `ABS-05c` — menú ⋮ de cada tarjeta. `null` = sin menú, y entonces no se pinta el botón.
     *
     * La web tiene aquí las mismas acciones que en un tablero (comprobado en
     * `/index.php/apps/deck/upcoming`), así que esto debería venir siempre relleno; se deja
     * anulable para no romper las previews.
     */
    cardMenuActions: CardMenuActions? = null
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
                // Overdue section — uses `error` token so the colour follows
                // the theme (light/dark/dynamic) instead of being hardcoded.
                if (uiState.overdueCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = "Overdue",
                            icon = Icons.Outlined.Warning,
                            iconTint = MaterialTheme.colorScheme.error,
                            count = uiState.overdueCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.OVERDUE),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.OVERDUE) },
                            cards = uiState.overdueCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions
                        )
                    }
                }

                // Today section
                if (uiState.todayCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = "Today",
                            icon = Icons.Outlined.Schedule,
                            iconTint = MaterialTheme.colorScheme.primary,
                            count = uiState.todayCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.TODAY),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.TODAY) },
                            cards = uiState.todayCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions
                        )
                    }
                }

                // Tomorrow section
                if (uiState.tomorrowCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = "Tomorrow",
                            icon = Icons.Outlined.CalendarToday,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            count = uiState.tomorrowCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.TOMORROW),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.TOMORROW) },
                            cards = uiState.tomorrowCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions
                        )
                    }
                }

                // Next 7 days section
                if (uiState.next7DaysCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = "Next 7 days",
                            icon = Icons.Outlined.Event,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            count = uiState.next7DaysCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.NEXT_7_DAYS),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.NEXT_7_DAYS) },
                            cards = uiState.next7DaysCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions
                        )
                    }
                }

                // Later section
                if (uiState.laterCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = "Later",
                            icon = Icons.Outlined.Event,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            count = uiState.laterCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.LATER),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.LATER) },
                            cards = uiState.laterCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions
                        )
                    }
                }

                // No due date section
                if (uiState.noDueDateCards.isNotEmpty()) {
                    item {
                        CollapsibleSection(
                            title = "No due date",
                            icon = Icons.Outlined.Event,
                            iconTint = MaterialTheme.colorScheme.outline,
                            count = uiState.noDueDateCards.size,
                            isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.NO_DUE_DATE),
                            onToggle = { onToggleSection(DateUtils.UpcomingCategory.NO_DUE_DATE) },
                            cards = uiState.noDueDateCards,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            onCardClick = onCardClick,
                            cardMenuActions = cardMenuActions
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
    cardMenuActions: CardMenuActions? = null
) {
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 0f else -90f,
        label = "rotation"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column {
            // Header
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() },
                color = Color.Transparent
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = iconTint.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = iconTint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(rotationAngle),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Content
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 16.dp
                    ),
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
                            cardMenuActions = cardMenuActions
                        )
                    }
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
                text = "No upcoming cards",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Cards with due dates will appear here",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}
