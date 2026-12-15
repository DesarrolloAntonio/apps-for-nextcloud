package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.deck.Card
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GetUpcomingCardsUseCase(
    private val cardRepository: CardRepository
) {
    // `observeVisibleCards` and not `observeAllCards`: a card deleted offline stays in the table until the server
    // confirms it.
    fun observeUpcomingCards(): Flow<List<Card>> {
        return cardRepository.observeVisibleCards()
            .map { cards ->
                cards.filter { !it.archived && it.done.isNullOrEmpty() && it.deletedAt == 0 }
                    .sortedWith(compareBy(nullsLast()) { it.duedate })
            }
    }

    suspend fun findBoardIdOfStack(stackId: Int): Int? = cardRepository.findBoardIdOfStack(stackId)
}
