package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateFolderRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.ShareDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.TagDTO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for the Bookmarks DTO↔Domain network mappers. Pure functions, untested until now
 * (DECK_UNIT_TESTS_PENDING "Network Mappers" gap). The interesting case is [FolderDTO.toDomain]
 * coalescing a missing/null `parent_folder` to -1 (root) — trashed folders come back without it
 * and a required field would crash the Trash filter (P0-11).
 */
class BookmarksMappersTest {

    // ==================== Bookmark ====================

    @Test
    fun bookmarkDto_toDomain_mapsAllFields() {
        val dto = BookmarkDTO(
            id = 7,
            url = "https://example.com",
            target = "_blank",
            title = "Example",
            description = "desc",
            added = 1000L,
            lastmodified = 2000L,
            clickcount = 4,
            available = false,
            archivedFile = 99,
            userId = "alice",
            tags = listOf("kotlin", "android"),
            folders = listOf(1, 2),
            htmlContent = "<p>x</p>",
            textContent = "x"
        )

        val domain = dto.toDomain()

        assertEquals(7, domain.id)
        assertEquals("https://example.com", domain.url)
        assertEquals("_blank", domain.target)
        assertEquals("Example", domain.title)
        assertEquals("desc", domain.description)
        assertEquals(1000L, domain.added)
        assertEquals(2000L, domain.lastmodified)
        assertEquals(4, domain.clickcount)
        assertEquals(false, domain.available)
        assertEquals(99, domain.archivedFile)
        assertEquals("alice", domain.userId)
        assertEquals(listOf("kotlin", "android"), domain.tags)
        assertEquals(listOf(1, 2), domain.folders)
        assertEquals("<p>x</p>", domain.htmlContent)
        assertEquals("x", domain.textContent)
    }

    @Test
    fun bookmark_toDTO_roundTrips() {
        val domain = Bookmark(
            id = 7,
            url = "https://example.com",
            title = "Example",
            added = 1000L,
            tags = listOf("a"),
            folders = listOf(3)
        )

        assertEquals(domain, domain.toDTO().toDomain())
    }

    @Test
    fun bookmarkResponseDto_toDomain_mapsItemAndData() {
        val dto = BookmarkResponseDTO(
            status = "success",
            item = BookmarkDTO(id = 1, url = "https://a.com", title = "A", added = 1L),
            data = listOf(
                BookmarkDTO(id = 2, url = "https://b.com", title = "B", added = 2L),
                BookmarkDTO(id = 3, url = "https://c.com", title = "C", added = 3L)
            )
        )

        val domain = dto.toDomain()

        assertEquals("success", domain.status)
        assertEquals(1, domain.item?.id)
        assertEquals(listOf(2, 3), domain.data?.map { it.id })
    }

    @Test
    fun createBookmarkRequest_toDTO_mapsFields() {
        val dto = CreateBookmarkRequest(
            url = "https://x.com",
            title = "X",
            description = "d",
            tags = listOf("t"),
            folders = listOf(5)
        ).toDTO()

        assertEquals("https://x.com", dto.url)
        assertEquals("X", dto.title)
        assertEquals("d", dto.description)
        assertEquals(listOf("t"), dto.tags)
        assertEquals(listOf(5), dto.folders)
    }

    @Test
    fun updateBookmarkRequest_toDTO_preservesNulls() {
        val dto = UpdateBookmarkRequest(title = "only title").toDTO()

        assertEquals("only title", dto.title)
        assertNull(dto.url)
        assertNull(dto.description)
        assertNull(dto.tags)
        assertNull(dto.folders)
    }

    // ==================== Folder ====================

    @Test
    fun folderDto_toDomain_nullParentFolder_becomesRoot() {
        // Trashed folders (GET /folder/deleted) come back without `parent_folder`.
        val domain = FolderDTO(id = 5, title = "Trashed", parentFolder = null).toDomain()

        assertEquals(-1, domain.parentFolder)
    }

    @Test
    fun folderDto_toDomain_presentParentFolder_preserved() {
        val domain = FolderDTO(id = 5, title = "Child", parentFolder = 3).toDomain()

        assertEquals(3, domain.parentFolder)
    }

    @Test
    fun folderDto_toDomain_mapsNestedChildrenRecursively() {
        val dto = FolderDTO(
            id = 1,
            title = "Root",
            parentFolder = -1,
            children = listOf(FolderDTO(id = 2, title = "Sub", parentFolder = 1))
        )

        val domain = dto.toDomain()

        assertEquals(1, domain.children?.size)
        assertEquals(2, domain.children?.first()?.id)
        assertEquals(1, domain.children?.first()?.parentFolder)
    }

    @Test
    fun folderResponseDto_toDomain_coalescesNullParentsInData() {
        val dto = FolderResponseDTO(
            status = "success",
            data = listOf(
                FolderDTO(id = 1, title = "A", parentFolder = null),
                FolderDTO(id = 2, title = "B", parentFolder = 1)
            )
        )

        val domain = dto.toDomain()

        assertEquals("success", domain.status)
        assertEquals(listOf(-1, 1), domain.data?.map { it.parentFolder })
    }

    @Test
    fun createFolderRequest_toDTO_mapsParentFolder() {
        val dto = CreateFolderRequest(title = "New", parentFolder = 8).toDTO()

        assertEquals("New", dto.title)
        assertEquals(8, dto.parentFolder)
    }

    @Test
    fun updateFolderRequest_toDTO_preservesNulls() {
        val dto = UpdateFolderRequest(title = "Renamed").toDTO()

        assertEquals("Renamed", dto.title)
        assertNull(dto.parentFolder)
    }

    // ==================== Tag ====================

    @Test
    fun tagDto_toDomain_mapsNameAndCount() {
        assertEquals(12, TagDTO(name = "kotlin", count = 12).toDomain().count)
        assertEquals("kotlin", TagDTO(name = "kotlin", count = 12).toDomain().name)
    }

    @Test
    fun tagDto_toDomain_nullCountPreserved() {
        assertNull(TagDTO(name = "kotlin", count = null).toDomain().count)
    }

    // ==================== Share ====================

    @Test
    fun shareDto_toDomain_mapsAllFields() {
        val domain = ShareDTO(
            id = 1,
            folderId = 5,
            participant = "bob",
            type = 0,
            canWrite = true,
            canShare = false
        ).toDomain()

        assertEquals(1, domain.id)
        assertEquals(5, domain.folderId)
        assertEquals("bob", domain.participant)
        assertEquals(0, domain.type)
        assertTrue(domain.canWrite)
        assertEquals(false, domain.canShare)
    }

    @Test
    fun share_toDTO_roundTrips() {
        val domain = Share(id = 1, folderId = 5, participant = "bob", type = 1, canWrite = true, canShare = true)

        assertEquals(domain, domain.toDTO().toDomain())
    }
}
