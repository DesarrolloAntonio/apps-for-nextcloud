package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.deck.Card
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GetUpcomingCardsUseCase(
    private val cardRepository: CardRepository
) {
    // COMMON-14: `observeVisibleCards` en vez de `observeAllCards`. Una tarjeta borrada sin
    // cobertura sigue en la tabla hasta que el servidor confirme, y aquí se listaba igual: la
    // borrabas, seguía en «Próximas», y al tocarla abrías algo que ya no existe.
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
