package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsPreferencesRepository
import kotlinx.coroutines.flow.StateFlow

class NewsPreferencesUseCase(
    private val preferencesRepository: NewsPreferencesRepository
) {
    // Display Settings
    fun getShowThumbnails(): StateFlow<Boolean> = preferencesRepository.getShowThumbnails()
    suspend fun setShowThumbnails(enabled: Boolean) = preferencesRepository.setShowThumbnails(enabled)

    fun getDimReadArticles(): StateFlow<Boolean> = preferencesRepository.getDimReadArticles()
    suspend fun setDimReadArticles(enabled: Boolean) = preferencesRepository.setDimReadArticles(enabled)

    // COMMON-31: este ajuste se perdía al reiniciar en las dos plataformas.
    fun getHideEmptyFolders(): StateFlow<Boolean> = preferencesRepository.getHideEmptyFolders()
    suspend fun setHideEmptyFolders(enabled: Boolean) = preferencesRepository.setHideEmptyFolders(enabled)

    fun getImagePosition(): StateFlow<String> = preferencesRepository.getImagePosition()
    suspend fun setImagePosition(position: String) = preferencesRepository.setImagePosition(position)

    fun getImageSize(): StateFlow<String> = preferencesRepository.getImageSize()
    suspend fun setImageSize(size: String) = preferencesRepository.setImageSize(size)

    // Navigation Settings
    fun getFolderTapBehavior(): StateFlow<String> = preferencesRepository.getFolderTapBehavior()
    suspend fun setFolderTapBehavior(behavior: String) = preferencesRepository.setFolderTapBehavior(behavior)

    // Reading Settings
    fun getMarkReadOnOpen(): StateFlow<Boolean> = preferencesRepository.getMarkReadOnOpen()
    suspend fun setMarkReadOnOpen(enabled: Boolean) = preferencesRepository.setMarkReadOnOpen(enabled)

    fun getMarkReadOnScroll(): StateFlow<Boolean> = preferencesRepository.getMarkReadOnScroll()
    suspend fun setMarkReadOnScroll(enabled: Boolean) = preferencesRepository.setMarkReadOnScroll(enabled)

    fun getOpenInExternalBrowser(): StateFlow<Boolean> = preferencesRepository.getOpenInExternalBrowser()
    suspend fun setOpenInExternalBrowser(enabled: Boolean) = preferencesRepository.setOpenInExternalBrowser(enabled)

    // Sync Settings
    fun getRefreshOnOpen(): StateFlow<Boolean> = preferencesRepository.getRefreshOnOpen()
    suspend fun setRefreshOnOpen(enabled: Boolean) = preferencesRepository.setRefreshOnOpen(enabled)

    // Article Settings
    fun getSortNewestFirst(): StateFlow<Boolean> = preferencesRepository.getSortNewestFirst()
    suspend fun setSortNewestFirst(enabled: Boolean) = preferencesRepository.setSortNewestFirst(enabled)

    fun getSortOption(): StateFlow<String> = preferencesRepository.getSortOption()
    suspend fun setSortOption(option: String) = preferencesRepository.setSortOption(option)

    fun getSwipeLeftAction(): StateFlow<String> = preferencesRepository.getSwipeLeftAction()
    suspend fun setSwipeLeftAction(action: String) = preferencesRepository.setSwipeLeftAction(action)

    fun getSwipeRightAction(): StateFlow<String> = preferencesRepository.getSwipeRightAction()
    suspend fun setSwipeRightAction(action: String) = preferencesRepository.setSwipeRightAction(action)
}
