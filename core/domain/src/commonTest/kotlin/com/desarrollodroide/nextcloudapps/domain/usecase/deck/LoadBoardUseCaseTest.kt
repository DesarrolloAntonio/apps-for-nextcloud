package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoadBoardUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var preferencesRepository: FakeDeckPreferencesRepository
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var useCase: LoadBoardUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        preferencesRepository = FakeDeckPreferencesRepository()
        stackRepository = FakeStackRepository()
        useCase = LoadBoardUseCase(authRepository, preferencesRepository, stackRepository)
    }

    // ── hasLocalData ─────────────────────────────────────────────────

    @Test
    fun `hasLocalData returns true when stack repository has local cards`() = runTest {
        stackRepository.hasLocalCardsResult = true

        val result = useCase.hasLocalData(boardId = 1)

        assertTrue(result)
    }

    @Test
    fun `hasLocalData returns false when no local cards`() = runTest {
        stackRepository.hasLocalCardsResult = false

        val result = useCase.hasLocalData(boardId = 1)

        assertEquals(false, result)
    }

    // ── invoke ───────────────────────────────────────────────────────

    @Test
    fun `invoke without session returns failure`() = runTest {
        authRepository.currentSession = null

        val result = useCase(boardId = 1)

        assertTrue(result.isFailure)
        assertEquals("No active session", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke with forceRefresh always fetches stacks from server`() = runTest {
        stackRepository.hasLocalCardsResult = true
        // Set a very recent 304 timestamp (should be valid cache)
        preferencesRepository._lastBoardsSyncNotModifiedValue = Long.MAX_VALUE / 2

        val result = useCase(boardId = 1, forceRefresh = true)

        assertTrue(result.isSuccess)
        // Should have called getStacks despite valid cache
        assertEquals(1, stackRepository.getStacksCalls.size)
        assertEquals(1, stackRepository.getStacksCalls[0])
    }

    @Test
    fun `un 304 de boards NO exime de pedir los stacks`() = runTest {
        // Este test decía lo contrario y fijaba el fallo **QA-12**. La premisa era que «el ETag de
        // `/boards?details=true` cubre lo de dentro del tablero». Medido contra el NAS el
        // 2026-09-03, no lo cubre:
        //
        //   GET /boards?details=true  → los `stacks` vienen **sin la clave `cards`**.
        //   GET /boards/{id}/stacks   → las cards vienen **con sus `labels`**.
        //
        // Por la respuesta que el atajo daba por suficiente no entra ni una tarjeta ni una
        // etiqueta. El resultado eran 0 filas en `card_label_cross_ref` para siempre: en Android
        // las etiquetas no se pintaban en las tarjetas del tablero y los filtros por etiqueta y por
        // persona ni aparecían.
        //
        // No hace falta heurística: `getStacks` ya manda su propio `If-None-Match`, así que la
        // petición condicional está donde tiene que estar.
        stackRepository.hasLocalCardsResult = true
        preferencesRepository._lastBoardsSyncNotModifiedValue = 1L

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, stackRepository.getStacksCalls.size, "los stacks son la ÚNICA fuente de las etiquetas")
    }

    @Test
    fun `invoke without local cards fetches from server even with valid cache`() = runTest {
        stackRepository.hasLocalCardsResult = false
        preferencesRepository._lastBoardsSyncNotModifiedValue = Long.MAX_VALUE / 2

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, stackRepository.getStacksCalls.size)
    }

    @Test
    fun `invoke with zero lastNotModified treats cache as invalid`() = runTest {
        stackRepository.hasLocalCardsResult = true
        preferencesRepository._lastBoardsSyncNotModifiedValue = 0L

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        // lastNotModified > 0 is false, so cache is invalid
        assertEquals(1, stackRepository.getStacksCalls.size)
    }

    @Test
    fun `invoke adds board to offline boards`() = runTest {
        val result = useCase(boardId = 42)

        assertTrue(result.isSuccess)
        // The use case calls preferencesRepository.addOfflineBoard(boardId)
        assertTrue(preferencesRepository.isOfflineBoard(42))
    }

    // ── fetchArchivedCards ───────────────────────────────────────────

    @Test
    fun `fetchArchivedCards delegates to stackRepository`() = runTest {
        val result = useCase.fetchArchivedCards(boardId = 1)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `fetchArchivedCards when repository fails returns failure`() = runTest {
        stackRepository.fetchArchivedResult = Result.failure(Exception("Error"))

        val result = useCase.fetchArchivedCards(boardId = 1)

        assertTrue(result.isFailure)
    }

    // MARK: - COMMON-9: el fallo de getStacks ya no se traga

    @Test
    fun `invoke propagates the getStacks failure when there is no local cache`() = runTest {
        // Antes esto devolvía SIEMPRE éxito: abrir un tablero sin red daba pantalla vacía y sin
        // aviso, y el .onFailure del ViewModel era código muerto.
        stackRepository.hasLocalCardsResult = false
        stackRepository.getStacksResult = Result.failure(RuntimeException("offline"))

        val result = useCase(boardId = 1, forceRefresh = true)

        assertTrue(result.isFailure, "el fallo de red se tragó y no hay nada que mostrar")
        assertEquals("offline", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke stays successful when getStacks fails but there IS a local cache`() = runTest {
        // Offline-first: con datos en Room, un fallo de red no es un error para el usuario.
        stackRepository.hasLocalCardsResult = true
        stackRepository.getStacksResult = Result.failure(RuntimeException("offline"))

        val result = useCase(boardId = 1, forceRefresh = true)

        assertTrue(result.isSuccess, "un fallo de red rompió el modo offline habiendo caché")
    }
}
