package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils.UpcomingCategory
import com.desarrollodroide.nextcloudapps.model.deck.Card

/** The upcoming cards of a category. */
data class UpcomingSection(val category: UpcomingCategory, val cards: List<Card>)

/** The categories that have cards, in the order they are drawn. */
val UpcomingCardsUiState.sections: List<UpcomingSection>
    get() = listOf(
        UpcomingSection(UpcomingCategory.OVERDUE, overdueCards),
        UpcomingSection(UpcomingCategory.TODAY, todayCards),
        UpcomingSection(UpcomingCategory.TOMORROW, tomorrowCards),
        UpcomingSection(UpcomingCategory.NEXT_7_DAYS, next7DaysCards),
        UpcomingSection(UpcomingCategory.LATER, laterCards),
        UpcomingSection(UpcomingCategory.NO_DUE_DATE, noDueDateCards)
    ).filter { it.cards.isNotEmpty() }
