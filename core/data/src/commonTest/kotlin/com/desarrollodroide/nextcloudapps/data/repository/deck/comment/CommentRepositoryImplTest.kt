package com.desarrollodroide.nextcloudapps.data.repository.deck.comment

import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * With an empty cache, `getComments` has to report the server failure: as a success with an empty list, the
 * Comments tab would say "No Comments — Be the first to comment" on a card that may have them.
 */
class CommentRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeCommentsApi
    private lateinit var repository: CommentRepositoryImpl

    private val account = NextcloudAccount(
        id = "test@https://cloud.test.com",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        appPassword = "pw"
    )

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = FakeCommentsApi()
        repository = CommentRepositoryImpl(commentsApi = api, commentDao = db.commentDao())
    }

    @Test
    fun given_serverFailsAndNoCache_getComments_fails() = runTest {
        api.failure = RuntimeException("offline")

        val result = repository.getComments(account, cardId = 3)

        assertTrue(result.isFailure, "with no cache, a failure cannot arrive as \"0 comments\"")
    }

    @Test
    fun given_serverFailsWithCache_getComments_returnsCache() = runTest {
        // The negative pair: what is stored is still shown offline.
        db.commentDao().insertComment(
            CommentEntity(
                id = 9, cardId = 3, message = "saved", actorId = "a", actorType = "users",
                actorDisplayName = "A", creationDateTime = "2026-11-13T10:00:00+00:00", replyTo = null
            )
        )
        api.failure = RuntimeException("offline")

        val result = repository.getComments(account, cardId = 3)

        assertEquals(listOf("saved"), result.getOrThrow().map { it.message })
    }

    @Test
    fun `a card with more comments than fit in one answer shows them all`() = runTest {
        api.onServer = (1..250).map { dto(it) }

        val result = repository.getComments(account, cardId = 3)

        assertEquals(250, result.getOrThrow().size)
        assertEquals(listOf(0, 100, 200), api.offsets)
    }

    @Test
    fun `if a page of the comments fails the ones on the device are not deleted`() = runTest {
        api.onServer = (1..250).map { dto(it) }
        repository.getComments(account, cardId = 3)
        api.failFromOffset = 100

        val result = repository.getComments(account, cardId = 3)

        assertEquals(250, result.getOrThrow().size)
    }

    @Test
    fun `an answer written offline shows what it answers`() = runTest {
        api.onServer = listOf(dto(70))
        repository.getComments(account, cardId = 3)
        api.failure = RuntimeException("offline")

        val answer = repository.createComment(account, cardId = 3, message = "answer", parentId = 70).getOrThrow()

        assertEquals("comment 70", answer.replyTo?.message)
    }

    private fun dto(id: Int) = CommentDTO(
        id = id, objectId = 3, message = "comment $id", actorId = "a", actorType = "users",
        actorDisplayName = "A", creationDateTime = "2026-11-13T10:00:00+00:00"
    )
}

private class FakeCommentsApi : DeckCommentsApi {
    var failure: Throwable? = null

    var onServer = emptyList<CommentDTO>()
    var failFromOffset = Int.MAX_VALUE
    val offsets = mutableListOf<Int>()

    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<CommentDTO> {
        failure?.let { throw it }
        if (offset >= failFromOffset) throw RuntimeException("timeout")
        offsets += offset
        return onServer.drop(offset).take(limit)
    }

    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): CommentDTO =
        throw failure ?: IllegalStateException("not used")

    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): CommentDTO =
        error("not used")

    override suspend fun deleteComment(cardId: Int, commentId: Int) = error("not used")
}
