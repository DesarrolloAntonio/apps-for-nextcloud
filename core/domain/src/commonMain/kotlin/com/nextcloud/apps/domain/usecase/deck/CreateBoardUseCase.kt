//package com.nextcloud.apps.domain.usecase.deck
//
//import com.nextcloud.apps.data.repository.DeckRepository
//import com.nextcloud.apps.model.NextcloudAccount
//import com.nextcloud.apps.model.deck.Board
//
//class CreateBoardUseCase(
//    private val deckRepository: DeckRepository
//) {
//    suspend operator fun invoke(
//        account: NextcloudAccount,
//        title: String,
//        color: String
//    ): Result<Board> {
//        // Validate input
//        if (title.isBlank()) {
//            return Result.failure(IllegalArgumentException("Board title cannot be empty"))
//        }
//        if (title.length > 100) {
//            return Result.failure(IllegalArgumentException("Board title cannot exceed 100 characters"))
//        }
//        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
//            return Result.failure(IllegalArgumentException("Color must be a valid hex color (6 characters)"))
//        }
//
//        return deckRepository.createBoard(account, title, color)
//    }
//}
