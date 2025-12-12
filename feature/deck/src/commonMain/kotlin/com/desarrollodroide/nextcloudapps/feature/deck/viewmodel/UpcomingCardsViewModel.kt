package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.GetUpcomingCardsUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class UpcomingCardsUiState(
    val overdueCards: List<Card> = emptyList(),
    val todayCards: List<Card> = emptyList(),
    val tomorrowCards: List<Card> = emptyList(),
    val next7DaysCards: List<Card> = emptyList(),
    val laterCards: List<Card> = emptyList(),
    val noDueDateCards: List<Card> = emptyList(),
    val isLoading: Boolean = true,
    val expandedSections: Set<DateUtils.UpcomingCategory> = DateUtils.UpcomingCategory.entries.toSet()
)

class UpcomingCardsViewModel(
    private val getUpcomingCardsUseCase: GetUpcomingCardsUseCase
) : ViewModel() {

    private val logger = Logger.withTag("UpcomingCardsViewModel")

    private val _expandedSections = MutableStateFlow(DateUtils.UpcomingCategory.entries.toSet())
    private val _isLoading = MutableStateFlow(true)

    private val upcomingCardsFlow = getUpcomingCardsUseCase.observeUpcomingCards()
        .onEach { cards ->
            logger.d { "Upcoming cards received: ${cards.size} cards" }
            cards.forEach { card ->
                logger.d { "  - Card: ${card.title}, duedate: ${card.duedate}, archived: ${card.archived}, done: ${card.done}" }
            }
        }

    val uiState: StateFlow<UpcomingCardsUiState> = combine(
        upcomingCardsFlow,
        _expandedSections,
        _isLoading
    ) { cards, expandedSections, _ ->
        val grouped = cards.groupBy { card ->
            DateUtils.getUpcomingCategory(card.duedate)
        }

        UpcomingCardsUiState(
            overdueCards = grouped[DateUtils.UpcomingCategory.OVERDUE] ?: emptyList(),
            todayCards = grouped[DateUtils.UpcomingCategory.TODAY] ?: emptyList(),
            tomorrowCards = grouped[DateUtils.UpcomingCategory.TOMORROW] ?: emptyList(),
            next7DaysCards = grouped[DateUtils.UpcomingCategory.NEXT_7_DAYS] ?: emptyList(),
            laterCards = grouped[DateUtils.UpcomingCategory.LATER] ?: emptyList(),
            noDueDateCards = grouped[DateUtils.UpcomingCategory.NO_DUE_DATE] ?: emptyList(),
            isLoading = false,
            expandedSections = expandedSections
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UpcomingCardsUiState()
    )

    fun toggleSection(category: DateUtils.UpcomingCategory) {
        _expandedSections.value = if (_expandedSections.value.contains(category)) {
            _expandedSections.value - category
        } else {
            _expandedSections.value + category
        }
    }

    suspend fun getBoardIdForStack(stackId: Int): Int {
        return getUpcomingCardsUseCase.getBoardIdForStack(stackId)
    }
}
