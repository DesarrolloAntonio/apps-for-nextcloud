//package com.desarrollodroide.nextcloudapps.domain.usecase.deck
//
//import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
//import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
//import com.desarrollodroide.nextcloudapps.model.deck.Board
//import kotlinx.coroutines.flow.Flow
//
//class GetBoardsUseCase(
//    private val deckRepository: DeckRepository
//) {
//    suspend operator fun invoke(
//        account: NextcloudAccount,
//        details: Boolean = false
//    ): Result<List<Board>> {
//        return deckRepository.getBoards(account, details)
//    }
//
//    fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
//        return deckRepository.observeBoards(account)
//    }
//}
