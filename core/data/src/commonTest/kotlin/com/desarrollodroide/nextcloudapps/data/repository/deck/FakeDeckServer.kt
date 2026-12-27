package com.desarrollodroide.nextcloudapps.data.repository.deck

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * A Deck server that remembers, for the tests in which the device and somebody else change the same things.
 *
 * It answers as the real one (Deck 1.18 on Nextcloud 35), also where it surprises: what was deleted is a 403 and not a
 * 404, a card or a list that was deleted comes back with a `PUT`, a card can be created in a list that was deleted, the
 * `PUT` of a card moves it to the list of the address, and archiving what is archived is a 500.
 */
class FakeDeckServer : DeckApi, DeckCommentsApi {

    class SBoard(val id: Int, var title: String, var color: String, var archived: Boolean = false) {
        var deletedAt = 0
        var lastModified = 0
    }

    class SStack(val id: Int, val boardId: Int, var title: String, var order: Int) {
        var deleted = false
    }

    class SCard(val id: Int, var stackId: Int, var title: String, var description: String) {
        var order = 0
        var archived = false
        var done: String? = null
        var duedate: String? = null
        var color: String? = null
        var startdate: String? = null
        var deleted = false
        var lastModified = 0
        var createdAt = 0
        val labels = linkedSetOf<Int>()
        val users = linkedSetOf<String>()
    }

    class SLabel(val id: Int, val boardId: Int, var title: String, var color: String)
    class SComment(val id: Int, val cardId: Int, var message: String, val parentId: Int?, val createdAt: Int)

    val boards = linkedMapOf<Int, SBoard>()
    val stacks = linkedMapOf<Int, SStack>()
    val cards = linkedMapOf<Int, SCard>()
    val labels = linkedMapOf<Int, SLabel>()
    val comments = linkedMapOf<Int, SComment>()

    /** The clock of the server, in seconds. */
    var now = 1_800_000_000
    private var lastId = 0
    fun nextId() = ++lastId

    /** Before the server does what it is asked for: throwing here is a request that never arrived. */
    var before: suspend () -> Unit = {}

    /** A card and a board that this account can only read. */
    var refusedCard: Int? = null
    var refusedBoard: Int? = null

    /** This account can look at everything and change nothing. */
    var isReadOnly = false

    /** Asked for each change: whether this one is refused. */
    var refusing: () -> Boolean = { isReadOnly }

    /** How many times it has been asked for something. */
    var requests = 0

    /** The real one only gives it for the boards. */
    var listsHaveEtag = false

    /** How many things have changed. Whoever changes something without asking for it has to count it too. */
    var changes = 0

    /** How many times a card has been changed with a `PUT`. */
    var cardChanges = 0

    /** After it has done it: throwing here is an answer that got lost. */
    var afterwards: suspend () -> Unit = {}

    /** Throws if whoever asks is not there any more: see `DeckPhone`. */
    var connection: () -> Unit = {}

    private suspend fun <T> call(block: () -> T): T {
        connection()
        requests++
        before()
        connection()
        val answer = block()
        afterwards()
        connection()
        return answer
    }

    private suspend fun <T> change(block: () -> T): T = call {
        if (refusing()) refuse(403, "Permission denied")
        block().also { changes++ }
    }

    private fun refuse(status: Int, why: String): Nothing = throw HttpException(status, why)

    fun visibleStacks(boardId: Int) = stacks.values.filter { it.boardId == boardId && !it.deleted }
    fun boardOf(card: SCard) = boards.getValue(stacks.getValue(card.stackId).boardId)

    /** On the board that anybody sees when opening it. */
    fun isVisible(card: SCard): Boolean {
        val stack = stacks.getValue(card.stackId)
        return !card.deleted && !stack.deleted && boards.getValue(stack.boardId).deletedAt == 0
    }

    private fun board(id: Int): SBoard =
        boards[id]?.takeIf { it.deletedAt == 0 } ?: refuse(403, "Permission denied")

    private fun card(id: Int): SCard {
        val card = cards[id] ?: refuse(403, "Permission denied")
        if (card.deleted) refuse(403, "Card is deleted")
        board(stacks.getValue(card.stackId).boardId)
        return card
    }

    private fun stackOf(boardId: Int, id: Int): SStack {
        board(boardId)
        return stacks[id] ?: refuse(403, "Permission denied")
    }

    private fun owner(uid: String) = OwnerDTO(primaryKey = uid, uid = uid, displayname = uid)

    private fun SLabel.dto() = LabelDTO(id = id, title = title, color = color, boardId = boardId)

