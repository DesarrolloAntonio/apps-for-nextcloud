package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Card
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingCardsScreen(
    viewModel: UpcomingCardsViewModel,
    onBackClick: () -> Unit,
    onCardClick: (boardId: Int, cardId: Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = sessionUseCase.currentSessionInfo()?.authHeader.orEmpty()
    val coroutineScope = rememberCoroutineScope()

    val handleCardClick: (Card) -> Unit = { card ->
        coroutineScope.launch {
            val boardId = viewModel.getBoardIdForStack(card.stackId)
            onCardClick(boardId, card.id)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Sin `GradientBackground()`: el degradado pintaba la página de rosa pálido arriba a
        // melocotón abajo, y con la paleta terracota eso se sumaba al tinte de las superficies —
        // dos tintes encima del otro. El lienzo pinta `surface` plano. (En News ya se había
        // quitado por lo mismo: «to avoid double-tinting».)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Upcoming cards",
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            }
        ) { paddingValues ->
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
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
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // F19 (QA 2026-11-13): los tableros llegan de uno en uno; mientras, una barra.
                        if (uiState.isFetchingBoards) {
                            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                        }
                        // Overdue section
                        if (uiState.overdueCards.isNotEmpty()) {
                            item {
                                CollapsibleSection(
                                    title = "Overdue",
                                    icon = Icons.Outlined.Warning,
                                    iconTint = Color(0xFFE53935),
                                    count = uiState.overdueCards.size,
                                    isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.OVERDUE),
                                    onToggle = { viewModel.toggleSection(DateUtils.UpcomingCategory.OVERDUE) },
                                    cards = uiState.overdueCards,
                                    authHeader = authHeader,
                                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                                    onCardClick = handleCardClick
                                )
                            }
                        }

                        // Today section
                        if (uiState.todayCards.isNotEmpty()) {
                            item {
                                CollapsibleSection(
                                    title = "Today",
                                    icon = Icons.Outlined.Schedule,
                                    iconTint = Color(0xFFFF6F00),
                                    count = uiState.todayCards.size,
                                    isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.TODAY),
                                    onToggle = { viewModel.toggleSection(DateUtils.UpcomingCategory.TODAY) },
                                    cards = uiState.todayCards,
                                    authHeader = authHeader,
                                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                                    onCardClick = handleCardClick
                                )
                            }
                        }

                        // Tomorrow section
                        if (uiState.tomorrowCards.isNotEmpty()) {
                            item {
                                CollapsibleSection(
                                    title = "Tomorrow",
                                    icon = Icons.Outlined.CalendarToday,
                                    iconTint = Color(0xFFFFA000),
                                    count = uiState.tomorrowCards.size,
                                    isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.TOMORROW),
                                    onToggle = { viewModel.toggleSection(DateUtils.UpcomingCategory.TOMORROW) },
                                    cards = uiState.tomorrowCards,
                                    authHeader = authHeader,
                                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                                    onCardClick = handleCardClick
                                )
                            }
                        }

                        // Next 7 days section
                        if (uiState.next7DaysCards.isNotEmpty()) {
                            item {
                                CollapsibleSection(
                                    title = "Next 7 days",
                                    icon = Icons.Outlined.Event,
                                    iconTint = Color(0xFF2196F3),
                                    count = uiState.next7DaysCards.size,
                                    isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.NEXT_7_DAYS),
                                    onToggle = { viewModel.toggleSection(DateUtils.UpcomingCategory.NEXT_7_DAYS) },
                                    cards = uiState.next7DaysCards,
                                    authHeader = authHeader,
                                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                                    onCardClick = handleCardClick
                                )
                            }
                        }

                        // Later section
                        if (uiState.laterCards.isNotEmpty()) {
                            item {
                                CollapsibleSection(
                                    title = "Later",
                                    icon = Icons.Outlined.Event,
                                    iconTint = Color(0xFF9E9E9E),
                                    count = uiState.laterCards.size,
                                    isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.LATER),
                                    onToggle = { viewModel.toggleSection(DateUtils.UpcomingCategory.LATER) },
                                    cards = uiState.laterCards,
                                    authHeader = authHeader,
                                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                                    onCardClick = handleCardClick
                                )
                            }
                        }

                        // No due date section
                        if (uiState.noDueDateCards.isNotEmpty()) {
                            item {
                                CollapsibleSection(
                                    title = "No due date",
                                    icon = Icons.Outlined.Event,
                                    iconTint = Color(0xFF757575),
                                    count = uiState.noDueDateCards.size,
                                    isExpanded = uiState.expandedSections.contains(DateUtils.UpcomingCategory.NO_DUE_DATE),
                                    onToggle = { viewModel.toggleSection(DateUtils.UpcomingCategory.NO_DUE_DATE) },
                                    cards = uiState.noDueDateCards,
                                    authHeader = authHeader,
                                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                                    onCardClick = handleCardClick
                                )
                            }
                        }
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
    onCardClick: (Card) -> Unit
) {
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 0f else -90f,
        label = "rotation"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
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
                            onClick = { onCardClick(card) }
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
