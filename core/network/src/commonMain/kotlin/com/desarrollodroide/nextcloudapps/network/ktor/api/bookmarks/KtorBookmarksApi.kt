package com.desarrollodroide.nextcloudapps.network.ktor.api.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.Json

internal class KtorBookmarksApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : BookmarksApi {
    
    private val logger = Logger.withTag("KtorBookmarksApi")
    
    companion object {
        private const val API_BASE_PATH = "/index.php/apps/bookmarks/public/rest/v2"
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
    ): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark"
        logger.d { "🌐 API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)

            tags.forEach { parameter("tags[]", it) }
            // VERIFY (NAS): sending `folder=-1` explicitly is expected to filter to root-only
            // bookmarks ("No folder"). This is UNVERIFIED against the server — historically the
            // client OMITTED the param for -1 (meaning "all"). If the NAS returns ALL bookmarks
            // for folder=-1, the fallback is to filter locally by `bookmark.folders.contains(-1)`
            // (see BookmarksViewModel.applyBookmarksFilter for the local ROOT variant).
            if (rootOnly) {
                parameter("folder", -1)
            } else if (folder != -1) {
                parameter("folder", folder)
            }
            url?.let { parameter("url", it) }
            parameter("page", page)
            parameter("limit", limit)
            parameter("sortby", sortBy)
            // clickcount requires explicit descending order to show most-clicked first
            if (sortBy == "clickcount") parameter("order", "desc")
            search.forEach { parameter("search[]", it) }
            if (search.isNotEmpty()) parameter("conjunction", conjunction)
            unavailable?.let { parameter("unavailable", it) }
            archived?.let { parameter("archived", it) }
            untagged?.let { parameter("untagged", it) }
            // Nextcloud API expects boolean string true/false for duplicated filter
            duplicated?.let { parameter("duplicated", it) }
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch bookmarks: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        logger.d { "📦 API Response - Fetched bookmarks" }
        return json.decodeFromString(responseText)
    }
    
    override suspend fun createBookmark(request: CreateBookmarkRequestDTO): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark"
        logger.d { "🌐 API Request - POST $requestUrl" }
        logger.d { "Creating bookmark: ${request.url}" }
        
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateBookmarkRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.bodyAsText()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to create bookmark. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to create bookmark: ${response.status}. Error: $errorBody"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getBookmark(id: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/$id"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch bookmark: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun updateBookmark(id: Int, request: UpdateBookmarkRequestDTO): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/$id"
        logger.d { "🌐 API Request - PUT $requestUrl" }
        
        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateBookmarkRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update bookmark: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun deleteBookmark(id: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/$id"
        logger.d { "🌐 API Request - DELETE $requestUrl" }
        
        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete bookmark: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getBookmarkImage(id: Int): ByteArray {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/$id/image"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch bookmark image: ${response.status}"
            )
        }
        
