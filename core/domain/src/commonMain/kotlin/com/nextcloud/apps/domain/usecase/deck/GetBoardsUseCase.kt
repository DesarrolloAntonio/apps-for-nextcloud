//package com.nextcloud.apps.domain.usecase.deck
//
//import com.nextcloud.apps.data.repository.DeckRepository
//import com.nextcloud.apps.model.NextcloudAccount
//import com.nextcloud.apps.model.deck.Board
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
