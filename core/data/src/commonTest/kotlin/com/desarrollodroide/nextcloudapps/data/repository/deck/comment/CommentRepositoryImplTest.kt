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
 * Offline, the Comments tab said "No Comments — Be the first to comment" on a card that does have
 * them. `getComments` turned the server failure into a success with the cache, and with an empty
 * cache that means "there are none": the UI had no way of knowing they could not be fetched.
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
}

private class FakeCommentsApi : DeckCommentsApi {
    var failure: Throwable? = null

    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<CommentDTO> {
        failure?.let { throw it }
        return emptyList()
    }

    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): CommentDTO =
        error("not used")

    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): CommentDTO =
        error("not used")

    override suspend fun deleteComment(cardId: Int, commentId: Int) = error("not used")
}
