package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.deck.Card
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GetUpcomingCardsUseCase(
    private val cardRepository: CardRepository
) {
    // `observeVisibleCards` instead of `observeAllCards`. A card deleted offline stays in the table
    // until the server confirms, and it was listed here all the same: you deleted it, it stayed in
    // "Upcoming", and tapping it opened something that no longer exists.
    fun observeUpcomingCards(): Flow<List<Card>> {
        return cardRepository.observeVisibleCards()
            .map { cards ->
                cards.filter { !it.archived && it.done.isNullOrEmpty() && it.deletedAt == 0 }
                    .sortedWith(compareBy(nullsLast()) { it.duedate })
            }
    }

    suspend fun getUpcomingCards(): List<Card> {
        return cardRepository.getVisibleCards()
            .filter { !it.archived && it.done.isNullOrEmpty() && it.deletedAt == 0 }
            .sortedWith(compareBy(nullsLast()) { it.duedate })
    }

    suspend fun getBoardIdForStack(stackId: Int): Int {
        return cardRepository.getBoardIdForStack(stackId)
    }
}
