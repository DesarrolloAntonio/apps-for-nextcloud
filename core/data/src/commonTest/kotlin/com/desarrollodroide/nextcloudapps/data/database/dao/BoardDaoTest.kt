package com.desarrollodroide.nextcloudapps.data.database.dao

import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.createTestDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BoardDaoTest {
    
    private lateinit var database: DeckDatabase
    private lateinit var boardDao: BoardDao
    
    @BeforeTest
    fun setup() {
        database = createTestDatabase()
        boardDao = database.boardDao()
    }
    
    @AfterTest
    fun tearDown() {
        database.close()
    }
    
    @Test
    fun insertBoard_insertsSuccessfully() = runTest {
        val board = createTestBoard(id = 1)
        
        boardDao.insertBoard(board = board)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNotNull(retrieved)
        assertEquals(expected = "Test Board 1", actual = retrieved.title)
    }
    
    @Test
    fun insertBoards_insertsMultipleSuccessfully() = runTest {
        val boards = listOf(
            createTestBoard(id = 1, title = "Board 1"),
            createTestBoard(id = 2, title = "Board 2"),
            createTestBoard(id = 3, title = "Board 3")
        )
        
        boardDao.insertBoards(boards = boards)
        
        val allBoards = boardDao.getAllBoardsSync()
        assertEquals(expected = 3, actual = allBoards.size)
    }
    
    @Test
    fun getBoardById_returnsCorrectBoard() = runTest {
        val board1 = createTestBoard(id = 1, title = "Board 1")
        val board2 = createTestBoard(id = 2, title = "Board 2")
        
        boardDao.insertBoards(boards = listOf(board1, board2))
        
        val retrieved = boardDao.getBoardById(boardId = 2)
        assertNotNull(retrieved)
        assertEquals(expected = "Board 2", actual = retrieved.title)
        assertEquals(expected = 2, actual = retrieved.id)
    }
    
    @Test
    fun getBoardById_returnsNullForNonExistentBoard() = runTest {
        val retrieved = boardDao.getBoardById(boardId = 999)
        assertNull(retrieved)
    }
    
    @Test
    fun updateBoard_updatesSuccessfully() = runTest {
        val board = createTestBoard(id = 1, title = "Original Title")
        boardDao.insertBoard(board = board)
        
        val updatedBoard = board.copy(title = "Updated Title")
        boardDao.updateBoard(board = updatedBoard)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNotNull(retrieved)
        assertEquals(expected = "Updated Title", actual = retrieved.title)
    }
    
    @Test
    fun deleteBoard_removesBoard() = runTest {
        val board = createTestBoard(id = 1)
        boardDao.insertBoard(board = board)
        
        boardDao.deleteBoard(board = board)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNull(retrieved)
    }
    
    @Test
    fun deleteBoardById_removesBoard() = runTest {
        val board = createTestBoard(id = 1)
        boardDao.insertBoard(board = board)
        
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
        boardDao.insertBoards(boards = boards)
        
        boardDao.deleteAllBoards()
        
        val allBoards = boardDao.getAllBoardsSync()
        assertTrue(allBoards.isEmpty())
    }
    
    @Test
    fun observeBoards_excludesDeletedBoards() = runTest {
        val activeBoard = createTestBoard(id = 1, deletedAt = 0)
        val deletedBoard = createTestBoard(id = 2, deletedAt = 1234567890)
        
        boardDao.insertBoards(boards = listOf(activeBoard, deletedBoard))
        
        val boards = boardDao.observeBoards().first()
        assertEquals(expected = 1, actual = boards.size)
        assertEquals(expected = 1, actual = boards[0].id)
    }
    
    @Test
    fun observeBoards_excludesPendingDeleteBoards() = runTest {
        val activeBoard = createTestBoard(id = 1, syncStatus = SyncStatus.SYNCED)
        val pendingDeleteBoard = createTestBoard(id = 2, syncStatus = SyncStatus.PENDING_DELETE)
        
        boardDao.insertBoards(boards = listOf(activeBoard, pendingDeleteBoard))
        
        val boards = boardDao.observeBoards().first()
        assertEquals(expected = 1, actual = boards.size)
        assertEquals(expected = 1, actual = boards[0].id)
    }
    
    @Test
    fun observeBoards_orderedByLastModifiedDesc() = runTest {
        val board1 = createTestBoard(id = 1, lastModified = 1000L)
        val board2 = createTestBoard(id = 2, lastModified = 3000L)
        val board3 = createTestBoard(id = 3, lastModified = 2000L)
        
        boardDao.insertBoards(boards = listOf(board1, board2, board3))
        
        val boards = boardDao.observeBoards().first()
        assertEquals(expected = 3, actual = boards.size)
        assertEquals(expected = 2, actual = boards[0].id)
        assertEquals(expected = 3, actual = boards[1].id)
        assertEquals(expected = 1, actual = boards[2].id)
    }
    
    @Test
    fun getBoardsBySyncStatus_returnsCorrectBoards() = runTest {
        val syncedBoard = createTestBoard(id = 1, syncStatus = SyncStatus.SYNCED)
        val pendingBoard = createTestBoard(id = 2, syncStatus = SyncStatus.PENDING_UPDATE)
        val deleteBoard = createTestBoard(id = 3, syncStatus = SyncStatus.PENDING_DELETE)
        
        boardDao.insertBoards(boards = listOf(syncedBoard, pendingBoard, deleteBoard))
        
        val pendingBoards = boardDao.getBoardsBySyncStatus(status = SyncStatus.PENDING_UPDATE)
        assertEquals(expected = 1, actual = pendingBoards.size)
        assertEquals(expected = 2, actual = pendingBoards[0].id)
    }
    
    @Test
    fun updateSyncStatus_updatesSuccessfully() = runTest {
        val board = createTestBoard(id = 1, syncStatus = SyncStatus.PENDING_UPDATE)
        boardDao.insertBoard(board = board)
        
        boardDao.updateSyncStatus(boardId = 1, status = SyncStatus.SYNCED)
        
        val retrieved = boardDao.getBoardById(boardId = 1)
        assertNotNull(retrieved)
        assertEquals(expected = SyncStatus.SYNCED, actual = retrieved.syncStatus)
    }
    
    @Test
    fun insertBoard_withConflict_replacesExisting() = runTest {
        val original = createTestBoard(id = 1, title = "Original")
        val replacement = createTestBoard(id = 1, title = "Replacement")
        
        boardDao.insertBoard(board = original)
        boardDao.insertBoard(board = replacement)
        
        val allBoards = boardDao.getAllBoardsSync()
        assertEquals(expected = 1, actual = allBoards.size)
        assertEquals(expected = "Replacement", actual = allBoards[0].title)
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
        
        boardDao.insertBoard(board = board)
        
        val retrieved = boardDao.getBoardById(boardId = 42)
        assertNotNull(retrieved)
        assertEquals(expected = 42, actual = retrieved.id)
        assertEquals(expected = "Complex Board", actual = retrieved.title)
        assertEquals(expected = "FF5733", actual = retrieved.color)
        assertEquals(expected = true, actual = retrieved.archived)
        assertEquals(expected = "owner123", actual = retrieved.ownerUid)
        assertEquals(expected = "Owner Name", actual = retrieved.ownerDisplayName)
        assertEquals(expected = 1234567890L, actual = retrieved.lastModified)
        assertEquals(expected = "etag123", actual = retrieved.etag)
        assertEquals(expected = 2, actual = retrieved.shared)
        assertEquals(expected = 0, actual = retrieved.deletedAt)
        assertEquals(expected = true, actual = retrieved.permissionRead)
        assertEquals(expected = false, actual = retrieved.permissionEdit)
        assertEquals(expected = true, actual = retrieved.permissionManage)
        assertEquals(expected = false, actual = retrieved.permissionShare)
        assertEquals(expected = "off", actual = retrieved.settingsNotifyDue)
        assertEquals(expected = true, actual = retrieved.settingsCalendar)
        assertEquals(expected = SyncStatus.PENDING_CREATE, actual = retrieved.syncStatus)
        assertEquals(expected = 9876543210L, actual = retrieved.cachedAt)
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
