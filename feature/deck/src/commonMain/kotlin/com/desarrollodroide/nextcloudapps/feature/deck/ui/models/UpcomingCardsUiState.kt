package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.text.UiText

data class UpcomingCardsUiState(
    val overdueCards: List<Card> = emptyList(),
    val todayCards: List<Card> = emptyList(),
    val tomorrowCards: List<Card> = emptyList(),
    val next7DaysCards: List<Card> = emptyList(),
    val laterCards: List<Card> = emptyList(),
    val noDueDateCards: List<Card> = emptyList(),
    val isLoading: Boolean = true,
    val expandedSections: Set<DateUtils.UpcomingCategory> = DateUtils.UpcomingCategory.entries.toSet(),
    /**
     * Message for the user, or null.
     *
     * What is done from the ⋮ of *Upcoming* (mark done, assign to me, archive) can fail, and without a message the
     * card just stays the same with no explanation.
     */
    val actionError: UiText? = null,
    /**
     * The boards are fetched one by one and the list grows meanwhile. While it lasts, a progress bar says that more
     * are coming.
     */
    val isFetchingBoards: Boolean = false
)
