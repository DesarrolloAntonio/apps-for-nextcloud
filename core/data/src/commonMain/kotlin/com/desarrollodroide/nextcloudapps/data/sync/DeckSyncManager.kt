package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.cardLabelOperationId
import com.desarrollodroide.nextcloudapps.model.deck.userAssignmentOperationId
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class DeckSyncManager(
    private val deckApi: DeckApi,
    private val commentsApi: DeckCommentsApi,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository,
    private val commentRepository: CommentRepository
) : SyncManager {
    private val logger = Logger.withTag("DeckSyncManager")

    override suspend fun syncPendingOperations(
        account: NextcloudAccount,
        serverBoards: MutableList<Board>?
    ): Result<Int> {
        var synced = 0

        return runCatching {
            // `details = true`: la adopción de gemelos de DATA-20 (stacks) mira `board.stacks`, y sin
            // detalles el servidor los manda vacíos. Con `false`, «Sync All» y la subida en segundo
            // plano —que drenan sin snapshot— duplicaban la columna cuyo POST ya había llegado
            // (medido en el emulador, autopass 2026-10-07).
            val currentServerBoards = serverBoards ?: deckApi.getBoards(details = true)
                .boards
                .map { it.toDomain() }
                .toMutableList()

            synced += syncPendingBoards(currentServerBoards)
            synced += syncPendingStacks(currentServerBoards)
            synced += syncPendingCards()
            synced += syncPendingClones()
            synced += syncPendingLabels()
            synced += syncPendingComments(account)
            synced += syncPendingAssignedUsers()
            synced += syncPendingCardLabels()

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
    }

    private suspend fun syncPendingLabels(): Int {
        var synced = 0

        boardRepository.getPendingCreateLabels().forEach { label ->
            try {
                // Check if we can find the board ID. If the board was also created offline, 
                // it should have been synced by now (syncPendingBoards runs first) 
                // and the label should be associated with the valid board ID.
                // However, BoardRepository.createLabel takes boardId.
                // If the label is associated with a temporary board ID, and that board sync failed,
                // we might have an issue. But syncPendingBoards handles ID replacement.
                // If board sync succeeded, the local board ID is now correct (positive).
                // If board sync failed, the local board ID is still negative.
                // Server won't accept negative board ID.
                
                if (label.boardId < 0) {
                     logger.w { "Skipping label sync for board ${label.boardId} (board not synced yet)" }
                     return@forEach
                }

                val createdDTO = deckApi.createLabel(
                    boardId = label.boardId,
                    title = label.title,
                    color = label.color
                )
                val created = createdDTO.toDomain()
                boardRepository.replacePendingLabel(label.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync label ${label.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateLabels().forEach { label ->
            try {
                if (label.boardId < 0) return@forEach
                
                deckApi.updateLabel(
                    boardId = label.boardId,
                    labelId = label.id,
                    title = label.title,
                    color = label.color
                )
                boardRepository.markLabelAsSynced(label.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update label ${label.id}", e)
            }
        }

        boardRepository.getPendingDeleteLabels().forEach { label ->
            try {
                if (label.boardId < 0) {
                    // If board is local-only and deleted, we just delete the label locally
                    boardRepository.deletePendingLabel(label.id)
                    synced++
                    return@forEach
                }

                deckApi.deleteLabel(
                    boardId = label.boardId,
                    labelId = label.id
                )
                boardRepository.deletePendingLabel(label.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to delete label ${label.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingBoards(serverBoards: MutableList<Board>): Int {
        var synced = 0

        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                // DATA-18: adoptar un tablero del servidor por «mismo título y color» es
                // demasiado alegre.
                //
                // La idea era buena —si la creación llegó al servidor pero se perdió la respuesta,
                // al reintentar hay que adoptar el gemelo en vez de crear un duplicado—, pero
                // título+color identifica fatal: crear un segundo «Personal» del mismo color lo
                // **fusionaba en silencio** con el que ya existía, y lo que el usuario hubiera
                // metido en el suyo se quedaba colgando de un tablero que no era.
                //
                // Ahora sólo se adopta si el tablero local está **vacío**: sin stacks pendientes,
                // no hay nada que perder al apuntar a otro id. Si el usuario creó listas dentro
                // mientras estaba sin cobertura, se crea un tablero nuevo aunque se llame igual —
                // un duplicado se ve y se arregla; una fusión silenciosa no se ve.
                val localHasContent = stackRepository.getPendingCreateStacks(board.id).isNotEmpty()
                val existingServerBoard = if (localHasContent) {
                    null
                } else {
                    serverBoards.firstOrNull {
                        it.title == board.title && it.color == board.color
                    }
                }

                if (existingServerBoard != null) {
                    // Board already exists on server with same title/color
                    // If local board was archived, we need to update the server board too
                    var finalServerBoard = existingServerBoard
                    if (board.archived && !existingServerBoard.archived) {
                        logger.d { "Board ${board.id}: exists on server, but local was archived - archiving server copy" }
                        val updatedDTO = deckApi.updateBoard(
                            boardId = existingServerBoard.id,
                            title = existingServerBoard.title,
                            color = existingServerBoard.color,
                            archived = true
                        )
                        finalServerBoard = updatedDTO.toDomain()
                    }
                    boardRepository.replacePendingBoard(board.id, finalServerBoard)
                    synced++
                } else {
                    val createdDTO = deckApi.createBoard(
                        title = board.title,
                        color = board.color
                    )
                    var created = createdDTO.toDomain()

                    // If the board was archived offline before sync, we need to archive it on server too
                    // The createBoard API doesn't support archived parameter, so we need a follow-up update
                    if (board.archived) {
                        logger.d { "Board ${board.id} was archived offline, updating server to archive it" }
                        val updatedDTO = deckApi.updateBoard(
                            boardId = created.id,
                            title = created.title,
                            color = created.color,
                            archived = true
                        )
                        created = updatedDTO.toDomain()
                    }

                    boardRepository.replacePendingBoard(board.id, created)
                    serverBoards.add(created)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateBoards().forEach { localBoard ->
            try {
                val serverBoard = serverBoards.find { it.id == localBoard.id }

                if (serverBoard != null) {
                    // DATA-21: sólo se descarta la edición local si de verdad hay conflicto.
                    //
                    // Antes bastaba con que el servidor tuviera una fecha posterior para **tirar en
                    // silencio** lo que el usuario había escrito sin cobertura. Y `lastModified` del
                    // tablero se mueve por cualquier actividad —alguien añade una tarjeta, por
                    // ejemplo—, así que se perdía un renombrado por motivos que no tienen nada que
                    // ver con el renombrado. Sin aviso, sin bandeja de conflictos: el nombre volvía
                    // al viejo y el usuario no sabía por qué.
                    //
                    // Ahora se comparan los campos que la edición local toca. Si el servidor los
                    // tiene igual, no hay conflicto y se sube. Deck no tiene la resolución de
                    // conflictos que sí tiene Notes; mientras no la haya, en un choque real se
                    // conserva **lo que el usuario acaba de teclear** —es lo más reciente y lo más
                    // deliberado— y queda un warning en el log. Perder la escritura del usuario en
                    // silencio es peor que pisar un renombrado remoto, que además se ve en las dos
                    // partes y se puede rehacer.
                    val fieldsDiffer = serverBoard.title != localBoard.title ||
                        serverBoard.color != localBoard.color ||
                        serverBoard.archived != localBoard.archived
                    if (serverBoard.lastModified > localBoard.lastModified && !fieldsDiffer) {
                        logger.d { "Board ${localBoard.id}: el servidor cambió, pero no en lo que editó el usuario" }
                        boardRepository.replacePendingBoard(localBoard.id, serverBoard)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            serverBoards[index] = serverBoard
                        }
                        synced++
                    } else {
                        if (serverBoard.lastModified > localBoard.lastModified) {
                            logger.w {
                                "Board ${localBoard.id}: choque real con el servidor; se conserva la " +
                                    "edición del usuario. Hace falta una bandeja de conflictos como la de Notes."
                            }
                        }
                        logger.d { "Board ${localBoard.id}: server unchanged, pushing local changes" }
                        deckApi.updateBoard(
                            boardId = localBoard.id,
                            title = localBoard.title,
                            color = localBoard.color,
                            archived = localBoard.archived
                        )
                        boardRepository.markBoardAsSynced(localBoard.id)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            // O5-P0-2: NO metas `localBoard` en el snapshot del servidor.
                            //
                            // `localBoard` viene de Room vía BoardEntity.toDomain(), que devuelve
                            // labels/acl/stacks VACÍOS (DatabaseDeckMappers.kt:53-54) porque esas
                            // relaciones viven en otras tablas. Este snapshot se pasa después a
                            // mergeAndSaveBoards, que interpreta "vacío" como "el servidor ya no
                            // los tiene" y los BORRA: ACL y labels en saveBoardWithDetails, y los
                            // stacks —con sus cards por cascade— en el barrido de huérfanos.
                            // Resultado: renombrar un tablero sin cobertura lo dejaba VACÍO al
                            // reconectar.
                            //
                            // Solo se transfieren los campos que la edición local cambió, que son
                            // exactamente los que se acaban de subir con updateBoard() arriba. El
                            // resto del tablero se conserva tal y como lo describe el servidor.
                            serverBoards[index] = serverBoard.copy(
                                title = localBoard.title,
                                color = localBoard.color,
                                archived = localBoard.archived
                            )
                        }
                        synced++
                    }
                } else {
                    logger.d { "Board ${localBoard.id}: doesn't exist on server, discarding" }
                    boardRepository.deletePendingBoard(localBoard.id)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${localBoard.id}", e)
            }
        }

        boardRepository.getPendingDeleteBoards().forEach { board ->
            try {
                // If board has negative ID, it was created offline and never synced to server
                // Just delete it locally without calling the API
                if (board.id < 0) {
                    logger.d { "Board ${board.id} has negative ID (offline-created), deleting locally only" }
                    boardRepository.deletePendingBoard(board.id)
                    synced++
                } else {
                    deckApi.deleteBoard(boardId = board.id)
                    boardRepository.deletePendingBoard(board.id)
                    serverBoards.removeAll { it.id == board.id }
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to delete board ${board.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingStacks(serverBoards: List<Board>): Int {
        var synced = 0

        serverBoards.forEach { board ->
            val pendingCreates = stackRepository.getPendingCreateStacks(board.id)
            if (pendingCreates.isNotEmpty()) {
                // DATA-20: adoptar el gemelo en vez de crear un duplicado.
                //
                // Si el POST llegó al servidor pero la respuesta se perdió —timeout, cambio de red,
                // la app muerta— la fila sigue PENDING_CREATE y el siguiente drenaje vuelve a
                // POSTear: la columna aparece DOS VECES. Deck no tiene clave de idempotencia, así
                // que la única defensa es mirar antes si el servidor ya tiene uno igual. Es el
                // mismo patrón que ya usan Notes y Bookmarks.
                //
                // El snapshot del servidor ya trae los stacks (`details=true`), así que no hace
                // falta pedir nada.
                val localStackIds = stackRepository.getLocalStackIds(board.id)
                val adopted = mutableSetOf<Int>()
                pendingCreates.forEach { stack ->
                    try {
                        // Sólo cuenta como gemelo el que NO sea ya una fila local: si no, dos
                        // columnas con el mismo nombre se fusionarían en una.
                        val twin = board.stacks.firstOrNull {
                            it.id !in localStackIds && it.id !in adopted && it.title == stack.title
                        }
                        if (twin != null) {
                            logger.d { "Stack ${stack.id}: el servidor ya tiene '${twin.title}' (${twin.id}), se adopta" }
                            adopted.add(twin.id)
                        }
                        val created = twin ?: deckApi.createStack(
                            boardId = board.id,
                            title = stack.title,
                            order = stack.order
                        ).toDomain()
                        stackRepository.replacePendingStack(stack.id, created)
                        synced++
                    } catch (e: Exception) {
                        logger.e("Failed to sync stack ${stack.id}: ${e.message}", e)
                    }
                }
            }

            stackRepository.getPendingUpdateStacks(board.id).forEach { localStack ->
                try {
                    deckApi.updateStack(
                        boardId = board.id,
                        stackId = localStack.id,
                        title = localStack.title,
                        order = localStack.order
                    )
                    stackRepository.markStackAsSynced(localStack.id)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to update stack ${localStack.id}", e)
                }
            }

            stackRepository.getPendingDeleteStacks(board.id).forEach { stack ->
                try {
                    deckApi.deleteStack(
                        boardId = board.id,
                        stackId = stack.id
                    )
                    stackRepository.deletePendingStack(stack.id)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to delete stack ${stack.id}", e)
                }
            }
        }

        return synced
    }

    private suspend fun syncPendingCards(): Int {
        var synced = 0

        // La que el repositorio está subiendo ahora mismo no es nuestra (ver InFlightCreates).
        val pendingCreateCards = cardRepository.getPendingCreateCards()
            .filterNot { InFlightCreates.isInFlight(InFlightCreates.DECK, it.id) }
        // DATA-20, igual que con los stacks: un POST cuya respuesta se perdió deja la tarjeta
        // PENDING_CREATE y el siguiente drenaje la duplica. Aquí sí hace falta preguntar al
        // servidor, porque el listado de tableros no trae las tarjetas — pero sólo se pregunta si
        // hay algo pendiente, y una vez por tablero.
        val localCardIds = if (pendingCreateCards.isEmpty()) {
            emptySet()
        } else {
            cardRepository.getAllCards().map { it.id }.toSet()
        }
        val serverCardsByBoard = mutableMapOf<Int, List<Card>>()
        val adoptedCardIds = mutableSetOf<Int>()

        pendingCreateCards.forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                val serverCards = serverCardsByBoard.getOrPut(boardId) {
                    try {
                        deckApi.getStacks(boardId = boardId, ifNoneMatch = null)
                            .stacks.flatMap { it.toDomain().cards }
                    } catch (e: Exception) {
                        logger.w(e) { "No se pudo leer el tablero $boardId para deduplicar; se crea sin adopción" }
                        emptyList()
                    }
                }
                val twin = serverCards.firstOrNull {
                    it.id !in localCardIds && it.id !in adoptedCardIds &&
                        it.stackId == card.stackId &&
                        it.title == card.title &&
                        it.description == card.description
                }
                if (twin != null) {
                    logger.d { "Card ${card.id}: el servidor ya tiene '${twin.title}' (${twin.id}), se adopta" }
                    adoptedCardIds.add(twin.id)
                }
                val created = twin ?: deckApi.createCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    title = card.title,
                    type = card.type,
                    description = card.description,
                    order = card.order,
                    duedate = card.duedate
                ).toDomain()
                // QA17-07b-09: el POST de Deck sólo lleva título, tipo, descripción, orden y fecha de
                // vencimiento. Lo demás que se hizo sin red sobre la tarjeta —marcarla hecha,
                // archivarla, color, fecha de inicio— se perdía al subirla (medido). Se queda en la
                // fila y en cola, y la rama UPDATE de aquí abajo lo manda en este mismo drenaje.
                val pendientes = buildSet {
                    if (card.done != null && card.done != created.done) add("done")
                    if (card.archived && !created.archived) add("archived")
                    if (card.color != null && card.color != created.color) add("color")
                    if (card.startdate != null && card.startdate != created.startdate) add("startdate")
                }
                cardRepository.replacePendingCard(
                    card.id,
                    if (pendientes.isEmpty()) created else created.copy(
                        done = card.done ?: created.done,
                        archived = card.archived || created.archived,
                        color = card.color ?: created.color,
                        startdate = card.startdate ?: created.startdate
                    )
                )
                if (pendientes.isNotEmpty()) cardRepository.encolarCampos(created.id, pendientes)
                synced++
            } catch (e: HttpException) {
                // For CREATE operations, only delete if 404 (stack definitely doesn't exist)
                // Keep the card for 403 (might be temporary permission issue) so user can retry
                if (e.statusCode == 404) {
                    logger.d { "Cannot create card ${card.id} - stack doesn't exist (404), removing pending card" }
                    cardRepository.deletePendingCard(card.id)
                } else {
                    logger.e("Failed to sync card ${card.id} (${e.statusCode})", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to sync card ${card.id}", e)
            }
        }

        cardRepository.getPendingUpdateCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                // QA17-07-01: el PUT reemplaza la tarjeta entera, así que subir la fila local entera
                // borraba lo que se hubiera cambiado desde la web mientras no había red (medido: se
                // editó el título sin red y al drenar se perdió la descripción que había puesto otro).
                // Se reenvía la copia del servidor y sólo se pisa lo que el usuario tocó aquí. Sin esa
                // información —filas de una versión anterior— se sube la local, como antes.
                val tocados = cardRepository.getPendingUpdateFields(card.id)
                val servidor = if (tocados.isEmpty()) null else runCatching {
                    deckApi.getCard(boardId, card.stackId, card.id).toDomain()
                }.getOrNull()
                fun <T> suyoOMio(campo: String, mio: T, suyo: T): T =
                    if (servidor == null || campo in tocados) mio else suyo
                deckApi.updateCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id,
                    title = suyoOMio("title", card.title, servidor?.title ?: card.title),
                    description = suyoOMio("description", card.description, servidor?.description ?: card.description),
                    type = card.type,
                    owner = card.owner,
                    order = suyoOMio("order", card.order, servidor?.order ?: card.order),
                    duedate = suyoOMio("duedate", card.duedate, servidor?.duedate),
                    archived = suyoOMio("archived", card.archived, servidor?.archived ?: card.archived),
                    done = suyoOMio("done", card.done, servidor?.done),
                    // DATA-4 / CARD-PUT-001: el PUT de Deck reemplaza la tarjeta entera. Sin estos
                    // dos campos, drenar una edición offline SUBÍA la tarjeta sin color y sin
                    // fecha de inicio, borrándoselos en el servidor a algo que el usuario no había
                    // tocado. Se envían desde la fila local, que es el estado que se está subiendo.
                    color = suyoOMio("color", card.color, servidor?.color),
                    startdate = suyoOMio("startdate", card.startdate, servidor?.startdate)
                )
                cardRepository.markCardAsSynced(card.id)
                synced++
            } catch (e: HttpException) {
                // DATA-5: SOLO el 404 borra. Antes el 403 también, "porque el API de Deck
                // devuelve 403 para tarjetas que no existen" — pero un 403 es igual de probable
                // que sea una pérdida de permiso de escritura en un tablero compartido, y
                // entonces esto BORRA del móvil la tarjeta con el texto que el usuario acababa de
                // escribir, después de que la app le dijera "guardado".
                //
                // La rama de CREATE de este mismo fichero ya lo hace bien y lo dice literalmente:
                // "Keep the card for 403 (might be temporary permission issue) so user can retry".
                // No hay motivo para que UPDATE sea más destructivo que CREATE.
                //
                // Ante la duda, se conserva: una tarjeta que ya no existe en el servidor acabará
                // limpiándose en el siguiente refresco, mientras que el texto perdido no vuelve.
                if (e.statusCode == 404) {
                    logger.d { "Card ${card.id} no longer exists on server (404), removing locally" }
                    cardRepository.deletePendingCard(card.id)
                } else {
                    logger.e("Failed to update card ${card.id} (${e.statusCode}); se conserva pendiente", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to update card ${card.id}", e)
            }
        }

        cardRepository.getPendingDeleteCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                deckApi.deleteCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id
                )
                cardRepository.deletePendingCard(card.id)
                synced++
            } catch (e: HttpException) {
                // 403 Forbidden or 404 Not Found means the card doesn't exist on server
                // (likely already deleted or user lost access), so we can safely delete locally
                if (e.statusCode == 403 || e.statusCode == 404) {
                    logger.d { "Card ${card.id} already deleted on server (${e.statusCode}), removing locally" }
                    cardRepository.deletePendingCard(card.id)
                    synced++
                } else {
                    logger.e("Failed to delete card ${card.id}", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to delete card ${card.id}", e)
            }
        }

        return synced
    }

    /**
     * Drain queued offline copy-card-to-board operations. Each bridge row is replayed against the
     * server (clone + due-date restore + assignee persist) by the repository, which reconciles the
     * optimistic placeholder with the real cloned card. Runs after [syncPendingCards] so a source
     * card created offline in the same pass already has its real server id.
     */
    private suspend fun syncPendingClones(): Int {
        var synced = 0
        cardRepository.getPendingCloneOps().forEach { op ->
            // Defer until the source card and target stack exist on the server: a card or stack
            // created offline still carries a negative temporary id (replacePendingCard repoints
            // the bridge row's sourceCardId once the source create is reconciled).
            if (op.sourceCardId < 0 || op.targetStackId < 0) {
                logger.d { "Deferring clone temp ${op.tempCardId}: source/target not yet synced" }
                return@forEach
            }
            cardRepository.executePendingClone(op)
                .onSuccess { synced++ }
                .onFailure { logger.e("Failed to drain pending clone ${op.tempCardId}", it) }
        }
        return synced
    }

    private suspend fun syncPendingComments(account: NextcloudAccount): Int {
        var synced = 0

        commentRepository.getPendingCreateComments().forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    logger.w { "Skipping comment sync for card ${comment.objectId} (card not synced yet)" }
                    return@forEach
                }

                val createdDto = commentsApi.createComment(
                    cardId = comment.objectId,
                    message = comment.message,
                    parentId = comment.replyTo?.id
                )
                val created = createdDto.toDomain()
                commentRepository.markCommentAsSynced(comment.id, created.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync comment ${comment.id}: ${e.message}", e)
            }
        }

        commentRepository.getPendingUpdateComments().forEach { comment ->
            try {
                if (comment.objectId < 0) return@forEach

                commentsApi.updateComment(
                    cardId = comment.objectId,
                    commentId = comment.id,
                    message = comment.message
                )
                commentRepository.deletePendingComment(comment.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update comment ${comment.id}", e)
            }
        }

        commentRepository.getPendingDeleteComments().forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    commentRepository.deletePendingComment(comment.id)
                    synced++
                    return@forEach
                }

                commentsApi.deleteComment(
                    cardId = comment.objectId,
                    commentId = comment.id
                )
                commentRepository.deletePendingComment(comment.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to delete comment ${comment.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingAssignedUsers(): Int {
        var synced = 0

        // Sync pending user assignments
        cardRepository.getPendingAssignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    logger.w { "Skipping assigned user sync for card ${assignedUser.cardId} (card not synced yet)" }
                    return@forEach
                }

                // El usuario ya está asignado en el servidor (hay fila SYNCED para la misma card y
                // usuario): mandarlo sólo gana un 400 «already assigned», en cada Sync, para siempre.
                // Lo que se quería ya está hecho: se tira la copia de la cola y nada más.
                if (cardRepository.isUserAssignedOnServer(assignedUser.cardId, assignedUser.participant.uid)) {
                    cardRepository.discardPendingAssign(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                    return@forEach
                }

                val boardId = cardRepository.getBoardIdForStack(
                    stackRepository.getStackIdForCard(assignedUser.cardId)
                )
                val stackId = stackRepository.getStackIdForCard(assignedUser.cardId)

                deckApi.assignUser(
                    boardId = boardId,
                    stackId = stackId,
                    cardId = assignedUser.cardId,
                    userId = assignedUser.participant.uid
                )
                cardRepository.markAssignedUserAsSynced(assignedUser.cardId, assignedUser.participant.uid)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync assigned user ${assignedUser.participant.uid} for card ${assignedUser.cardId}", e)
            }
        }

        // Sync pending user unassignments
        cardRepository.getPendingUnassignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    // If card is local-only, just delete locally
                    cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                    return@forEach
                }

                val boardId = cardRepository.getBoardIdForStack(
                    stackRepository.getStackIdForCard(assignedUser.cardId)
                )
                val stackId = stackRepository.getStackIdForCard(assignedUser.cardId)

                deckApi.unassignUser(
                    boardId = boardId,
                    stackId = stackId,
                    cardId = assignedUser.cardId,
                    userId = assignedUser.participant.uid
                )
                cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync unassigned user ${assignedUser.participant.uid} for card ${assignedUser.cardId}", e)
            }
        }

        return synced
    }

    /**
     * Etiquetas puestas o quitadas sin red (QA-A13-05). Mismo patrón que las asignaciones de
     * usuario: lo que el servidor rechaza no se reintenta eternamente, se deja la fila como estaba.
     */
    private suspend fun syncPendingCardLabels(): Int {
        var synced = 0

        cardRepository.getPendingLabelAssignments().forEach { pendiente ->
            try {
                if (pendiente.cardId < 0) {
                    // La tarjeta todavía no existe en el servidor: primero tiene que subir ella.
                    logger.w { "Skipping label sync for card ${pendiente.cardId} (card not synced yet)" }
                    return@forEach
                }
                val stackId = stackRepository.getStackIdForCard(pendiente.cardId)
                deckApi.assignLabel(
                    boardId = cardRepository.getBoardIdForStack(stackId),
                    stackId = stackId,
                    cardId = pendiente.cardId,
                    labelId = pendiente.labelId
                )
                cardRepository.markCardLabelAsSynced(pendiente.cardId, pendiente.labelId)
                synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure()) {
                    // Tablero compartido sin permiso: la etiqueta nunca va a entrar. Se retira de
                    // la cola y de la tarjeta, en vez de reintentarla en cada sync.
                    logger.w(e) { "Server rejected label ${pendiente.labelId}; dropping it" }
                    cardRepository.deletePendingCardLabel(pendiente.cardId, pendiente.labelId)
                } else {
                    logger.e("Failed to sync label ${pendiente.labelId} for card ${pendiente.cardId}", e)
                }
            }
        }

        cardRepository.getPendingLabelRemovals().forEach { pendiente ->
            try {
                if (pendiente.cardId < 0) {
                    cardRepository.deletePendingCardLabel(pendiente.cardId, pendiente.labelId)
                    synced++
                    return@forEach
                }
                val stackId = stackRepository.getStackIdForCard(pendiente.cardId)
                deckApi.removeLabel(
                    boardId = cardRepository.getBoardIdForStack(stackId),
                    stackId = stackId,
                    cardId = pendiente.cardId,
                    labelId = pendiente.labelId
                )
                cardRepository.deletePendingCardLabel(pendiente.cardId, pendiente.labelId)
                synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure()) {
                    // No se puede quitar: la etiqueta sigue en el servidor, así que la fila vuelve
                    // a SYNCED y la tarjeta la enseña otra vez, que es la verdad.
                    logger.w(e) { "Server rejected removing label ${pendiente.labelId}; keeping it" }
                    cardRepository.markCardLabelAsSynced(pendiente.cardId, pendiente.labelId)
                } else {
                    logger.e("Failed to sync label removal ${pendiente.labelId} for card ${pendiente.cardId}", e)
                }
            }
        }

        return synced
    }

    override suspend fun getPendingSyncCount(): Int {
        val pendingBoards = boardRepository.getPendingCreateBoards().size +
                boardRepository.getPendingUpdateBoards().size +
                boardRepository.getPendingDeleteBoards().size

        val allBoards = boardRepository.getPendingCreateBoards() +
                boardRepository.getPendingUpdateBoards() +
                boardRepository.getPendingDeleteBoards()

        var pendingStacks = 0
        allBoards.forEach { board ->
            pendingStacks += stackRepository.getPendingCreateStacks(board.id).size +
                    stackRepository.getPendingUpdateStacks(board.id).size +
                    stackRepository.getPendingDeleteStacks(board.id).size
        }

        val pendingCards = cardRepository.getPendingCreateCards().size +
                cardRepository.getPendingUpdateCards().size +
                cardRepository.getPendingDeleteCards().size

        val pendingLabels = boardRepository.getPendingCreateLabels().size +
                boardRepository.getPendingUpdateLabels().size +
                boardRepository.getPendingDeleteLabels().size

        val pendingComments = commentRepository.getPendingCreateComments().size +
                commentRepository.getPendingUpdateComments().size +
                commentRepository.getPendingDeleteComments().size

        val pendingAssignedUsers = cardRepository.getPendingAssignUsers().size +
                cardRepository.getPendingUnassignUsers().size

        val pendingCardLabels = cardRepository.getPendingLabelAssignments().size +
                cardRepository.getPendingLabelRemovals().size

        val pendingClones = cardRepository.getPendingCloneCardsCount()

        return pendingBoards + pendingStacks + pendingCards + pendingLabels +
                pendingComments + pendingAssignedUsers + pendingClones + pendingCardLabels
    }

    override fun observePendingSyncCount(): Flow<Int> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards(),
            stackRepository.observeAllPendingCreateStacks(),
            stackRepository.observeAllPendingUpdateStacks(),
            stackRepository.observeAllPendingDeleteStacks(),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            boardRepository.observePendingCreateLabels(),
            boardRepository.observePendingUpdateLabels(),
            boardRepository.observePendingDeleteLabels(),
            commentRepository.observePendingCreateComments(),
            commentRepository.observePendingUpdateComments(),
            commentRepository.observePendingDeleteComments(),
            cardRepository.observePendingAssignUsers(),
            cardRepository.observePendingUnassignUsers(),
            cardRepository.observePendingCloneCards(),
            cardRepository.observePendingLabelAssignments(),
            cardRepository.observePendingLabelRemovals()
        ) { arrays: Array<*> ->
            arrays.sumOf { (it as List<*>).size }
        }
    }

    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards(),
            stackRepository.observeAllPendingCreateStacks(),
            stackRepository.observeAllPendingUpdateStacks(),
            stackRepository.observeAllPendingDeleteStacks(),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            boardRepository.observePendingCreateLabels(),
            boardRepository.observePendingUpdateLabels(),
            boardRepository.observePendingDeleteLabels(),
            commentRepository.observePendingCreateComments(),
            commentRepository.observePendingUpdateComments(),
            commentRepository.observePendingDeleteComments(),
            cardRepository.observePendingAssignUsers(),
            cardRepository.observePendingUnassignUsers(),
            cardRepository.observePendingCloneCards(),
            cardRepository.observePendingLabelAssignments(),
            cardRepository.observePendingLabelRemovals()
        ) { arrays: Array<*> ->
            @Suppress("UNCHECKED_CAST")
            val createBoards = arrays[0] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val updateBoards = arrays[1] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val deleteBoards = arrays[2] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val createStacks = arrays[3] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val updateStacks = arrays[4] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val deleteStacks = arrays[5] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val createCards = arrays[6] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val updateCards = arrays[7] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val deleteCards = arrays[8] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val createLabels = arrays[9] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val updateLabels = arrays[10] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val deleteLabels = arrays[11] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val createComments = arrays[12] as List<Comment>
            @Suppress("UNCHECKED_CAST")
            val updateComments = arrays[13] as List<Comment>
            @Suppress("UNCHECKED_CAST")
            val deleteComments = arrays[14] as List<Comment>
            @Suppress("UNCHECKED_CAST")
            val assignUsers = arrays[15] as List<AssignedUser>
            @Suppress("UNCHECKED_CAST")
            val unassignUsers = arrays[16] as List<AssignedUser>
            @Suppress("UNCHECKED_CAST")
            val cloneCards = arrays[17] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val assignLabels = arrays[18] as List<PendingCardLabel>
            @Suppress("UNCHECKED_CAST")
            val unassignLabels = arrays[19] as List<PendingCardLabel>

            buildPendingSyncOperationsList(
                createBoards, updateBoards, deleteBoards,
                createStacks, updateStacks, deleteStacks,
                createCards, updateCards, deleteCards,
                createLabels, updateLabels, deleteLabels,
                createComments, updateComments, deleteComments,
                assignUsers, unassignUsers, cloneCards,
                assignLabels, unassignLabels
            )
        }
    }

    private fun buildPendingSyncOperationsList(
        createBoards: List<Board>,
        updateBoards: List<Board>,
        deleteBoards: List<Board>,
        createStacks: List<Stack>,
        updateStacks: List<Stack>,
        deleteStacks: List<Stack>,
        createCards: List<Card>,
        updateCards: List<Card>,
        deleteCards: List<Card>,
        createLabels: List<Label>,
        updateLabels: List<Label>,
        deleteLabels: List<Label>,
        createComments: List<Comment>,
        updateComments: List<Comment>,
        deleteComments: List<Comment>,
        assignUsers: List<AssignedUser>,
        unassignUsers: List<AssignedUser>,
        cloneCards: List<Card>,
        assignLabels: List<PendingCardLabel>,
        unassignLabels: List<PendingCardLabel>
    ): List<PendingSyncOperation> {
        val operations = mutableListOf<PendingSyncOperation>()

        createBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_create_${board.id}",
                    type = PendingSyncOperationType.BOARD_CREATE,
                    title = "Create board: ${board.title}",
                    description = "Creating new board",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        updateBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_update_${board.id}",
                    type = PendingSyncOperationType.BOARD_UPDATE,
                    title = "Update board: ${board.title}",
                    description = "Saving changes to board",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        deleteBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_delete_${board.id}",
                    type = PendingSyncOperationType.BOARD_DELETE,
                    title = "Delete board: ${board.title}",
                    description = "Removing board from server",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        createStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_create_${stack.id}",
                    type = PendingSyncOperationType.STACK_CREATE,
                    title = "Stack: ${stack.title}",
                    description = "Creating new stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        updateStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_update_${stack.id}",
                    type = PendingSyncOperationType.STACK_UPDATE,
                    title = "Stack: ${stack.title}",
                    description = "Updating stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        deleteStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_delete_${stack.id}",
                    type = PendingSyncOperationType.STACK_DELETE,
                    title = "Stack: ${stack.title}",
                    description = "Deleting stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        createCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_create_${card.id}",
                    type = PendingSyncOperationType.CARD_CREATE,
                    title = "Create card: ${card.title}",
                    description = "Creating new card",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        updateCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_update_${card.id}",
                    type = PendingSyncOperationType.CARD_UPDATE,
                    title = "Update card: ${card.title}",
                    description = "Saving changes to card",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        deleteCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_delete_${card.id}",
                    type = PendingSyncOperationType.CARD_DELETE,
                    title = "Delete card: ${card.title}",
                    description = "Removing card from server",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        cloneCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_clone_${card.id}",
                    type = PendingSyncOperationType.CARD_CLONE,
                    title = "Copy card: ${card.title}",
                    description = "Copying card to another board",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        createLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_create_${label.id}",
                    type = PendingSyncOperationType.LABEL_CREATE,
                    title = "Create label: ${label.title}",
                    description = "Creating new label",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        updateLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_update_${label.id}",
                    type = PendingSyncOperationType.LABEL_UPDATE,
                    title = "Update label: ${label.title}",
                    description = "Saving changes to label",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        deleteLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_delete_${label.id}",
                    type = PendingSyncOperationType.LABEL_DELETE,
                    title = "Delete label: ${label.title}",
                    description = "Removing label from server",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        createComments.forEach { comment ->
            operations.add(
                PendingSyncOperation(
                    id = "comment_create_${comment.id}",
                    type = PendingSyncOperationType.COMMENT_CREATE,
                    title = "Create comment",
                    description = comment.message.take(50),
                    entityId = comment.id,
                    timestamp = 0L
                )
            )
        }

        updateComments.forEach { comment ->
            operations.add(
                PendingSyncOperation(
                    id = "comment_update_${comment.id}",
                    type = PendingSyncOperationType.COMMENT_UPDATE,
                    title = "Update comment",
                    description = comment.message.take(50),
                    entityId = comment.id,
                    timestamp = 0L
                )
            )
        }

        deleteComments.forEach { comment ->
            operations.add(
                PendingSyncOperation(
                    id = "comment_delete_${comment.id}",
                    type = PendingSyncOperationType.COMMENT_DELETE,
                    title = "Delete comment",
                    description = comment.message.take(50),
                    entityId = comment.id,
                    timestamp = 0L
                )
            )
        }

        assignUsers.forEach { assignedUser ->
            operations.add(
                PendingSyncOperation(
                    id = userAssignmentOperationId(
                        PendingSyncOperationType.USER_ASSIGN, assignedUser.cardId, assignedUser.participant.uid
                    ),
                    type = PendingSyncOperationType.USER_ASSIGN,
                    title = "Assign user",
                    description = assignedUser.participant.displayname ?: assignedUser.participant.uid,
                    entityId = assignedUser.cardId,
                    timestamp = 0L
                )
            )
        }

        unassignUsers.forEach { assignedUser ->
            operations.add(
                PendingSyncOperation(
                    id = userAssignmentOperationId(
                        PendingSyncOperationType.USER_UNASSIGN, assignedUser.cardId, assignedUser.participant.uid
                    ),
                    type = PendingSyncOperationType.USER_UNASSIGN,
                    title = "Unassign user",
                    description = assignedUser.participant.displayname ?: assignedUser.participant.uid,
                    entityId = assignedUser.cardId,
                    timestamp = 0L
                )
            )
        }

        assignLabels.forEach { pendiente ->
            operations.add(
                PendingSyncOperation(
                    id = cardLabelOperationId(
                        PendingSyncOperationType.LABEL_ASSIGN, pendiente.cardId, pendiente.labelId
                    ),
                    type = PendingSyncOperationType.LABEL_ASSIGN,
                    title = "Add label: ${pendiente.labelTitle}",
                    description = pendiente.cardTitle,
                    entityId = pendiente.cardId,
                    timestamp = 0L
                )
            )
        }

        unassignLabels.forEach { pendiente ->
            operations.add(
                PendingSyncOperation(
                    id = cardLabelOperationId(
                        PendingSyncOperationType.LABEL_UNASSIGN, pendiente.cardId, pendiente.labelId
                    ),
                    type = PendingSyncOperationType.LABEL_UNASSIGN,
                    title = "Remove label: ${pendiente.labelTitle}",
                    description = pendiente.cardTitle,
                    entityId = pendiente.cardId,
                    timestamp = 0L
                )
            )
        }

        return operations.sortedByDescending { it.timestamp }
    }
}
