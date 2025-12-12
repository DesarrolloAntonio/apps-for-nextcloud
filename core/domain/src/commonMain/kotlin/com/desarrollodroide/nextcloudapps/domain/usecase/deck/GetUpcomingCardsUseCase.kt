package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.deck.Card
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GetUpcomingCardsUseCase(
    private val cardRepository: CardRepository
) {
    fun observeUpcomingCards(): Flow<List<Card>> {
        return cardRepository.observeAllCards()
            .map { cards ->
                cards.filter { !it.archived && it.done.isNullOrEmpty() }
                    .sortedWith(compareBy(nullsLast()) { it.duedate })
            }
    }

    suspend fun getUpcomingCards(): List<Card> {
        return cardRepository.getAllCards()
            .filter { !it.archived && it.done.isNullOrEmpty() }
            .sortedWith(compareBy(nullsLast()) { it.duedate })
    }

    suspend fun getBoardIdForStack(stackId: Int): Int {
        return cardRepository.getBoardIdForStack(stackId)
    }
}
