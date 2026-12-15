package com.desarrollodroide.nextcloudapps.data.repository.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.createTestDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

/**
 * Saving the board list over a real database, where the foreign keys and their CASCADE do run.
 * A fake database does not have them, so it cannot see what a delete takes along.
 */
@RunWith(AndroidJUnit4::class)
class BoardSyncInstrumentedTest {

    private lateinit var database: DeckDatabase
    private lateinit var repository: BoardRepositoryImpl

    private val label = Label(id = 7, title = "Urgent", color = "FF0000", boardId = 1, lastModified = 10)
    private val stack = Stack(
        id = 10, boardId = 1, title = "To do", order = 0, etag = null, lastModified = 10, deletedAt = 0,
        cards = emptyList()
    )

    private fun board(title: String, lastModified: Long) = Board(
        id = 1,
        title = title,
        color = "0082C9",
        archived = false,
        owner = Owner(primaryKey = "me", uid = "me", displayname = "Me"),
        permissions = Permissions(read = true, edit = true, manage = true, share = true),
        lastModified = lastModified,
        etag = null,
        shared = 0,
        deletedAt = 0,
        labels = listOf(label),
        acl = emptyList(),
        users = emptyList(),
        settings = BoardSettings(notifyDue = "off", calendar = false),
        stacks = listOf(stack)
    )

    private val card = Card(
        id = 100, stackId = 10, title = "Buy bread", description = null, type = "plain", order = 0,
        archived = false, done = null, duedate = null, owner = "me", lastModified = 10, createdAt = 10,
        deletedAt = 0, commentsUnread = 0, attachmentCount = 0, overdue = 0, etag = null, labels = null,
        assignedUsers = null, attachments = null
    )

    @Before
    fun setup() {
        database = createTestDatabase()
        repository = BoardRepositoryImpl(
            deckApi = unused(DeckApi::class.java),
            activityApi = unused(ActivityApi::class.java),
            database = database,
            settings = MapSettings()
        )
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun savingTheBoardList_keepsTheLabelsOfTheCards() = runTest {
        repository.mergeAndSaveBoards(listOf(board("Home", lastModified = 10))).getOrThrow()
        database.cardDao().insertCard(card.toEntity())
        database.labelDao().insertCardLabelCrossRef(CardLabelCrossRef(cardId = 100, labelId = 7))

        // Someone renames the board on the web. The card has not changed, so the request for its lists
        // is answered with a 304 and nothing brings the label back.
        repository.mergeAndSaveBoards(listOf(board("Home sweet home", lastModified = 20))).getOrThrow()

        assertEquals(listOf("Urgent"), database.labelDao().getVisibleLabelsForCard(100).map { it.title })
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> unused(type: Class<T>): T =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            error("${method.name} should not be called")
        } as T
}
