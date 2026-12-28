package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** A device with the real code of Deck over a fake database. The app can die at any moment and be opened again. */
internal class DeckPhone(
    private val server: FakeDeckServer,
    val account: NextcloudAccount =
        NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
) {
    val db = FakeDeckDatabase()
    val here = db.store
    val settings = MapSettings()

    var app = App()
        private set

    /** What is in memory, and is made again when the app is opened. */
    inner class App {
        private val guard = SignOutGuard()
        val boards = BoardRepositoryImpl(server, StubActivityApi(), db, settings, guard, here::transaction) {
            server.now.toLong()
        }
        val stacks = StackRepositoryImpl(server, db, settings, guard, here::transaction) { server.now.toLong() }
        val cards = CardRepositoryImpl(server, db, stacks, guard, here::transaction) { server.now.toLong() }
        val comments = CommentRepositoryImpl(server, db, guard, here::transaction) { server.now.toLong() }
        val queue = DeckSyncManager(server, server, boards, stacks, cards, comments, guard)
        val manageBoards = ManageBoardUseCase(boards, queue)
    }

    private var asItWas: (() -> Unit)? = null

    /** Looked at between any two things that are done with the database: the app dies there when it is true. */
    var isCutHere: () -> Boolean = { false }

    init {
        here.onWrite = { if (asItWas != null || isCutHere()) die() }
        here.onAccess = { if (asItWas != null || isCutHere()) die() }
        server.connection = { if (asItWas != null || checksLeft-- == 0) die() }
    }

    val isDead: Boolean get() = asItWas != null

    /** Three for each request: before it goes out, when it gets there, and when the answer comes back. */
    private var checksLeft = -1

    /** The app dies in one of the next requests. A negative number is never. */
    fun dieAfter(checks: Int) { checksLeft = checks }

    /** From here on nothing is written nor sent. What was in the middle of a transaction is as before it. */
    fun die(): Nothing {
        if (asItWas == null) asItWas = here.beforeTransaction ?: here.photo()
        throw CancellationException("killed")
    }

    /** Does [block], in which the app dies, and opens it again. */
    suspend fun killedIn(block: suspend () -> Unit) {
        coroutineScope { launch { block() } }
        openAgain()
    }

    /** Once everything that was running has noticed that the app is dead. */
    fun openAgain() {
        val photo = checkNotNull(asItWas) { "it never got to the cut" }
        asItWas = null
        isCutHere = { false }
        checksLeft = -1
        // Not a write of the app: nobody looks at it.
        photo()
        app = App()
    }

    suspend fun sync(boardId: Int) {
        app.manageBoards.syncBoards(account).getOrThrow()
        app.stacks.getStacks(account, boardId).getOrThrow()
        server.now += 3_600
    }
}
