package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.russhwolf.settings.MapSettings
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

/**
 * The device and somebody else change the same boards at random while the network fails. In the end both have to show
 * the same, with nothing twice, nothing waiting forever, and each thing as the last one who wrote it left it.
 *
 */
class DeckChaosTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")

    @BeforeTest
    fun quiet() = Logger.setMinSeverity(Severity.Assert)

    @AfterTest
    fun talkAgain() = Logger.setMinSeverity(Severity.Verbose)

    /** Each thing carries a word of its own at the start of its title, so it is known on both sides whatever its id. */
    private fun nameOf(title: String) = title.substringBefore(' ')

    private inner class World(seed: Int) {
        val random = Random(seed)
        val server = FakeDeckServer()
        val db = FakeDeckDatabase()
        val store = db.store
        private val settings = MapSettings()
        val boards =
            BoardRepositoryImpl(server, StubActivityApi(), db, settings, inTransaction = { it() }) { server.now.toLong() }
        val stacks = StackRepositoryImpl(server, db, settings, inTransaction = { it() })
        val cards = CardRepositoryImpl(server, db, inTransaction = { it() }) { server.now.toLong() }
        val comments = CommentRepositoryImpl(server, db.commentDao())
        val queue = DeckSyncManager(server, server, boards, stacks, cards, comments)
        private val manageBoards = ManageBoardUseCase(boards, queue)

        val log = mutableListOf<String>()
        private var words = 0
        private fun word(prefix: String) = "$prefix${++words}"

        /** What each field has to say in the end, by the name of the thing. Without what both wrote at once. */
        val expected = mutableMapOf<Pair<String, String>, String?>()
        /** Created here, so they have to be on the server once. */
        val created = mutableSetOf<String>()
        /** Deleted by somebody, or inside something that was. */
        val gone = mutableSetOf<String>()
        val deletedHere = mutableSetOf<String>()
        val copies = mutableMapOf<String, Int>()
        val lostCopies = mutableSetOf<String>()
        val copiedAsNotSeen = mutableSetOf<String>()
        /** Renamed by somebody before the device knew that it had been created: it cannot tell that it is the same. */
        val renamedTooSoon = mutableSetOf<String>()
        /** The same with comments. */
        val editedTooSoon = mutableSetOf<String>()
        /** The board where each thing was created. */
        val boardOf = mutableMapOf<String, String>()

        private var offline = false

        // ── What is on the screen ──

        fun boardsHere() =
            store.boards.values.filter { it.syncStatus != SyncStatus.PENDING_DELETE && it.deletedAt == 0 }
        fun stacksHere() = store.stacks.values.filter { stack ->
            stack.syncStatus != SyncStatus.PENDING_DELETE && boardsHere().any { it.id == stack.boardId }
        }
        fun cardsHere() = store.cards.values.filter { card ->
            card.syncStatus != SyncStatus.PENDING_DELETE && !card.archived && stacksHere().any { it.id == card.stackId }
        }
        private fun editableCard() = cardsHere()
            .filter { it.syncStatus != SyncStatus.PENDING_CLONE && nameOf(it.title) !in copies }
            .randomOrNull(random)
        private fun CardEntity.boardId() = store.stacks.getValue(stackId).boardId

        private fun cardsThere() = server.cards.values.filter { server.isVisible(it) }
        private fun stacksThere() =
            server.boards.values.filter { it.deletedAt == 0 }.flatMap { server.visibleStacks(it.id) }

        // ── Who wrote what ──

        /** On something that somebody had deleted, only what was typed in a card counts. The rest goes with it. */
        private fun hereWrote(name: String, field: String, value: String?) {
            val isCard = server.cards.values.any { nameOf(it.title) == name } ||
                store.cards.values.any { nameOf(it.title) == name }
            val isText = isCard && (field == "title" || field == "description")
            if (name !in gone || isText) expected[name to field] = value
            // The server took it at once, in a list that somebody had deleted, and says nothing.
            val local = store.cards.values.find { nameOf(it.title) == name && it.syncStatus == SyncStatus.SYNCED }
            if (local != null && server.cards[local.id]?.let { server.isVisible(it) } == false) forget(name)
        }

        /** The server may have it already without the device knowing, and then the name does not say that it is it. */
        private fun renamedHere(name: String, before: SyncStatus) {
            if (before == SyncStatus.PENDING_CREATE) renamedTooSoon += name
        }

        /** If the same field is waiting here, both have written it and either may stay. */
        private fun thereWrote(name: String, field: String, value: String?, waiting: Boolean) {
            val local = store.cards.values.find { nameOf(it.title) == name }
            if (local != null && local.syncStatus == SyncStatus.PENDING_CREATE) renamedTooSoon += name
            if (name in gone) expected.remove(name to field)
            if (name in gone) return
            if (waiting || name in deletedHere) expected.remove(name to field) else expected[name to field] = value
        }

        private fun isWaiting(card: FakeDeckServer.SCard, field: String): Boolean {
            val local = store.cards.values.find { nameOf(it.title) == nameOf(card.title) } ?: return true
            val fields = local.pendingFields
            return local.syncStatus != SyncStatus.SYNCED && (fields == null || field in fields.split(","))
        }

        private fun renamedThere(name: String, title: String, statusHere: SyncStatus?) {
            if (statusHere == null || statusHere == SyncStatus.PENDING_CREATE) renamedTooSoon += name
            thereWrote(name, "title", title, waiting = statusHere != SyncStatus.SYNCED)
        }

        /** A board takes with it what was still being put in it. */
        fun forgetWhatWasInDeletedBoards() = boardOf.filterValues { it in gone }.keys.forEach { forget(it) }

        private fun forget(name: String) {
            gone += name
            expected.keys.removeAll { it.first == name }
        }

        private fun forgetStack(id: Int) {
            store.cards.values.filter { it.stackId == id }.forEach { forget(nameOf(it.title)) }
            server.cards.values.filter { it.stackId == id }.forEach { forget(nameOf(it.title)) }
        }

        private fun forgetBoard(id: Int) {
            store.stacks.values.filter { it.boardId == id }.forEach { forgetStack(it.id); forget(nameOf(it.title)) }
            server.stacks.values.filter { it.boardId == id }.forEach { forgetStack(it.id); forget(nameOf(it.title)) }
            store.labels.values.filter { it.boardId == id }.forEach { forget(nameOf(it.title)) }
            server.labels.values.filter { it.boardId == id }.forEach { forget(nameOf(it.title)) }
        }

        // ── Steps ──

        suspend fun step() {
            server.now += 20
            when (random.nextInt(100)) {
                in 0..29 -> editCardHere()
                in 30..34 -> createCardHere()
                in 35..38 -> moveCardHere()
                in 39..41 -> deleteCardHere()
                in 42..46 -> listHere()
                in 47..49 -> boardHere()
                in 50..54 -> labelHere()
                in 55..57 -> commentHere()
                in 58..59 -> assignHere()
                60 -> copyHere()
                in 61..70 -> somebodyElse { cardThere() }
                in 71..74 -> somebodyElse { listThere() }
                75 -> somebodyElse { boardThere() }
                in 76..77 -> somebodyElse { labelThere() }
                in 78..80 -> {
                    log += "network: the next answer is lost"
                    server.afterwards = { server.afterwards = {}; throw RuntimeException("lost") }
                }
                in 81..83 -> {
                    offline = !offline
                    log += if (offline) "network: offline" else "network: back"
                    server.before = if (offline) ({ throw RuntimeException("offline") }) else ({})
                }
                in 84..85 -> if (!offline) {
                    var left = random.nextInt(6)
                    log += "network: request ${left + 1} fails"
                    server.before = { if (left-- == 0) { server.before = {}; throw RuntimeException("busy") } }
                }
                in 86..90 -> { log += "push"; queue.syncPendingOperations(account) }
                in 91..94 -> { log += "sync"; manageBoards.syncBoards(account) }
                else -> boardsHere().filter { it.id > 0 }.randomOrNull(random)?.let {
                    log += "open ${it.title}"
                    openBoard(it.id)
                }
            }
        }

        private fun somebodyElse(does: () -> Unit) {
            does()
            server.changes++
        }

        /** Only what is done with the cards, and only here: what two write at once is of the last one to get there. */
        suspend fun stepOnCards() {
            server.now += 20
            when (random.nextInt(10)) {
                in 0..4 -> editCardHere()
                in 5..6 -> createCardHere()
                in 7..8 -> moveCardHere()
                else -> deleteCardHere()
            }
        }

        suspend fun upload() {
            if (random.nextBoolean()) queue.syncPendingOperations(account) else manageBoards.syncBoards(account)
            if (random.nextBoolean()) boardsHere().forEach { openBoard(it.id) }
        }

        private suspend fun editCardHere() {
            val card = editableCard() ?: return
            val name = nameOf(card.title)
            val (field, value, request) = when (random.nextInt(6)) {
                0, 1 -> "$name ${word("t")}".let { Triple("title", it, UpdateCardRequest(title = Patch.Set(it))) }
                2, 3 -> word("d").let { Triple("description", it, UpdateCardRequest(description = Patch.Set(it))) }
                4 -> (if (card.done == null) word("done") else null)
                    .let { Triple("done", it, UpdateCardRequest(done = Patch.Set(it))) }
                else -> if (random.nextBoolean()) {
                    word("day").let { Triple("duedate", it, UpdateCardRequest(duedate = Patch.Set(it))) }
                } else {
                    Triple("archived", "true", UpdateCardRequest(archived = Patch.Set(true)))
                }
            }
            val result = cards.updateCard(account, card.boardId(), card.stackId, card.id, request)
            log += "here: $name $field = $value ${if (result.isSuccess) "" else "REFUSED"}"
            if (result.isSuccess) {
                if (field == "title" || field == "description") renamedHere(name, card.syncStatus)
                hereWrote(name, field, value)
            }
        }

        private suspend fun createCardHere() {
            val stack = stacksHere().randomOrNull(random) ?: return
            val name = word("c")
            val text = word("d")
            log += "here: new $name in ${stack.title}"
            val request = CreateCardRequest(title = name, description = text)
            if (cards.createCard(account, stack.boardId, stack.id, request).isSuccess) {
                created += name
                boardOf[name] = nameOf(store.boards.getValue(stack.boardId).title)
                hereWrote(name, "title", name)
                hereWrote(name, "description", text)
                hereWrote(name, "stack", nameOf(stack.title))
            }
        }

        private suspend fun moveCardHere() {
            val card = editableCard() ?: return
            val to = stacksHere().filter { it.boardId == card.boardId() }.random(random)
            val result = cards.reorderCard(account, to.boardId, card.stackId, card.id, 0, to.id)
            log += "here: ${card.title} to ${to.title} ${if (result.isSuccess) "" else "REFUSED"}"
            if (result.isSuccess) {
                renamedHere(nameOf(card.title), card.syncStatus)
                hereWrote(nameOf(card.title), "stack", nameOf(to.title))
                if (nameOf(to.title) in gone) expected.remove(nameOf(card.title) to "stack")
                if (server.stacks[server.cards[card.id]?.stackId]?.deleted == true) forget(nameOf(card.title))
            }
        }

        private suspend fun deleteCardHere() {
            val card = editableCard() ?: return
            val result = cards.deleteCard(account, card.boardId(), card.stackId, card.id)
            log += "here: ${card.title} deleted ${if (result.isSuccess) "" else "REFUSED"}"
            if (result.isSuccess) {
                forget(nameOf(card.title))
                // One whose answer got lost is on the server without the device knowing, and it comes back.
                if (card.id > 0) deletedHere += nameOf(card.title)
            }
        }

        private suspend fun listHere() {
            val board = boardsHere().randomOrNull(random) ?: return
            val stack = stacksHere().filter { it.boardId == board.id }.randomOrNull(random)
            when (random.nextInt(5)) {
                0, 1 -> {
                    val name = word("s")
                    log += "here: new list $name in ${board.title}"
                    if (stacks.createStack(account, board.id, name, 999).isSuccess) {
                        created += name
                        boardOf[name] = nameOf(board.title)
                        hereWrote(name, "title", name)
                    }
                }
                2, 3 -> if (stack != null) {
                    val title = "${nameOf(stack.title)} ${word("t")}"
                    log += "here: list renamed $title"
                    stacks.updateStack(account, board.id, stack.id, UpdateStackRequest(title = title)).onSuccess {
                        renamedHere(nameOf(title), stack.syncStatus)
                        hereWrote(nameOf(title), "title", title)
                    }
                }
                else -> if (stack != null && random.nextInt(3) == 0) {
                    log += "here: list ${stack.title} deleted"
                    val inside = store.cards.values.filter { it.stackId == stack.id }.map { nameOf(it.title) }
                    if (stacks.deleteStack(account, board.id, stack.id).isSuccess) {
                        forgetStack(stack.id)
                        (inside + nameOf(stack.title)).forEach { forget(it) }
                    }
                }
            }
        }

        private suspend fun boardHere() {
            val board = boardsHere().randomOrNull(random)
            if (board == null || random.nextInt(3) == 0) {
                val name = word("b")
                log += "here: new board $name"
                boards.createBoard(account, name, "0082c9").onSuccess {
                    created += name
                    hereWrote(name, "title", name)
                }
            } else {
                val title = "${nameOf(board.title)} ${word("t")}"
                log += "here: board renamed $title"
                boards.updateBoard(account, board.id, UpdateBoardRequest(title = title)).onSuccess {
                    renamedHere(nameOf(title), board.syncStatus)
                    hereWrote(nameOf(title), "title", title)
                }
            }
        }

        private suspend fun labelHere() {
            val board = boardsHere().randomOrNull(random) ?: return
            val label = store.labels.values
                .filter { it.boardId == board.id && it.syncStatus != SyncStatus.PENDING_DELETE }.randomOrNull(random)
            val card = editableCard()?.takeIf { it.boardId() == board.id }
            when (random.nextInt(6)) {
                0, 1 -> {
                    val name = word("l")
                    log += "here: new label $name in ${board.title}"
                    if (boards.createLabel(account, board.id, name, "ff0000").isSuccess) {
                        created += name
                        boardOf[name] = nameOf(board.title)
                        hereWrote(name, "title", name)
                    }
                }
                2 -> if (label != null) {
                    val title = "${nameOf(label.title)} ${word("t")}"
                    log += "here: label renamed $title"
                    if (boards.updateLabel(account, board.id, label.id, title, label.color).isSuccess) {
                        renamedHere(nameOf(title), label.syncStatus)
                        hereWrote(nameOf(title), "title", title)
                    }
                }
                3, 4 -> if (label != null && card != null) {
                    val isOn = store.cardLabels.any {
                        it.cardId == card.id && it.labelId == label.id && it.syncStatus != SyncStatus.PENDING_DELETE
                    }
                    log += "here: ${label.title} ${if (isOn) "off" else "on"} ${card.title}"
                    val result = if (isOn) {
                        cards.removeLabelFromCard(account, board.id, card.stackId, card.id, label.id)
                    } else {
                        cards.assignLabelToCard(account, board.id, card.stackId, card.id, label.id)
                    }
                    if (result.isSuccess) {
                        val field = "label ${nameOf(label.title)}"
                        hereWrote(nameOf(card.title), field, "${!isOn}")
                        val wasWaiting = isOn &&
                            store.cardLabels.none { it.cardId == card.id && it.labelId == label.id }
                        if (nameOf(label.title) in gone || (wasWaiting && card.id > 0)) {
                            expected.remove(nameOf(card.title) to field)
                        }
                    }
                }
                else -> if (label != null && random.nextInt(3) == 0) {
                    log += "here: label ${label.title} deleted"
                    if (boards.deleteLabel(account, board.id, label.id).isSuccess) forgetLabel(nameOf(label.title))
                }
            }
        }

        private fun forgetLabel(name: String) {
            forget(name)
            expected.keys.removeAll { it.second == "label $name" }
        }

        private suspend fun commentHere() {
            val card = editableCard() ?: return
            val comment = store.comments.values
                .filter { it.cardId == card.id && it.syncStatus != SyncStatus.PENDING_DELETE }.randomOrNull(random)
            if (comment == null || random.nextBoolean()) {
                val text = word("m")
                log += "here: comment $text on ${card.title}"
                if (comments.createComment(account, card.id, text, comment?.id).isSuccess) {
                    hereWrote(nameOf(card.title), "comment $text", text)
                }
            } else {
                val text = "${nameOf(comment.message)} ${word("e")}"
                log += "here: comment edited $text"
                if (comments.updateComment(account, card.id, comment.id, text).isSuccess) {
                    if (comment.syncStatus == SyncStatus.PENDING_CREATE) editedTooSoon += nameOf(text)
                    hereWrote(nameOf(card.title), "comment ${nameOf(text)}", text)
                }
            }
        }

        private suspend fun assignHere() {
            val card = editableCard() ?: return
            val uid = listOf("ana", "bob").random(random)
            val isOn = store.assignedUsers.values.any {
                it.cardId == card.id && it.participantUid == uid && it.syncStatus != SyncStatus.PENDING_DELETE
            }
            val result = if (isOn) {
                cards.unassignUserFromCard(account, card.boardId(), card.stackId, card.id, uid)
            } else {
                cards.assignUserToCard(account, card.boardId(), card.stackId, card.id, uid)
            }
            log += "here: $uid ${if (isOn) "off" else "on"} ${card.title} ${if (result.isSuccess) "" else "REFUSED"}"
            if (result.isSuccess) {
                hereWrote(nameOf(card.title), "user $uid", "${!isOn}")
                // Taken off before the device knew that it had been put on: the server may have it.
                if (isOn && store.assignedUsers.values.none { it.cardId == card.id && it.participantUid == uid }) {
                    expected.remove(nameOf(card.title) to "user $uid")
                }
            }
        }

        private suspend fun copyHere() {
            val card = editableCard() ?: return
            val to = stacksHere().filter { it.boardId == card.boardId() }.random(random)
            val name = nameOf(card.title)
            log += "here: $name copied to ${to.title}"
            if (cards.cloneCard(account, to.boardId, to.id, card.id).isSuccess) {
                copies[name] = 1
                // If the answer gets lost, it cannot be told that the one the server made is this one.
                val there = server.cards[card.id]
                if (there != null && (there.title != card.title || there.description != card.description.orEmpty())) {
                    copiedAsNotSeen += name
                }
                // The server took it at once, in a list that somebody had deleted, and says nothing.
                if (server.stacks[to.id]?.deleted == true) lostCopies += name
                expected.keys.removeAll { it.first == name }
            }
        }

        /** The server does not know yet, but the list goes with all that is in it. */
        private fun isDeletedHere(stack: FakeDeckServer.SStack) =
            store.stacks[stack.id]?.syncStatus == SyncStatus.PENDING_DELETE

        private fun cardThere() {
            val card = cardsThere().filter { nameOf(it.title) !in copies }.randomOrNull(random)
            if (card == null || random.nextInt(10) == 0) {
                val stack = stacksThere().randomOrNull(random) ?: return
                val name = word("c")
                log += "there: new $name in ${stack.title}"
                val new = FakeDeckServer.SCard(server.nextId(), stack.id, name, "")
                server.cards[new.id] = new
                boardOf[name] = nameOf(server.boards.getValue(stack.boardId).title)
                if (isDeletedHere(stack)) forget(name) else expected[name to "title"] = name
                return
            }
            val name = nameOf(card.title)
            card.lastModified = server.now
            when (random.nextInt(9)) {
                0, 1 -> {
                    val waiting = isWaiting(card, "title")
                    val status = store.cards.values.find { nameOf(it.title) == name }?.syncStatus
                    card.title = "$name ${word("t")}"
                    log += "there: $name title = ${card.title}"
                    if (status == null || status == SyncStatus.PENDING_CREATE) renamedTooSoon += name
                    thereWrote(name, "title", card.title, waiting)
                }
                2, 3 -> {
                    val waiting = isWaiting(card, "description")
                    card.description = word("d")
                    log += "there: $name description = ${card.description}"
                    thereWrote(name, "description", card.description, waiting)
                }
                4 -> {
                    val waiting = isWaiting(card, "done")
                    card.done = if (card.done == null) word("done") else null
                    log += "there: $name done = ${card.done}"
                    thereWrote(name, "done", card.done, waiting)
                }
                5, 6 -> {
                    val to = server.visibleStacks(server.boardOf(card).id).random(random)
                    // The position is what a move leaves waiting.
                    val waiting = isWaiting(card, "order")
                    log += "there: $name to ${to.title}"
                    card.stackId = to.id
                    thereWrote(name, "stack", nameOf(to.title), waiting)
                    if (isDeletedHere(to)) forget(name)
                }
                7 -> {
                    val waiting = isWaiting(card, "archived")
                    log += "there: $name archived"
                    card.archived = true
                    thereWrote(name, "archived", "true", waiting)
                }
                else -> {
                    log += "there: $name deleted"
                    card.deleted = true
                    forget(name)
                }
            }
        }

        private fun listThere() {
            val stack = stacksThere().randomOrNull(random) ?: return
            val name = nameOf(stack.title)
            if (random.nextInt(4) == 0) {
                log += "there: list $name deleted"
                stack.deleted = true
                forgetStack(stack.id)
                forget(name)
            } else {
                val local = store.stacks.values.find { nameOf(it.title) == name }
                stack.title = "$name ${word("t")}"
                log += "there: list renamed ${stack.title}"
                renamedThere(name, stack.title, local?.syncStatus)
            }
        }

        private fun boardThere() {
            val board = server.boards.values.filter { it.deletedAt == 0 }.randomOrNull(random) ?: return
            val name = nameOf(board.title)
            board.lastModified = server.now
            if (random.nextInt(4) == 0) {
                log += "there: board $name deleted"
                board.deletedAt = server.now
                forgetBoard(board.id)
                forget(name)
            } else {
                val local = store.boards.values.find { nameOf(it.title) == name }
                board.title = "$name ${word("t")}"
                log += "there: board renamed ${board.title}"
                renamedThere(name, board.title, local?.syncStatus)
            }
        }

        private fun labelThere() {
            val label = server.labels.values.filter { server.boards.getValue(it.boardId).deletedAt == 0 }
                .randomOrNull(random) ?: return
            val name = nameOf(label.title)
            if (random.nextInt(3) == 0) {
                log += "there: label $name deleted"
                server.dropLabel(label.boardId, label.id)
                forgetLabel(name)
            } else {
                val local = store.labels.values.find { nameOf(it.title) == name }
                label.title = "$name ${word("t")}"
                log += "there: label renamed ${label.title}"
                renamedThere(name, label.title, local?.syncStatus)
            }
        }

        // ── The end ──

        private suspend fun openBoard(boardId: Int) {
            stacks.getStacks(account, boardId)
        }

        suspend fun settle() {
            log += "── settle"
            offline = false
            server.before = {}
            server.afterwards = {}
            repeat(6) {
                server.now += 200
                manageBoards.syncBoards(account).getOrThrow()
                boardsHere().map { it.id }.filter { it > 0 }.forEach { openBoard(it) }
            }
            store.cards.values.filter { it.id > 0 }.map { it.id }.forEach { comments.getComments(account, it) }
        }
    }

    /** A board that is on both sides, with two lists and three cards. */
    private suspend fun World.start() {
        val home = FakeDeckServer.SBoard(server.nextId(), "home", "0082c9").also { server.boards[it.id] = it }
        val lists = listOf("todo", "doing").map { FakeDeckServer.SStack(server.nextId(), home.id, it, 0) }
        lists.forEach { server.stacks[it.id] = it }
        listOf("one", "two", "three").forEachIndexed { index, name ->
            val card = FakeDeckServer.SCard(server.nextId(), lists[index % 2].id, name, "")
            server.cards[card.id] = card
            boardOf[name] = "home"
        }
        boardOf["todo"] = "home"
        boardOf["doing"] = "home"
        settle()
        log.clear()
    }

    @Test
    fun `whatever happens both sides end up the same and nobody loses what they wrote`() = runTest(timeout = 3.minutes) {
        val failures = mutableListOf<String>()
        repeat(ROUNDS) { seed ->
            val world = World(seed)
            with(world) {
                start()
                try {
                    repeat(STEPS) { step() }
                    settle()
                    forgetWhatWasInDeletedBoards()
                    check()
                } catch (e: Throwable) {
                    failures += "Seed $seed: ${e.message}\n${log.joinToString("\n")}"
                }
            }
        }
        report(failures)
    }

    @Test
    fun `what is written while the queue goes up is not lost either`() = runTest(timeout = 3.minutes) {
        val failures = mutableListOf<String>()
        repeat(ROUNDS) { seed ->
            val world = World(seed)
            with(world) {
                start()
                try {
                    repeat(OVERLAPPING_STEPS) {
                        when (random.nextInt(10)) {
                            0 -> {
                                log += "network: offline"
                                server.before = { throw RuntimeException("offline") }
                            }
                            in 1..3 -> {
                                log += "network: slow"
                                server.before = { delay(random.nextLong(5)) }
                                server.afterwards = { delay(random.nextLong(5)) }
                            }
                            in 4..5 -> {
                                log += "upload starts"
                                launch { upload(); log += "upload ends" }
                            }
                            else -> stepOnCards()
                        }
                        delay(random.nextLong(6))
                    }
                    delay(10_000)
                    settle()
                    check()
                } catch (e: Throwable) {
                    failures += "Seed $seed: ${e.message}\n${log.joinToString("\n")}"
                }
            }
        }
        report(failures)
    }

    private fun report(failures: List<String>) {
        assertTrue(failures.isEmpty(), "${failures.size} of $ROUNDS\n${failures.minByOrNull { it.length }}")
    }

    private fun World.check() {
        val statuses = store.boards.values.map { it.title to it.syncStatus } +
            store.stacks.values.map { it.title to it.syncStatus } +
            store.cards.values.map { it.title to it.syncStatus } +
            store.labels.values.map { it.title to it.syncStatus } +
            store.cardLabels.map { "label on card" to it.syncStatus } +
            store.assignedUsers.values.map { "user" to it.syncStatus } +
            store.comments.values.map { it.message to it.syncStatus }
        val waiting = statuses.filter { (_, status) -> status != SyncStatus.SYNCED }
        assertTrue(waiting.isEmpty(), "Waiting forever: $waiting")

        val boardsThere = server.boards.values.filter { it.deletedAt == 0 }
        assertEquals(
            boardsThere.map { "${it.id} ${it.title} ${it.archived}" }.sorted(),
            store.boards.values.map { "${it.id} ${it.title} ${it.archived}" }.sorted(), "Boards"
        )
        val stacksThere = boardsThere.flatMap { server.visibleStacks(it.id) }
        assertEquals(
            stacksThere.map { "${it.id} ${it.boardId} ${it.title}" }.sorted(),
            store.stacks.values.map { "${it.id} ${it.boardId} ${it.title}" }.sorted(), "Lists"
        )
        val cardsThere = server.cards.values.filter { server.isVisible(it) }
        assertEquals(
            cardsThere.filter { !it.archived }
                .map { "${it.id} ${it.stackId} ${it.title}|${it.description}|${it.done}|${it.duedate}" }.sorted(),
            store.cards.values.filter { !it.archived }
                .map { "${it.id} ${it.stackId} ${it.title}|${it.description.orEmpty()}|${it.done}|${it.duedate}" }
                .sorted(),
            "Cards"
        )
        val labelsThere = server.labels.values.filter { label -> boardsThere.any { it.id == label.boardId } }

        val names = (boardsThere.map { it.title } + stacksThere.map { it.title } + cardsThere.map { it.title } +
            labelsThere.map { it.title }).groupingBy { nameOf(it) }.eachCount()
        for ((name, count) in names) {
            if (name in renamedTooSoon || name in copiedAsNotSeen) continue
            if (name !in gone && name !in lostCopies) assertEquals(1 + (copies[name] ?: 0), count, "How many $name")
            else assertTrue(count <= 1 + (copies[name] ?: 0), "$name is $count times")
        }
        for (name in created - gone) assertTrue(name in names, "Lost: $name")
        for (name in deletedHere - renamedTooSoon - copies.keys) {
            assertTrue(name !in names, "$name was deleted here and it is back")
        }

        val titlesThere = boardsThere.map { it.title } + stacksThere.map { it.title } + labelsThere.map { it.title }
        for ((key, value) in expected) {
            val (name, field) = key
            val card = cardsThere.find { nameOf(it.title) == name }
            if (field.startsWith("comment ") && field.substringAfter(' ') in editedTooSoon) continue
            if (name in renamedTooSoon) continue
            // The server does not take labels on an archived one.
            if (field.startsWith("label ") && card?.archived == true) continue
            val now = when {
                card == null -> titlesThere
                    .filter { nameOf(it) == name }.let { all -> all.find { it == value } ?: all.firstOrNull() }
                field == "title" -> card.title
                field == "description" -> card.description
                field == "done" -> card.done
                field == "duedate" -> card.duedate
                field == "archived" -> "${card.archived}"
                field == "stack" -> nameOf(server.stacks.getValue(card.stackId).title)
                field.startsWith("user ") -> "${field.substringAfter(' ') in card.users}"
                field.startsWith("label ") -> {
                    val on = card.labels.map { nameOf(server.labels.getValue(it).title) }
                    "${field.substringAfter(' ') in on}"
                }
                else -> server.comments.values
                    .filter { it.cardId == card.id && nameOf(it.message) == field.substringAfter(' ') }
                    .joinToString("+") { it.message }
            }
            assertEquals(value, now, "$name: $field")
        }
    }

    private companion object {
        const val ROUNDS = 100
        const val STEPS = 60
        const val OVERLAPPING_STEPS = 40
    }
}
