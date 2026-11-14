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
 * F31 (campaña 2026-11-13): sin red, la pestaña Comentarios decía «No Comments — Be the first to
 * comment» en una tarjeta que sí los tiene. `getComments` convertía el fallo del servidor en un
 * éxito con la caché, y con la caché vacía eso es «no hay ninguno»: la UI no tenía forma de saber
 * que no se habían podido traer.
 */
class CommentRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeCommentsApi
    private lateinit var repository: CommentRepositoryImpl

    private val cuenta = NextcloudAccount(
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
        api.fallo = RuntimeException("offline")

        val resultado = repository.getComments(cuenta, cardId = 3)

        assertTrue(resultado.isFailure, "sin caché, un fallo no puede llegar como «0 comentarios»")
    }

    @Test
    fun given_serverFailsWithCache_getComments_returnsCache() = runTest {
        // La pareja negativa: lo guardado se sigue enseñando sin red.
        db.commentDao().insertComment(
            CommentEntity(
                id = 9, cardId = 3, message = "guardado", actorId = "a", actorType = "users",
                actorDisplayName = "A", creationDateTime = "2026-11-13T10:00:00+00:00", replyTo = null
            )
        )
        api.fallo = RuntimeException("offline")

        val resultado = repository.getComments(cuenta, cardId = 3)

        assertEquals(listOf("guardado"), resultado.getOrThrow().map { it.message })
    }
}

private class FakeCommentsApi : DeckCommentsApi {
    var fallo: Throwable? = null

    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<CommentDTO> {
        fallo?.let { throw it }
        return emptyList()
    }

    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): CommentDTO =
        error("no usado")

    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): CommentDTO =
        error("no usado")

    override suspend fun deleteComment(cardId: Int, commentId: Int) = error("no usado")
}
