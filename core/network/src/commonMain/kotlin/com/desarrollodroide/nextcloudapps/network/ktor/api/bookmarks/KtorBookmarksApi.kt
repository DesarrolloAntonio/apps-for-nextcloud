package com.desarrollodroide.nextcloudapps.network.ktor.api.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.*
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.Json

internal class KtorBookmarksApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : BookmarksApi {

    private val requests =
        NextcloudRequests(httpClient, sessionProvider, API_BASE_PATH, Logger.withTag("KtorBookmarksApi"))

    private companion object {
        const val API_BASE_PATH = "/index.php/apps/bookmarks/public/rest/v2"
        const val LIST_REQUEST_TIMEOUT_MS = 120_000L
        const val LIST_SOCKET_TIMEOUT_MS = 60_000L
    }

    override suspend fun getBookmarks(
        tags: List<String>,
        folder: Int,
        url: String?,
        page: Int,
        limit: Int,
        sortBy: String,
        search: List<String>,
        conjunction: String,
        unavailable: Boolean?,
        archived: Boolean?,
        untagged: Boolean?,
        duplicated: Boolean?,
        rootOnly: Boolean
    ): BookmarkResponseDTO =
        requests.send("fetch bookmarks", HttpMethod.Get, "/bookmark") {
            // Each bookmark comes with the whole text of its page, and the API has no way to leave it out: with the
            // general timeouts, the list would never arrive from a slow server.
            timeout {
                requestTimeoutMillis = LIST_REQUEST_TIMEOUT_MS
                socketTimeoutMillis = LIST_SOCKET_TIMEOUT_MS
            }

            tags.forEach { parameter("tags[]", it) }
            // `folder=-1` asks for the root bookmarks only ("No folder"); leaving the parameter out asks for
            // all of them. NOT verified against a server: if one returned ALL the bookmarks for -1, filter
            // locally by `bookmark.folders.contains(-1)`, as BookmarksViewModel.applyBookmarksFilter does.
            if (rootOnly) {
                parameter("folder", -1)
            } else if (folder != -1) {
                parameter("folder", folder)
            }
            parameter("url", url)
            parameter("page", page)
            parameter("limit", limit)
            parameter("sortby", sortBy)
            // clickcount requires explicit descending order to show most-clicked first
            if (sortBy == "clickcount") parameter("order", "desc")
            search.forEach { parameter("search[]", it) }
            if (search.isNotEmpty()) parameter("conjunction", conjunction)
            parameter("unavailable", unavailable)
            parameter("archived", archived)
            parameter("untagged", untagged)
            // Nextcloud API expects boolean string true/false for duplicated filter
            parameter("duplicated", duplicated)
        }.decode(json)

    override suspend fun createBookmark(request: CreateBookmarkRequestDTO): BookmarkResponseDTO =
        requests.send("create bookmark", HttpMethod.Post, "/bookmark", saysWhy = true) { setBody(request) }.decode(json)

    override suspend fun getBookmark(id: Int): BookmarkResponseDTO =
        requests.send("fetch bookmark", HttpMethod.Get, "/bookmark/$id").decode(json)

    override suspend fun updateBookmark(id: Int, request: UpdateBookmarkRequestDTO): BookmarkResponseDTO =
        requests.send("update bookmark", HttpMethod.Put, "/bookmark/$id") { setBody(request) }.decode(json)

    override suspend fun clickBookmark(url: String): BookmarkResponseDTO =
        requests.send("register bookmark click", HttpMethod.Post, "/bookmark/click") {
            parameter("url", url)
        }.decode(json)

    // Folder operations
    override suspend fun getFolderHierarchy(root: Int, layers: Int?): FolderResponseDTO =
        requests.send("fetch folder hierarchy", HttpMethod.Get, "/folder") {
            if (root != -1) parameter("root", root)
            parameter("layers", layers)
        }.decode(json)

    override suspend fun getFolder(id: Int): FolderResponseDTO =
        requests.send("fetch folder", HttpMethod.Get, "/folder/$id").decode(json)

    override suspend fun createFolder(request: CreateFolderRequestDTO): FolderResponseDTO =
        requests.send("create folder", HttpMethod.Post, "/folder") { setBody(request) }.decode(json)

    override suspend fun updateFolder(id: Int, request: UpdateFolderRequestDTO): FolderResponseDTO =
        requests.send("update folder", HttpMethod.Put, "/folder/$id") { setBody(request) }.decode(json)

    override suspend fun deleteFolder(id: Int): FolderResponseDTO =
        requests.send("delete folder", HttpMethod.Delete, "/folder/$id").decode(json)

    override suspend fun addBookmarkToFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO =
        requests.send("add bookmark to folder", HttpMethod.Post, "/folder/$folderId/bookmarks/$bookmarkId").decode(json)

    override suspend fun removeBookmarkFromFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO =
        requests.send("remove bookmark from folder", HttpMethod.Delete, "/folder/$folderId/bookmarks/$bookmarkId")
            .decode(json)

