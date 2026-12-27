package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.ktor.unauthorizedMeansNotAllowed
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AddAclRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignUserRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CloneBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CloneCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateStackRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ReorderCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.TransferBoardOwnerRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateAclRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateStackRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.toRequestJson
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json

internal class KtorDeckApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : DeckApi {

    private val logger = Logger.withTag("KtorDeckApi")

    private val requests = NextcloudRequests(httpClient, sessionProvider, API_BASE_PATH, logger)

    private val ocsRequests = NextcloudRequests(httpClient, sessionProvider, OCS_API_PATH, logger, isOcs = true)

    /** What is not in the API but in the web. The OCS header is what bypasses its CSRF check. */
    private val webRequests = NextcloudRequests(httpClient, sessionProvider, WEB_PATH, logger, isOcs = true)

    private companion object {
        const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
        const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.1"
        const val WEB_PATH = "/index.php/apps/deck"
    }

    private fun card(boardId: Int, stackId: Int, cardId: Int) = "/boards/$boardId/stacks/$stackId/cards/$cardId"

    private val HttpResponse.etag: String? get() = headers[HttpHeaders.ETag]?.trim()

    private fun normalizeEtag(etag: String): String {
        val trimmed = etag.trim()
        if (trimmed.isEmpty()) return trimmed

        val isWeak = trimmed.startsWith("W/", ignoreCase = true)
        val value = if (isWeak) trimmed.substring(2) else trimmed
        val cleaned = value.trim().trim('"')
        val quoted = "\"$cleaned\""
        return if (isWeak) "W/$quoted" else quoted
    }

