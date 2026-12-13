package com.desarrollodroide.nextcloudapps.domain.repository.news

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository for News app preferences/settings persistence.
 */
interface NewsPreferencesRepository {

    // Display Settings
    fun getShowThumbnails(): StateFlow<Boolean>
    suspend fun setShowThumbnails(enabled: Boolean)

    fun getDimReadArticles(): StateFlow<Boolean>
    suspend fun setDimReadArticles(enabled: Boolean)

    /** COMMON-31: «ocultar carpetas vacías» existía en el modelo pero no se guardaba en ningún sitio. */
    fun getHideEmptyFolders(): StateFlow<Boolean>
    suspend fun setHideEmptyFolders(enabled: Boolean)

    fun getImagePosition(): StateFlow<String>
    suspend fun setImagePosition(position: String)

    fun getImageSize(): StateFlow<String>
    suspend fun setImageSize(size: String)

    // Navigation Settings
    fun getFolderTapBehavior(): StateFlow<String>
    suspend fun setFolderTapBehavior(behavior: String)

    // Reading Settings
    fun getMarkReadOnOpen(): StateFlow<Boolean>
    suspend fun setMarkReadOnOpen(enabled: Boolean)

    fun getMarkReadOnScroll(): StateFlow<Boolean>
    suspend fun setMarkReadOnScroll(enabled: Boolean)

    fun getOpenInExternalBrowser(): StateFlow<Boolean>
    suspend fun setOpenInExternalBrowser(enabled: Boolean)

    // Sync Settings
    fun getRefreshOnOpen(): StateFlow<Boolean>
    suspend fun setRefreshOnOpen(enabled: Boolean)

    // Article Settings
    fun getSortNewestFirst(): StateFlow<Boolean>
    suspend fun setSortNewestFirst(enabled: Boolean)

    fun getSortOption(): StateFlow<String>
    suspend fun setSortOption(option: String)

    fun getSwipeLeftAction(): StateFlow<String>
    suspend fun setSwipeLeftAction(action: String)

    fun getSwipeRightAction(): StateFlow<String>
    suspend fun setSwipeRightAction(action: String)
}