    override suspend fun getFolderPublicToken(folderId: Int): PublicTokenResponseDTO =
        requests.send("get folder public token", HttpMethod.Get, "/folder/$folderId/publictoken").decode(json)

    override suspend fun createFolderPublicToken(folderId: Int): PublicTokenResponseDTO =
        requests.send("create folder public token", HttpMethod.Post, "/folder/$folderId/publictoken").decode(json)

    override suspend fun deleteFolderPublicToken(folderId: Int): BookmarkResponseDTO =
        requests.send("delete folder public token", HttpMethod.Delete, "/folder/$folderId/publictoken").decode(json)

    override suspend fun getFolderHash(folderId: Int, fields: List<String>): FolderHashResponseDTO =
        requests.send("get folder hash", HttpMethod.Get, "/folder/$folderId/hash") {
            fields.forEach { parameter("fields[]", it) }
        }.decode(json)

    override suspend fun getSharedFolders(): SharedFoldersResponseDTO =
        requests.send("fetch shared folders", HttpMethod.Get, "/folder/shared").decode(json)

    // Trash operations
    override suspend fun getDeletedBookmarks(): BookmarkResponseDTO =
        requests.send("fetch deleted bookmarks", HttpMethod.Get, "/bookmark/deleted").decode(json)

    override suspend fun getDeletedFolders(): FolderResponseDTO =
        requests.send("fetch deleted folders", HttpMethod.Get, "/folder/deleted").decode(json)

    override suspend fun undeleteBookmark(folderId: Int, bookmarkId: Int): BookmarkResponseDTO =
        requests.send("undelete bookmark", HttpMethod.Post, "/folder/$folderId/bookmarks/$bookmarkId/undelete")
            .decode(json)

    override suspend fun undeleteFolder(folderId: Int): FolderResponseDTO =
        requests.send("undelete folder", HttpMethod.Post, "/folder/$folderId/undelete").decode(json)

    override suspend fun emptyTrash() {
        requests.send("empty trash", HttpMethod.Delete, "/folder/deleted")
    }

    override suspend fun hardDeleteBookmarkInFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO =
        requests.send("hard-delete bookmark", HttpMethod.Delete, "/folder/$folderId/bookmarks/$bookmarkId") {
            parameter("hardDelete", "true")
        }.decode(json)

    override suspend fun hardDeleteFolder(folderId: Int): FolderResponseDTO =
        requests.send("hard-delete folder", HttpMethod.Delete, "/folder/$folderId") {
            parameter("hardDelete", "true")
        }.decode(json)

    // Tag operations
    override suspend fun getTags(): List<String> =
        requests.send("fetch tags", HttpMethod.Get, "/tag").decode(json)

    override suspend fun deleteTag(tag: String): TagResponseDTO {
        // The tag name goes in the PATH and must be escaped. A tag with `/` splits the route and
        // hits another endpoint; with `#` it is cut at the fragment; with spaces or accents the
        // request is malformed. And these are names typed by the user.
        //
        // With `/` escaping it is not enough: Apache refuses the address. It is given first a name that can go in one,
        // always the same, so that if this is cut halfway the next try finds it.
        if ('/' in tag) {
            val reachable = "deleted_" + tag.replace('/', '_')
            renameTag(tag, RenameTagRequestDTO(name = reachable))
            return deleteTag(reachable)
        }
        return requests.send("delete tag", HttpMethod.Delete, "/tag/${tag.encodeURLPathPart()}").decode(json)
    }

    override suspend fun renameTag(oldTag: String, request: RenameTagRequestDTO): TagResponseDTO {
        // See deleteTag: the name is typed by the user, so it is escaped. One with `/` goes in the body.
        val response = if ('/' in oldTag) {
            requests.send("rename tag", HttpMethod.Post, "/tag") { setBody(request.copy(oldName = oldTag)) }
        } else {
            requests.send("rename tag", HttpMethod.Put, "/tag/${oldTag.encodeURLPathPart()}") { setBody(request) }
        }
        return response.decode(json)
    }

    // Share operations
    override suspend fun getFolderShares(folderId: Int): ShareResponseDTO =
        requests.send("fetch folder shares", HttpMethod.Get, "/folder/$folderId/shares").decode(json)

    override suspend fun createShare(folderId: Int, request: CreateShareRequestDTO): ShareResponseDTO =
        requests.send("create share", HttpMethod.Post, "/folder/$folderId/shares") { setBody(request) }.decode(json)

    override suspend fun updateShare(shareId: Int, request: UpdateShareRequestDTO): ShareResponseDTO =
        requests.send("update share", HttpMethod.Put, "/share/$shareId") { setBody(request) }.decode(json)

    override suspend fun deleteShare(shareId: Int): ShareResponseDTO =
        requests.send("delete share", HttpMethod.Delete, "/share/$shareId").decode(json)
}