    // Board operations
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): BoardsResponse {
        val response = requests.send("fetch boards", HttpMethod.Get, "/boards") {
            header("OCS-APIRequest", "true")
            header(HttpHeaders.IfModifiedSince, modifiedSince)
            header(HttpHeaders.IfNoneMatch, ifNoneMatch)
            if (details) parameter("details", true)
        }
        return BoardsResponse(boards = response.decode(json), etag = response.etag)
    }

    override suspend fun createBoard(title: String, color: String): BoardDTO =
        requests.send("create board", HttpMethod.Post, "/boards", saysWhy = true) {
            setBody(CreateBoardRequestDTO(title = title, color = color))
        }.decode(json)

    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO =
        requests.send("fetch board", HttpMethod.Get, "/boards/$boardId") {
            header(HttpHeaders.IfNoneMatch, ifNoneMatch?.let(::normalizeEtag))
        }.decode(json)

    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO =
        requests.send("update board", HttpMethod.Put, "/boards/$boardId") {
            setBody(UpdateBoardRequestDTO(title = title, color = color, archived = archived))
        }.decode(json)

    override suspend fun deleteBoard(boardId: Int) {
        requests.send("delete board", HttpMethod.Delete, "/boards/$boardId")
    }

    override suspend fun cloneBoard(
        boardId: Int,
        withCards: Boolean,
        withAssignments: Boolean,
        withLabels: Boolean,
        withDueDate: Boolean,
        moveCardsToLeftStack: Boolean,
        restoreArchivedCards: Boolean
    ): BoardDTO =
        webRequests.send("clone board", HttpMethod.Post, "/boards/$boardId/clone", saysWhy = true) {
            setBody(
                CloneBoardRequestDTO(
                    withCards = withCards,
                    withAssignments = withAssignments,
                    withLabels = withLabels,
                    withDueDate = withDueDate,
                    moveCardsToLeftStack = moveCardsToLeftStack,
                    restoreArchivedCards = restoreArchivedCards
                )
            )
        }.decode(json)

    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) {
        try {
            webRequests.send(
                "transfer board ownership", HttpMethod.Put, "/boards/$boardId/transferOwner", saysWhy = true
            ) {
                unauthorizedMeansNotAllowed()
                setBody(TransferBoardOwnerRequestDTO(newOwner = newOwner))
            }
        } catch (e: HttpException) {
            // A 401 here does not mean "your session expired", it means "you are not the owner".
            if (e.statusCode != HttpStatusCode.Unauthorized.value) throw e
            throw NotPossibleException(UiMessage.TRANSFER_NEEDS_OWNER)
        }
    }

    // Permissions of a board
    override suspend fun addAcl(
        boardId: Int,
        type: Int,
        participant: String,
        permissionEdit: Boolean,
        permissionShare: Boolean,
        permissionManage: Boolean
    ): AclRuleDTO =
        requests.send("add ACL rule", HttpMethod.Post, "/boards/$boardId/acl") {
            setBody(
                AddAclRequestDTO(
                    type = type,
                    participant = participant,
                    permissionEdit = permissionEdit,
                    permissionShare = permissionShare,
                    permissionManage = permissionManage
                )
            )
        }.decode(json)

    override suspend fun updateAcl(
        boardId: Int,
        aclId: Int,
        permissionEdit: Boolean?,
        permissionShare: Boolean?,
        permissionManage: Boolean?
    ): AclRuleDTO =
        requests.send("update ACL rule", HttpMethod.Put, "/boards/$boardId/acl/$aclId") {
            setBody(
                UpdateAclRequestDTO(
                    permissionEdit = permissionEdit,
                    permissionShare = permissionShare,
                    permissionManage = permissionManage
                )
            )
        }.decode(json)

    override suspend fun deleteAcl(boardId: Int, aclId: Int) {
        requests.send("delete ACL rule", HttpMethod.Delete, "/boards/$boardId/acl/$aclId")
    }

    // Stack operations
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse {
        val response = requests.send("fetch stacks", HttpMethod.Get, "/boards/$boardId/stacks") {
            header(HttpHeaders.IfNoneMatch, ifNoneMatch?.let(::normalizeEtag))
        }
        return StacksResponse(stacks = response.decode(json), etag = response.etag)
    }

    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> =
        requests.send("fetch archived stacks", HttpMethod.Get, "/boards/$boardId/stacks/archived").decode(json)

    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO =
        requests.send("create stack", HttpMethod.Post, "/boards/$boardId/stacks") {
            setBody(CreateStackRequestDTO(title = title, order = order ?: 999))
        }.decode(json)

    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO =
        requests.send("update stack", HttpMethod.Put, "/boards/$boardId/stacks/$stackId") {
            setBody(UpdateStackRequestDTO(title = title, order = order))
        }.decode(json)

    override suspend fun deleteStack(boardId: Int, stackId: Int) {
        requests.send("delete stack", HttpMethod.Delete, "/boards/$boardId/stacks/$stackId")
    }

    // Card operations
    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO =
        requests.send("fetch card", HttpMethod.Get, card(boardId, stackId, cardId)).decode(json)

    override suspend fun createCard(
        boardId: Int,
        stackId: Int,
        title: String,
        type: String,
        description: String?,
        order: Int?,
        duedate: String?
    ): CardDTO =
        requests.send("create card", HttpMethod.Post, "/boards/$boardId/stacks/$stackId/cards") {
            setBody(
                CreateCardRequestDTO(
                    title = title,
                    type = type,
                    order = order ?: 999,
                    description = description,
                    duedate = duedate
                )
            )
        }.decode(json)

    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO =
        // The clone endpoint returns a BARE CardDTO (not OCS-wrapped) — the web client
        // reads response.data directly, not response.data.ocs.data.
        ocsRequests.send("clone card $cardId", HttpMethod.Post, "/cards/$cardId/clone") {
            setBody(CloneCardRequestDTO(targetStackId = targetStackId))
        }.decode(json)

    override suspend fun updateCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        title: String?,
        description: String?,
        type: String?,
        owner: String?,
        order: Int?,
        duedate: String?,
        archived: Boolean?,
        done: String?,
        color: String?,
        startdate: String?
    ): CardDTO {
        val card = UpdateCardRequestDTO(
            title = title,
            description = description,
            type = type,
            owner = owner,
            order = order,
            duedate = duedate,
            archived = archived,
            done = done,
            color = color,
            startdate = startdate
        )
        return requests.send("update card", HttpMethod.Put, card(boardId, stackId, cardId)) {
            // With an explicit `color` even when null: see `toRequestJson`.
            setBody(card.toRequestJson(json))
        }.decode(json)
    }

    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) {
        requests.send("delete card", HttpMethod.Delete, card(boardId, stackId, cardId))
    }

    override suspend fun reorderCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int?
    ): List<CardDTO> {
        val targetStackId = newStackId ?: stackId
        // Decode straight into CardDTO. The reorder endpoint returns `owner` as a plain string instead of an
        // object, which `OwnerDTOSerializer` already handles transparently. A separate response DTO would only
        // invite field drift: any field missing from it (`color`, for example) would be nulled for every card
        // in the response when the repository writes them back to Room.
        return requests.send(
            "reorder card", HttpMethod.Put, "${card(boardId, targetStackId, cardId)}/reorder", saysWhy = true
        ) {
            setBody(ReorderCardRequestDTO(order = order, stackId = targetStackId))
        }.decode(json)
    }

    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO =
        requests.send("assign user", HttpMethod.Put, "${card(boardId, stackId, cardId)}/assignUser") {
            setBody(AssignUserRequestDTO(userId = userId))
        }.decode(json)

    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) {
        requests.send("unassign user", HttpMethod.Put, "${card(boardId, stackId, cardId)}/unassignUser") {
            setBody(AssignUserRequestDTO(userId = userId))
        }
    }

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        requests.send("assign label", HttpMethod.Put, "${card(boardId, stackId, cardId)}/assignLabel") {
            setBody(AssignLabelRequestDTO(labelId = labelId))
        }
    }

    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        requests.send("remove label", HttpMethod.Put, "${card(boardId, stackId, cardId)}/removeLabel") {
            setBody(AssignLabelRequestDTO(labelId = labelId))
        }
    }

    // Label operations
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO =
        requests.send("create label", HttpMethod.Post, "/boards/$boardId/labels") {
            setBody(CreateLabelRequestDTO(title = title, color = color))
        }.decode(json)

    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO =
        requests.send("update label", HttpMethod.Put, "/boards/$boardId/labels/$labelId") {
            setBody(UpdateLabelRequestDTO(title = title, color = color))
        }.decode(json)

    override suspend fun deleteLabel(boardId: Int, labelId: Int) {
        requests.send("delete label", HttpMethod.Delete, "/boards/$boardId/labels/$labelId", saysWhy = true)
    }
}
