package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

class LoadCardImagesUseCase(
    private val authRepository: AuthRepository,
    private val attachmentRepository: AttachmentRepository
) {
    private val logger = Logger.withTag("LoadCardImagesUseCase")

    suspend operator fun invoke(
        boardId: Int,
        stackId: Int,
        cards: List<Card>
    ): Result<Map<Int, List<Attachment>>> {
        val account = authRepository.getCurrentSession()
            ?: return Result.failure(NotPossibleException(UiMessage.NOT_SIGNED_IN))

        val cardsWithAttachments = cards.filter {
            (it.attachmentCount ?: 0) > 0 && it.attachments.isNullOrEmpty()
        }

        if (cardsWithAttachments.isEmpty()) {
            return Result.success(emptyMap())
        }

        val attachmentsByCard = mutableMapOf<Int, List<Attachment>>()

        cardsWithAttachments.forEach { card ->
            attachmentRepository.getAttachments(
                account = account,
                boardId = boardId,
                stackId = stackId,
                cardId = card.id
            ).onSuccess { attachments ->
                val imageAttachments = attachments.filter { attachment ->
                    attachment.extendedData?.mimetype?.startsWith("image/") == true
                }

                if (imageAttachments.isNotEmpty()) {
                    attachmentsByCard[card.id] = imageAttachments
                }
            }.onFailure { error ->
                logger.w { "Failed to load attachments for card ${card.id}: ${error.message}" }
            }
        }

        logger.d { "Loaded images for ${attachmentsByCard.size} cards" }
        return Result.success(attachmentsByCard)
    }
}
