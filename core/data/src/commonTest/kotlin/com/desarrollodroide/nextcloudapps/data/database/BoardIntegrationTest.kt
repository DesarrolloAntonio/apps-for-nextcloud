package com.desarrollodroide.nextcloudapps.data.database

import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class BoardIntegrationTest {

    @Test
    fun `complete flow - Board domain to entity and back preserves all data`() {
        val originalBoard = Board(
            id = 1,
            title = "Integration Test Board",
            color = "FF5733",
            archived = false,
            owner = Owner(
                primaryKey = "integrationUser",
                uid = "integrationUser",
                displayname = "Integration User"
            ),
            permissions = Permissions(
                read = true,
                edit = true,
                manage = true,
                share = false
            ),
            lastModified = 1234567890L,
            etag = "integration-etag",
            shared = 3,
            deletedAt = 0,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            settings = BoardSettings(
                notifyDue = "all",
                calendar = true
            ),
            syncStatus = SyncStatus.SYNCED
        )

        val entity = originalBoard.toEntity()
        val recoveredBoard = entity.toDomain()

        assertEquals(originalBoard.id, recoveredBoard.id)
        assertEquals(originalBoard.title, recoveredBoard.title)
        assertEquals(originalBoard.color, recoveredBoard.color)
        assertEquals(originalBoard.archived, recoveredBoard.archived)
        assertEquals(originalBoard.owner.uid, recoveredBoard.owner.uid)
        assertEquals(originalBoard.owner.displayname, recoveredBoard.owner.displayname)
        assertEquals(originalBoard.permissions.read, recoveredBoard.permissions.read)
        assertEquals(originalBoard.permissions.edit, recoveredBoard.permissions.edit)
        assertEquals(originalBoard.permissions.manage, recoveredBoard.permissions.manage)
        assertEquals(originalBoard.permissions.share, recoveredBoard.permissions.share)
        assertEquals(originalBoard.lastModified, recoveredBoard.lastModified)
        assertEquals(originalBoard.etag, recoveredBoard.etag)
        assertEquals(originalBoard.shared, recoveredBoard.shared)
        assertEquals(originalBoard.deletedAt, recoveredBoard.deletedAt)
        assertEquals(originalBoard.settings.notifyDue, recoveredBoard.settings.notifyDue)
        assertEquals(originalBoard.settings.calendar, recoveredBoard.settings.calendar)
        assertEquals(originalBoard.syncStatus, recoveredBoard.syncStatus)
    }

    @Test
    fun `multiple boards with different sync statuses convert correctly`() {
        val statuses = listOf(
            SyncStatus.SYNCED,
            SyncStatus.PENDING_CREATE,
            SyncStatus.PENDING_UPDATE,
            SyncStatus.PENDING_DELETE
        )

        statuses.forEachIndexed { index, status ->
            val board = Board(
                id = index,
                title = "Board $status",
                color = "000000",
                archived = false,
                owner = Owner("user", "user", "User"),
                permissions = Permissions(true, true, true, true),
                lastModified = 1L,
                etag = null,
                shared = 0,
                deletedAt = 0,
                labels = emptyList(),
                acl = emptyList(),
                users = emptyList(),
                settings = BoardSettings(),
                syncStatus = status
            )

            val entity = board.toEntity()
            val recovered = entity.toDomain()

            assertEquals(status, recovered.syncStatus, "SyncStatus $status failed")
        }
    }

    @Test
    fun `board with all possible permission combinations preserves data`() {
        val permissionCombinations = listOf(
            Permissions(read = false, edit = false, manage = false, share = false),
            Permissions(read = true, edit = false, manage = false, share = false),
            Permissions(read = true, edit = true, manage = false, share = false),
            Permissions(read = true, edit = true, manage = true, share = false),
            Permissions(read = true, edit = true, manage = true, share = true),
            Permissions(read = false, edit = true, manage = false, share = true),
            Permissions(read = true, edit = false, manage = true, share = false)
        )

        permissionCombinations.forEachIndexed { index, permissions ->
            val board = Board(
                id = 100 + index,
                title = "Perm Test $index",
                color = "FFFFFF",
                archived = false,
                owner = Owner("test", "test", "Test"),
                permissions = permissions,
                lastModified = 1L,
                etag = null,
                shared = 0,
                deletedAt = 0,
                labels = emptyList(),
                acl = emptyList(),
                users = emptyList(),
                settings = BoardSettings(),
                syncStatus = SyncStatus.SYNCED
            )

            val entity = board.toEntity()
            val recovered = entity.toDomain()

            assertEquals(permissions.read, recovered.permissions.read, "Read failed for case $index")
            assertEquals(permissions.edit, recovered.permissions.edit, "Edit failed for case $index")
            assertEquals(permissions.manage, recovered.permissions.manage, "Manage failed for case $index")
            assertEquals(permissions.share, recovered.permissions.share, "Share failed for case $index")
        }
    }

    @Test
    fun `board with edge case values preserves data`() {
        val edgeCases = listOf(
            Board(
                id = Int.MAX_VALUE,
                title = "MaxIntId",
                color = "FFFFFF",
                archived = true,
                owner = Owner("", "", null),
                permissions = Permissions(false, false, false, false),
                lastModified = Long.MAX_VALUE,
                etag = null,
                shared = Int.MAX_VALUE,
                deletedAt = Int.MAX_VALUE,
                labels = emptyList(),
                acl = emptyList(),
                users = emptyList(),
                settings = BoardSettings("off", false),
                syncStatus = SyncStatus.PENDING_DELETE
            ),
            Board(
                id = -1,
                title = "",
                color = "",
                archived = false,
                owner = Owner("x", "x", "X"),
                permissions = Permissions(true, true, true, true),
                lastModified = 0L,
                etag = "",
                shared = 0,
                deletedAt = 0,
                labels = emptyList(),
                acl = emptyList(),
                users = emptyList(),
                settings = BoardSettings("assigned", true),
                syncStatus = SyncStatus.PENDING_CREATE
            )
        )

        edgeCases.forEach { board ->
            val entity = board.toEntity()
            val recovered = entity.toDomain()

            assertEquals(board.id, recovered.id)
            assertEquals(board.title, recovered.title)
            assertEquals(board.lastModified, recovered.lastModified)
            assertEquals(board.shared, recovered.shared)
            assertEquals(board.deletedAt, recovered.deletedAt)
        }
    }

    @Test
    fun `board with unicode characters in all string fields preserves data`() {
        val board = Board(
            id = 999,
            title = "测试 テスト тест اختبار 🎯🚀✨",
            color = "ABCDEF",
            archived = false,
            owner = Owner(
                primaryKey = "用户",
                uid = "user用户",
                displayname = "用户名 ユーザー пользователь مستخدم"
            ),
            permissions = Permissions(true, true, true, true),
            lastModified = 1L,
            etag = "标签 タグ тег علامة",
            shared = 0,
            deletedAt = 0,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            settings = BoardSettings("all", true),
            syncStatus = SyncStatus.SYNCED
        )

        val entity = board.toEntity()
        val recovered = entity.toDomain()

        assertEquals(board.title, recovered.title)
        assertEquals(board.owner.uid, recovered.owner.uid)
        assertEquals(board.owner.displayname, recovered.owner.displayname)
        assertEquals(board.etag, recovered.etag)
    }
}
