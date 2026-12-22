package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

/**
 * Use case for creating a new board with business validations
 */
class CreateBoardUseCase(
    private val boardRepository: BoardRepository
) {
    suspend operator fun invoke(
        account: NextcloudAccount,
        title: String,
        color: String
    ): Result<Board> {
        // Validate input
        if (title.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.BOARD_TITLE_EMPTY))
        }
        if (title.length > 100) {
            return Result.failure(InvalidInputException(UiMessage.BOARD_TITLE_TOO_LONG.text(100)))
        }
        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(InvalidInputException(UiMessage.COLOR_NOT_VALID))
        }

        return boardRepository.createBoard(account, title, color)
    }
}
