package com.desarrollodroide.nextcloudapps.domain.repository.news

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.*
import kotlinx.coroutines.flow.Flow

interface NewsRepository {

    // Folder operations
    suspend fun getFolders(account: NextcloudAccount): Result<List<NewsFolder>>

    suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder>

    suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit>

    suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit>

    suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long): Result<Unit>

    // Feed operations
    suspend fun getFeeds(account: NextcloudAccount): Result<List<NewsFeed>>

    suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long? = null): Result<NewsFeed>

    suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit>

    suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit>

    suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit>

    suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long): Result<Unit>

    // Item operations
    suspend fun getItems(
        account: NextcloudAccount,
        batchSize: Int = -1,
        offset: Long = 0,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0,
        getRead: Boolean = true,
        oldestFirst: Boolean = false
    ): Result<List<NewsItem>>

    suspend fun getUnreadItems(account: NextcloudAccount): Result<List<NewsItem>>

    suspend fun getStarredItems(account: NextcloudAccount): Result<List<NewsItem>>

    suspend fun getUpdatedItems(
        account: NextcloudAccount,
        lastModified: Long,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0
    ): Result<List<NewsItem>>

    suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit>

    /** Marca leídos exactamente [itemIds] — el alcance es la lista, no un corte por id (QA-A4-01). */
    suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    /**
     * Un artículo **entero** —con su cuerpo sin recortar— desde Room (QA-A13-04).
     *
     * Las listas de toda la cuenta traen el cuerpo recortado para no meter 50 MB en memoria; el
     * detalle necesita el texto completo, y lo pide por id.
     */
    suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem?

    /**
     * Baja los artículos **más antiguos** que el más viejo que ya hay en Room, por páginas, hasta
     * una página corta. Devuelve cuántos guardó.
     *
     * QA17-02-06: si la primera sincronización se cortaba a medias (sin red, app cerrada), los
     * feeds ya estaban guardados, así que nunca se repetía, y el pull delta sólo trae lo modificado
     * después del artículo más nuevo: la cuenta se quedaba para siempre con lo que llegó (400 de
     * 4.653 artículos, medido). Con la bajada completa, la primera página ya viene vacía: una
     * petición por sync.
     */
    suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> = Result.success(0)

    // Status operations
    suspend fun getVersion(account: NextcloudAccount): Result<String>

    suspend fun getStatus(account: NextcloudAccount): Result<NewsStatus>

    // Flow operations for reactive UI
    fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>>

    fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>>

    fun observeItems(
        account: NextcloudAccount,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0
    ): Flow<List<NewsItem>>

    fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>>

    fun observeStarredItems(account: NextcloudAccount): Flow<List<NewsItem>>

    fun observeStarredCount(account: NextcloudAccount): Flow<Int>

    // Initial sync
    suspend fun performInitialSync(
        account: NextcloudAccount,
        onProgress: ((itemsSynced: Int) -> Unit)? = null
    ): Result<Unit>

    // Regular sync
    suspend fun syncItems(account: NextcloudAccount, lastModified: Long): Result<Unit>

    // Cache management
    suspend fun clearLocalCache()
}
