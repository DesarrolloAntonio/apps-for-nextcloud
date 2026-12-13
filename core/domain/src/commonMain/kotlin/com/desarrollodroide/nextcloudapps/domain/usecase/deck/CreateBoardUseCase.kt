package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board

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
            return Result.failure(IllegalArgumentException("Board title cannot be empty"))
        }
        if (title.length > 100) {
            return Result.failure(IllegalArgumentException("Board title cannot exceed 100 characters"))
        }
        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(IllegalArgumentException("Color must be a valid hex color (6 characters)"))
        }

        return boardRepository.createBoard(account, title, color)
    }
}
