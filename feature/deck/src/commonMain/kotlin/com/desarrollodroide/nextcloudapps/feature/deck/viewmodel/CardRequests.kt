package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageAttachmentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCommentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow

/** The comments, attachments and activity of a card of the open board: the answer goes to whoever asks. */
internal class CardRequests(
    private val sessionUseCase: SessionUseCase,
    private val manageBoard: ManageBoardUseCase,
    private val manageComments: ManageCommentsUseCase,
    private val manageAttachments: ManageAttachmentsUseCase,
    private val scope: CoroutineScope,
    private val boardId: StateFlow<Int?>
) {
    suspend fun activity(cardId: Int): Result<List<Activity>> = manageBoard.getCardActivity(cardId)

    suspend fun comments(cardId: Int): Result<List<Comment>> =
        signedIn { account -> manageComments.getComments(account, cardId) }

    suspend fun createComment(cardId: Int, message: String, parentId: Int?): Result<Comment> =
        signedIn { account -> finishing { manageComments.createComment(account, cardId, message, parentId) } }

    suspend fun deleteComment(cardId: Int, commentId: Int): Result<Unit> =
        signedIn { account -> finishing { manageComments.deleteComment(account, cardId, commentId) } }

    suspend fun attachments(cardId: Int, stackId: Int): Result<List<Attachment>> =
        onBoard { account, boardId -> manageAttachments.getAttachments(account, boardId, stackId, cardId) }

    /** To [boardId] and not to the open board, which can be another one by the time the file has been read. */
    suspend fun uploadAttachment(
        boardId: Int,
        cardId: Int,
        stackId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> = signedIn { account ->
        finishing {
            manageAttachments.uploadAttachment(
                account = account,
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                fileName = fileName,
                fileData = fileData
            )
        }
    }

    suspend fun deleteAttachment(cardId: Int, stackId: Int, attachmentId: Int, type: String): Result<Unit> =
        onBoard { account, boardId ->
            finishing { manageAttachments.deleteAttachment(account, boardId, stackId, cardId, attachmentId, type) }
        }

    private suspend fun <T> signedIn(request: suspend (NextcloudAccount) -> Result<T>): Result<T> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(NotPossibleException(UiMessage.NOT_SIGNED_IN))
        return request(account)
    }

    private suspend fun <T> onBoard(request: suspend (NextcloudAccount, boardId: Int) -> Result<T>): Result<T> {
        val board = boardId.value ?: return Result.failure(NotPossibleException(UiMessage.BOARD_NOT_LOADED))
        return signedIn { account -> request(account, board) }
    }

    /** Runs in the scope of the board: leaving the card must not cancel halfway something the user has already sent. */
    private suspend fun <T> finishing(block: suspend () -> Result<T>): Result<T> = scope.async { block() }.await()
}
