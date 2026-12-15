package com.desarrollodroide.nextcloudapps.data.database.dao

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class BoardDaoInstrumentedTest {
    
    private lateinit var database: DeckDatabase
    private lateinit var boardDao: BoardDao
    
    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder<DeckDatabase>(
            context = context
        )
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        
        boardDao = database.boardDao()
    }
    
    @After
    fun tearDown() {
        database.close()
    }
    
    @Test
    fun insertBoard_insertsSuccessfully() = runTest {
        val board = createTestBoard(id = 1)
        
        boardDao.insertBoardIfNotExists(board)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNotNull(retrieved)
        assertEquals("Test Board 1", retrieved!!.title)
    }
    
    @Test
    fun insertBoards_insertsMultipleSuccessfully() = runTest {
        val boards = listOf(
            createTestBoard(id = 1, title = "Board 1"),
            createTestBoard(id = 2, title = "Board 2"),
            createTestBoard(id = 3, title = "Board 3")
        )
        
        boards.forEach { boardDao.insertBoardIfNotExists(it) }
        
        val allBoards = boardDao.getAllBoardsSync()
        assertEquals(3, allBoards.size)
    }
    
    @Test
    fun getBoardById_returnsCorrectBoard() = runTest {
        val board1 = createTestBoard(id = 1, title = "Board 1")
        val board2 = createTestBoard(id = 2, title = "Board 2")
        
        listOf(board1, board2).forEach { boardDao.insertBoardIfNotExists(it) }
        
        val retrieved = boardDao.getBoardById(boardId = 2)
        assertNotNull(retrieved)
        assertEquals("Board 2", retrieved!!.title)
        assertEquals(2, retrieved.id)
    }
    
    @Test
    fun getBoardById_returnsNullForNonExistentBoard() = runTest {
        val retrieved = boardDao.getBoardById(boardId = 999)
        assertNull(retrieved)
    }
    
    @Test
    fun updateBoard_updatesSuccessfully() = runTest {
        val board = createTestBoard(id = 1, title = "Original Title")
        boardDao.insertBoardIfNotExists(board)
        
        val updatedBoard = board.copy(title = "Updated Title")
        boardDao.updateBoard(board = updatedBoard)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNotNull(retrieved)
        assertEquals("Updated Title", retrieved!!.title)
    }

    @Test
    fun deleteBoardById_removesBoard() = runTest {
        val board = createTestBoard(id = 1)
        boardDao.insertBoardIfNotExists(board)
        
        boardDao.deleteBoardById(boardId = 1)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNull(retrieved)
    }
    
    @Test
    fun deleteAllBoards_removesAllBoards() = runTest {
        val boards = listOf(
            createTestBoard(id = 1),
            createTestBoard(id = 2),
            createTestBoard(id = 3)
        )
        boards.forEach { boardDao.insertBoardIfNotExists(it) }
        
        boardDao.deleteAllBoards()
        
        val allBoards = boardDao.getAllBoardsSync()
        assertTrue(allBoards.isEmpty())
    }
    
    @Test
    fun observeBoards_excludesDeletedBoards() = runTest {
        val activeBoard = createTestBoard(id = 1, deletedAt = 0)
        val deletedBoard = createTestBoard(id = 2, deletedAt = 1234567890)
        
        listOf(activeBoard, deletedBoard).forEach { boardDao.insertBoardIfNotExists(it) }
        
        val boards = boardDao.observeBoardsWithAcl().first().map { it.board }
        assertEquals(1, boards.size)
        assertEquals(1, boards[0].id)
    }
    
    @Test
    fun observeBoards_excludesPendingDeleteBoards() = runTest {
        val activeBoard = createTestBoard(id = 1, syncStatus = SyncStatus.SYNCED)
        val pendingDeleteBoard = createTestBoard(id = 2, syncStatus = SyncStatus.PENDING_DELETE)
        
        listOf(activeBoard, pendingDeleteBoard).forEach { boardDao.insertBoardIfNotExists(it) }
        
        val boards = boardDao.observeBoardsWithAcl().first().map { it.board }
        assertEquals(1, boards.size)
        assertEquals(1, boards[0].id)
    }
    
    @Test
    fun observeBoards_orderedByLastModifiedDesc() = runTest {
        val board1 = createTestBoard(id = 1, lastModified = 1000L)
        val board2 = createTestBoard(id = 2, lastModified = 3000L)
        val board3 = createTestBoard(id = 3, lastModified = 2000L)
        
        listOf(board1, board2, board3).forEach { boardDao.insertBoardIfNotExists(it) }
        
        val boards = boardDao.observeBoardsWithAcl().first().map { it.board }
        assertEquals(3, boards.size)
        assertEquals(2, boards[0].id)
        assertEquals(3, boards[1].id)
        assertEquals(1, boards[2].id)
    }
    
    @Test
    fun getBoardsBySyncStatus_returnsCorrectBoards() = runTest {
        val syncedBoard = createTestBoard(id = 1, syncStatus = SyncStatus.SYNCED)
        val pendingBoard = createTestBoard(id = 2, syncStatus = SyncStatus.PENDING_UPDATE)
        val deleteBoard = createTestBoard(id = 3, syncStatus = SyncStatus.PENDING_DELETE)
        
        listOf(syncedBoard, pendingBoard, deleteBoard).forEach { boardDao.insertBoardIfNotExists(it) }
        
        val pendingBoards = boardDao.getBoardsBySyncStatus(status = SyncStatus.PENDING_UPDATE)
        assertEquals(1, pendingBoards.size)
        assertEquals(2, pendingBoards[0].id)
    }
    
    @Test
    fun updateSyncStatus_updatesSuccessfully() = runTest {
        val board = createTestBoard(id = 1, syncStatus = SyncStatus.PENDING_UPDATE)
        boardDao.insertBoardIfNotExists(board)
        
        boardDao.updateSyncStatus(boardId = 1, status = SyncStatus.SYNCED)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNotNull(retrieved)
        assertEquals(SyncStatus.SYNCED, retrieved!!.syncStatus)
    }

    @Test
    fun board_allFieldsPersistCorrectly() = runTest {
        val board = BoardEntity(
            id = 42,
            title = "Complex Board",
            color = "FF5733",
            archived = true,
            ownerUid = "owner123",
            ownerDisplayName = "Owner Name",
            lastModified = 1234567890L,
            etag = "etag123",
            shared = 2,
            deletedAt = 0,
            permissionRead = true,
            permissionEdit = false,
            permissionManage = true,
            permissionShare = false,
            settingsNotifyDue = "off",
            settingsCalendar = true,
            syncStatus = SyncStatus.PENDING_CREATE,
            cachedAt = 9876543210L
        )
        
        boardDao.insertBoardIfNotExists(board)
        
        val retrieved = boardDao.getBoardById(boardId = 42)
        assertNotNull(retrieved)
        assertEquals(42, retrieved!!.id)
        assertEquals("Complex Board", retrieved.title)
        assertEquals("FF5733", retrieved.color)
        assertEquals(true, retrieved.archived)
        assertEquals("owner123", retrieved.ownerUid)
        assertEquals("Owner Name", retrieved.ownerDisplayName)
        assertEquals(1234567890L, retrieved.lastModified)
        assertEquals("etag123", retrieved.etag)
        assertEquals(2, retrieved.shared)
        assertEquals(0, retrieved.deletedAt)
        assertEquals(true, retrieved.permissionRead)
        assertEquals(false, retrieved.permissionEdit)
        assertEquals(true, retrieved.permissionManage)
        assertEquals(false, retrieved.permissionShare)
        assertEquals("off", retrieved.settingsNotifyDue)
        assertEquals(true, retrieved.settingsCalendar)
        assertEquals(SyncStatus.PENDING_CREATE, retrieved.syncStatus)
        assertEquals(9876543210L, retrieved.cachedAt)
    }
    
    private fun createTestBoard(
        id: Int,
        title: String = "Test Board $id",
        color: String = "0000FF",
        archived: Boolean = false,
        lastModified: Long = 1000000L,
        deletedAt: Int = 0,
        syncStatus: SyncStatus = SyncStatus.SYNCED
    ): BoardEntity = BoardEntity(
        id = id,
        title = title,
        color = color,
        archived = archived,
        ownerUid = "user$id",
        ownerDisplayName = "User $id",
        lastModified = lastModified,
        etag = "etag$id",
        shared = 0,
        deletedAt = deletedAt,
        permissionRead = true,
        permissionEdit = true,
        permissionManage = false,
        permissionShare = false,
        settingsNotifyDue = "all",
        settingsCalendar = false,
        syncStatus = syncStatus,
        cachedAt = 1000000L
    )
}
