package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class BoardMappersTest {

    @Test
    fun `test BoardEntity toDomain mapping`() {
        val entity = BoardEntity(
            id = 1,
            title = "Test Board",
            color = "FF0000",
            archived = false,
            ownerUid = "user123",
            ownerDisplayName = "Test User",
            lastModified = 1234567890L,
            etag = "etag123",
            shared = 1,
            deletedAt = 0,
            permissionRead = true,
            permissionEdit = true,
            permissionManage = false,
            permissionShare = false,
            settingsNotifyDue = "assigned",
            settingsCalendar = true,
            syncStatus = SyncStatus.SYNCED,
            cachedAt = 1234567890L
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.title, domain.title)
        assertEquals(entity.color, domain.color)
        assertEquals(entity.archived, domain.archived)
        assertEquals(entity.ownerUid, domain.owner.uid)
        assertEquals(entity.ownerDisplayName, domain.owner.displayname)
        assertEquals(entity.lastModified, domain.lastModified)
        assertEquals(entity.etag, domain.etag)
        assertEquals(entity.shared, domain.shared)
        assertEquals(entity.deletedAt, domain.deletedAt)
        assertEquals(entity.permissionRead, domain.permissions.read)
        assertEquals(entity.permissionEdit, domain.permissions.edit)
        assertEquals(entity.permissionManage, domain.permissions.manage)
        assertEquals(entity.permissionShare, domain.permissions.share)
        assertEquals(entity.settingsNotifyDue, domain.settings.notifyDue)
        assertEquals(entity.settingsCalendar, domain.settings.calendar)
        assertEquals(entity.syncStatus, domain.syncStatus)
    }

    @Test
    fun `test Board toEntity mapping`() {
        val board = Board(
            id = 1,
            title = "Test Board",
            color = "FF0000",
            archived = false,
            owner = Owner(
                primaryKey = "pk123",
                uid = "user123",
                displayname = "Test User"
            ),
            permissions = Permissions(
                read = true,
                edit = true,
                manage = false,
                share = false
            ),
            lastModified = 1234567890L,
            etag = "etag123",
            shared = 1,
            deletedAt = 0,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            settings = BoardSettings(
                notifyDue = "assigned",
                calendar = true
            ),
            syncStatus = SyncStatus.SYNCED
        )

        val entity = board.toEntity()

        assertEquals(board.id, entity.id)
        assertEquals(board.title, entity.title)
        assertEquals(board.color, entity.color)
        assertEquals(board.archived, entity.archived)
        assertEquals(board.owner.uid, entity.ownerUid)
        assertEquals(board.owner.displayname, entity.ownerDisplayName)
        assertEquals(board.lastModified, entity.lastModified)
        assertEquals(board.etag, entity.etag)
        assertEquals(board.shared, entity.shared)
        assertEquals(board.deletedAt, entity.deletedAt)
        assertEquals(board.permissions.read, entity.permissionRead)
        assertEquals(board.permissions.edit, entity.permissionEdit)
        assertEquals(board.permissions.manage, entity.permissionManage)
        assertEquals(board.permissions.share, entity.permissionShare)
        assertEquals(board.settings.notifyDue, entity.settingsNotifyDue)
        assertEquals(board.settings.calendar, entity.settingsCalendar)
        assertEquals(SyncStatus.SYNCED, entity.syncStatus)
    }

    @Test
    fun `test roundtrip Board to Entity and back to Domain`() {
        val originalBoard = Board(
            id = 42,
            title = "Roundtrip Test",
            color = "00FF00",
            archived = true,
            owner = Owner(
                primaryKey = "pk456",
                uid = "user456",
                displayname = "Another User"
            ),
            permissions = Permissions(
                read = true,
                edit = false,
                manage = true,
                share = true
            ),
            lastModified = 9876543210L,
            etag = "etag456",
            shared = 0,
            deletedAt = 1000,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            settings = BoardSettings(
                notifyDue = "all",
                calendar = false
            ),
            syncStatus = SyncStatus.PENDING_UPDATE
        )

        val entity = originalBoard.toEntity()
        val roundtrippedBoard = entity.toDomain()

        assertEquals(originalBoard.id, roundtrippedBoard.id)
        assertEquals(originalBoard.title, roundtrippedBoard.title)
        assertEquals(originalBoard.color, roundtrippedBoard.color)
        assertEquals(originalBoard.archived, roundtrippedBoard.archived)
        assertEquals(originalBoard.owner.uid, roundtrippedBoard.owner.uid)
        assertEquals(originalBoard.owner.displayname, roundtrippedBoard.owner.displayname)
        assertEquals(originalBoard.permissions, roundtrippedBoard.permissions)
        assertEquals(originalBoard.settings, roundtrippedBoard.settings)
        assertEquals(SyncStatus.PENDING_UPDATE, roundtrippedBoard.syncStatus)
    }

    @Test
    fun `test Board with null syncStatus defaults to SYNCED`() {
        val board = Board(
            id = 1,
            title = "Test",
            color = "FFFFFF",
            archived = false,
            owner = Owner("pk", "uid", "name"),
            permissions = Permissions(true, true, true, true),
            lastModified = 0L,
            etag = "etag",
            shared = 0,
            deletedAt = 0,
            labels = emptyList(),
            acl = emptyList(),
            users = emptyList(),
            settings = BoardSettings("all", false),
            syncStatus = null
        )

        val entity = board.toEntity()

        assertEquals(SyncStatus.SYNCED, entity.syncStatus)
    }
}