        return response.body()
    }
    
    override suspend fun getBookmarkFavicon(id: Int): ByteArray {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/$id/favicon"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch bookmark favicon: ${response.status}"
            )
        }
        
        return response.body()
    }
    
    override suspend fun exportBookmarks(): String {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/export"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to export bookmarks: ${response.status}"
            )
        }
        
        return response.bodyAsText()
    }
    
    override suspend fun clickBookmark(url: String): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/click"
        logger.d { "🌐 API Request - POST $requestUrl?url=$url" }
        
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            parameter("url", url)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to register bookmark click: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    // Folder operations
    override suspend fun getFolderHierarchy(root: Int, layers: Int?): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            if (root != -1) parameter("root", root)
            layers?.let { parameter("layers", it) }
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folder hierarchy: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        logger.d { "📦 API Response - Fetched folder hierarchy" }
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getFolder(id: Int): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$id"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folder: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun createFolder(request: CreateFolderRequestDTO): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder"
        logger.d { "🌐 API Request - POST $requestUrl" }
        logger.d { "Creating folder: ${request.title}" }
        
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateFolderRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create folder: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun updateFolder(id: Int, request: UpdateFolderRequestDTO): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$id"
        logger.d { "🌐 API Request - PUT $requestUrl" }
        
        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateFolderRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update folder: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun deleteFolder(id: Int): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$id"
        logger.d { "🌐 API Request - DELETE $requestUrl" }
        
        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete folder: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getFolderContents(folderId: Int, layers: Int): FolderContentsResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/children"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            parameter("layers", layers)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folder contents: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getFolderCount(folderId: Int): FolderCountResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/count"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folder count: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getFolderChildOrder(folderId: Int, layers: Int): FolderChildOrderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/childorder"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            parameter("layers", layers)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folder child order: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun setFolderChildOrder(
        folderId: Int,
        order: List<FolderChildOrderDTO>
    ): FolderChildOrderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/childorder"
        logger.d { "🌐 API Request - PATCH $requestUrl" }
        
        val requestBody = FolderChildOrderRequestDTO(data = order)
        
        val response = httpClient.patch(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(FolderChildOrderRequestDTO.serializer(), requestBody))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to set folder child order: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun addBookmarkToFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/bookmarks/$bookmarkId"
        logger.d { "🌐 API Request - POST $requestUrl" }
        
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to add bookmark to folder: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun removeBookmarkFromFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/bookmarks/$bookmarkId"
        logger.d { "🌐 API Request - DELETE $requestUrl" }
        
        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to remove bookmark from folder: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getFolderPublicToken(folderId: Int): PublicTokenResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/publictoken"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to get folder public token: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun createFolderPublicToken(folderId: Int): PublicTokenResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/publictoken"
        logger.d { "🌐 API Request - POST $requestUrl" }
        
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create folder public token: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun deleteFolderPublicToken(folderId: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/publictoken"
        logger.d { "🌐 API Request - DELETE $requestUrl" }
        
        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete folder public token: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getFolderHash(folderId: Int, fields: List<String>): FolderHashResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/hash"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            fields.forEach { parameter("fields[]", it) }
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to get folder hash: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun importBookmarksToFolder(folderId: Int, htmlContent: String): FolderContentsResponseDTO {
        // TODO: Import functionality is better handled through the web interface
        // This endpoint requires multipart/form-data upload of HTML files which is complex
        // and the web interface already provides a good user experience for this
        throw NotImplementedError("Bookmark import is recommended to be done through the Nextcloud web interface")
    }

    override suspend fun getSharedFolders(): SharedFoldersResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/shared"
        logger.d { "🌐 API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch shared folders: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }

    // Trash / soft-delete operations ----------------------------------------

    override suspend fun getDeletedBookmarks(): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/bookmark/deleted"
        logger.d { "🌐 API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) { nextcloudHeaders(session) }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to fetch deleted bookmarks: ${response.status}")
        }
        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun getDeletedFolders(): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/deleted"
        logger.d { "🌐 API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) { nextcloudHeaders(session) }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to fetch deleted folders: ${response.status}")
        }
        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun undeleteBookmark(folderId: Int, bookmarkId: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/bookmarks/$bookmarkId/undelete"
        logger.d { "🌐 API Request - POST $requestUrl" }

        val response = httpClient.post(requestUrl) { nextcloudHeaders(session) }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to undelete bookmark: ${response.status}")
        }
        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun undeleteFolder(folderId: Int): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/undelete"
        logger.d { "🌐 API Request - POST $requestUrl" }

        val response = httpClient.post(requestUrl) { nextcloudHeaders(session) }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to undelete folder: ${response.status}")
        }
        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun emptyTrash() {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/deleted"
        logger.d { "🌐 API Request - DELETE $requestUrl (empty trash)" }

        val response = httpClient.delete(requestUrl) { nextcloudHeaders(session) }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to empty trash: ${response.status}")
        }
    }

    override suspend fun hardDeleteBookmarkInFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/bookmarks/$bookmarkId"
        logger.d { "🌐 API Request - DELETE $requestUrl?hardDelete=true" }

        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
            parameter("hardDelete", "true")
        }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to hard-delete bookmark: ${response.status}")
        }
        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun hardDeleteFolder(folderId: Int): FolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId"
        logger.d { "🌐 API Request - DELETE $requestUrl?hardDelete=true" }

        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
            parameter("hardDelete", "true")
        }
        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to hard-delete folder: ${response.status}")
        }
        return json.decodeFromString(response.bodyAsText())
    }

    // Tag operations
    override suspend fun getTags(): List<String> {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/tag"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch tags: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun deleteTag(tag: String): TagResponseDTO {
        val session = sessionProvider()
        // DATA-41: el nombre del tag va en el PATH y hay que escaparlo. Un tag con `/` parte la
        // ruta y pega contra otro endpoint; con `#` se trunca en el fragmento; con espacios o
        // acentos la petición sale malformada. Y son nombres que escribe el usuario.
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/tag/${tag.encodeURLPathPart()}"
        logger.d { "🌐 API Request - DELETE $requestUrl" }
        
        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete tag: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun renameTag(oldTag: String, request: RenameTagRequestDTO): TagResponseDTO {
        val session = sessionProvider()
        // DATA-41: ver deleteTag — el nombre lo escribe el usuario, se escapa.
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/tag/${oldTag.encodeURLPathPart()}"
        logger.d { "🌐 API Request - PUT $requestUrl" }
        
        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RenameTagRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to rename tag: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    // Share operations
    override suspend fun getFolderShares(folderId: Int): ShareResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/shares"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folder shares: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun createShare(folderId: Int, request: CreateShareRequestDTO): ShareResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folder/$folderId/shares"
        logger.d { "🌐 API Request - POST $requestUrl" }
        
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateShareRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create share: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun getShare(shareId: Int): ShareResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/share/$shareId"
        logger.d { "🌐 API Request - GET $requestUrl" }
        
        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch share: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun updateShare(shareId: Int, request: UpdateShareRequestDTO): ShareResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/share/$shareId"
        logger.d { "🌐 API Request - PUT $requestUrl" }
        
        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateShareRequestDTO.serializer(), request))
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update share: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
    
    override suspend fun deleteShare(shareId: Int): ShareResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/share/$shareId"
        logger.d { "🌐 API Request - DELETE $requestUrl" }
        
        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete share: ${response.status}"
            )
        }
        
        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
}