    private fun SCard.dto() = CardDTO(
        id = id, title = title, description = description, stackId = stackId, lastModified = lastModified,
        createdAt = createdAt, labels = labels.map { this@FakeDeckServer.labels.getValue(it).dto() },
        assignedUsers = users.map { AssignedUserDTO(id = id * 100 + it.length, participant = owner(it), cardId = id) },
        owner = owner("ana"), order = order, archived = archived, done = done, duedate = duedate, color = color,
        startdate = startdate
    )

    /** It gives the dates back in its own way. */
    private fun String?.asWritten() = this?.replace("Z", "+00:00")

    /** Another one after each change, also after one that leaves everything as it was. */
    private fun etagOf(ifNoneMatch: String?): String {
        val etag = changes.toString()
        if (etag == ifNoneMatch) throw NotModifiedException("Not modified")
        return etag
    }

    private fun SStack.dto(cards: List<SCard> = emptyList()) = StackDTO(
        id = id, title = title, boardId = boardId, lastModified = 1, cards = cards.map { it.dto() }, order = order
    )

    private fun SBoard.dto() = BoardDTO(
        id = id, title = title, owner = owner("ana"), color = color, archived = archived,
        labels = this@FakeDeckServer.labels.values.filter { it.boardId == id }.map { it.dto() },
        stacks = visibleStacks(id).map { it.dto() }, deletedAt = deletedAt, lastModified = lastModified
    )

    // ── Boards ──

    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?) =
        call { boards.values.map { it.dto() }.let { BoardsResponse(it, etagOf(ifNoneMatch)) } }

    override suspend fun createBoard(title: String, color: String) = change {
        val board = SBoard(nextId(), title, color).also { it.lastModified = now }
        boards[board.id] = board
        // The answer comes without its date.
        board.dto().copy(lastModified = 0)
    }

    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?) = call { board(boardId).dto() }

    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?) = change {
        board(boardId).also {
            it.title = title!!
            it.color = color!!
            it.archived = archived!!
            it.lastModified = now
        }.dto()
    }

    override suspend fun deleteBoard(boardId: Int) = change {
        if (boardId == refusedBoard) refuse(403, "Permission denied")
        board(boardId).deletedAt = now
    }

    // ── Lists ──

    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?) = call {
        board(boardId)
        val stacks = visibleStacks(boardId).map { stack ->
            stack.dto(cards.values.filter { it.stackId == stack.id && !it.deleted && !it.archived })
        }
        StacksResponse(stacks, if (listsHaveEtag) etagOf(ifNoneMatch) else null)
    }

    override suspend fun getArchivedStacks(boardId: Int) = call {
        board(boardId)
        visibleStacks(boardId).map { stack ->
            stack.dto(cards.values.filter { it.stackId == stack.id && !it.deleted && it.archived })
        }
    }

    override suspend fun createStack(boardId: Int, title: String, order: Int?) = change {
        board(boardId)
        SStack(nextId(), boardId, title, order ?: 999).also { stacks[it.id] = it }.dto()
    }

    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?) = change {
        stackOf(boardId, stackId).also {
            it.title = title!!
            it.order = order!!
            it.deleted = false
        }.dto()
    }

    override suspend fun deleteStack(boardId: Int, stackId: Int) = change { stackOf(boardId, stackId).deleted = true }

    // ── Cards ──

    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?) =
        call { card(cardId).dto() }

    override suspend fun createCard(
        boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?
    ) = change {
        stackOf(boardId, stackId)
        SCard(nextId(), stackId, title, description.orEmpty()).also {
            it.order = order ?: 999
            it.duedate = duedate.asWritten()
            it.lastModified = now
            it.createdAt = now
            cards[it.id] = it
        }.dto()
    }

    override suspend fun updateCard(
        boardId: Int, stackId: Int, cardId: Int, title: String?, description: String?, type: String?, owner: String?,
        order: Int?, duedate: String?, archived: Boolean?, done: String?, color: String?, startdate: String?
    ) = change {
        stackOf(boardId, stackId)
        val card = cards[cardId]?.takeIf { cardId != refusedCard } ?: refuse(403, "Permission denied")
        cardChanges++
        if (card.archived && archived == true) refuse(500, "Operation not allowed. This card is archived.")
        card.also {
            it.stackId = stackId
            it.title = title!!
            it.description = description.orEmpty()
            it.order = order ?: 0
            it.duedate = duedate.asWritten()
            it.archived = archived ?: it.archived
            it.done = done
            it.color = color
            it.startdate = startdate
            it.deleted = false
            it.lastModified = now
        }.dto()
    }

    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) = change { card(cardId).deleted = true }

    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?) = change {
        val card = card(cardId)
        if (card.archived) refuse(500, "Operation not allowed. This card is archived.")
        val target = stackOf(boardId, newStackId ?: stackId)
        card.stackId = target.id
        card.lastModified = now
        val inOrder = cards.values.filter { it.stackId == target.id && !it.deleted && !it.archived && it !== card }
            .sortedBy { it.order }.toMutableList()
        inOrder.add(order.coerceIn(0, inOrder.size), card)
        inOrder.forEachIndexed { index, it -> it.order = index }
        inOrder.map { it.dto() }
    }

    override suspend fun cloneCard(cardId: Int, targetStackId: Int) = change {
        val source = card(cardId)
        SCard(nextId(), targetStackId, source.title, source.description).also {
            it.labels += source.labels.filter { label -> labels[label]?.boardId == stacks[targetStackId]?.boardId }
            it.lastModified = now
            it.createdAt = now
            cards[it.id] = it
        }.dto()
    }

    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = change {
        if (!card(cardId).users.add(userId)) refuse(400, "The user is already assigned to the card")
        AssignedUserDTO(id = nextId(), participant = owner(userId), cardId = cardId)
    }

    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = change {
        if (!card(cardId).users.remove(userId)) refuse(404, "Assignment not found")
    }

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = change {
        val card = card(cardId)
        if (card.archived) refuse(500, "Operation not allowed. This card is archived.")
        if (labelId !in labels) refuse(403, "Permission denied")
        card.labels += labelId
    }

    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = change {
        val card = card(cardId)
        if (card.archived) refuse(500, "Operation not allowed. This card is archived.")
        if (labelId !in labels) refuse(403, "Permission denied")
        card.labels -= labelId
    }

    // ── Labels ──

    private fun requireUnique(boardId: Int, title: String, except: Int? = null) {
        if (labels.values.any { it.boardId == boardId && it.title == title && it.id != except }) {
            refuse(400, "title must be unique")
        }
    }

    override suspend fun createLabel(boardId: Int, title: String, color: String) = change {
        board(boardId)
        requireUnique(boardId, title)
        SLabel(nextId(), boardId, title, color).also { labels[it.id] = it }.dto()
    }

    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?) = change {
        board(boardId)
        val label = labels[labelId] ?: refuse(403, "Permission denied")
        requireUnique(boardId, title!!, except = labelId)
        label.also {
            it.title = title
            it.color = color!!
        }.dto()
    }

    override suspend fun deleteLabel(boardId: Int, labelId: Int) = change { dropLabel(boardId, labelId) }

    fun dropLabel(boardId: Int, labelId: Int) {
        board(boardId)
        if (labels.remove(labelId) == null) refuse(403, "Permission denied")
        cards.values.forEach { it.labels -= labelId }
    }

    // ── Comments ──

    @OptIn(ExperimentalTime::class)
    private fun SComment.dto(): CommentDTO = CommentDTO(
        id = id, objectId = cardId, message = message, actorId = "ana", actorType = "users", actorDisplayName = "Ana",
        creationDateTime = Instant.fromEpochSeconds(createdAt.toLong()).toString(),
        replyTo = parentId?.let { comments[it] }?.dto()
    )

    override suspend fun getComments(cardId: Int, limit: Int, offset: Int) = call {
        card(cardId)
        comments.values.filter { it.cardId == cardId }.drop(offset).take(limit).map { it.dto() }
    }

    override suspend fun createComment(cardId: Int, message: String, parentId: Int?) = change {
        card(cardId)
        if (parentId != null && parentId !in comments) refuse(400, "Invalid parent")
        SComment(nextId(), cardId, message.trim(), parentId, createdAt = now).also { comments[it.id] = it }.dto()
    }

    override suspend fun updateComment(cardId: Int, commentId: Int, message: String) = change {
        (comments[commentId] ?: refuse(404, "Not found")).also { it.message = message }.dto()
    }

    override suspend fun deleteComment(cardId: Int, commentId: Int) = change {
        if (comments.remove(commentId) == null) refuse(404, "Not found")
    }

    // ── What the queue does not use ──

    override suspend fun cloneBoard(
        boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean,
        moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean
    ): BoardDTO = throw NotImplementedError()
    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun addAcl(
        boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean,
        permissionManage: Boolean
    ): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(
        boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?
    ): AclRuleDTO = throw NotImplementedError()
}
