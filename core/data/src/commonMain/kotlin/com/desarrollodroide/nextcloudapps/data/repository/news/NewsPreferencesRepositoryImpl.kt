package com.desarrollodroide.nextcloudapps.data.repository.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsPreferencesRepository
import com.russhwolf.settings.Settings
import com.russhwolf.settings.get
import com.russhwolf.settings.set
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NewsPreferencesRepositoryImpl(
    private val settings: Settings
) : NewsPreferencesRepository {

    companion object {
        // Display Settings
        private const val KEY_SHOW_THUMBNAILS = "news_show_thumbnails"
        private const val KEY_DIM_READ_ARTICLES = "news_dim_read_articles"
        private const val KEY_HIDE_EMPTY_FOLDERS = "news_hide_empty_folders"
        private const val KEY_IMAGE_POSITION = "news_image_position"
        private const val KEY_IMAGE_SIZE = "news_image_size"

        // Navigation Settings
        private const val KEY_FOLDER_TAP_BEHAVIOR = "news_folder_tap_behavior"

        // Reading Settings
        private const val KEY_MARK_READ_ON_OPEN = "news_mark_read_on_open"
        private const val KEY_MARK_READ_ON_SCROLL = "news_mark_read_on_scroll"
        private const val KEY_OPEN_IN_EXTERNAL_BROWSER = "news_open_in_external_browser"

        // Sync Settings
        private const val KEY_REFRESH_ON_OPEN = "news_refresh_on_open"
        // Article Settings
        private const val KEY_SORT_NEWEST_FIRST = "news_sort_newest_first"
        private const val KEY_SORT_OPTION = "news_sort_option"
        private const val KEY_SWIPE_LEFT_ACTION = "news_swipe_left_action"
        private const val KEY_SWIPE_RIGHT_ACTION = "news_swipe_right_action"

        // Default values
        private const val DEFAULT_IMAGE_POSITION = "RIGHT"
        private const val DEFAULT_IMAGE_SIZE = "COMPACT"
        private const val DEFAULT_FOLDER_TAP_BEHAVIOR = "ENTIRE_ROW"
        private const val DEFAULT_SORT_OPTION = "NEWEST_FIRST"
        private const val DEFAULT_SWIPE_LEFT_ACTION = "STAR"
        private const val DEFAULT_SWIPE_RIGHT_ACTION = "MARK_READ"
    }

    // Display Settings
    private val _showThumbnails = MutableStateFlow(
        settings.get(KEY_SHOW_THUMBNAILS, true)
    )
    private val _hideEmptyFolders = MutableStateFlow(
        settings.get(KEY_HIDE_EMPTY_FOLDERS, false)
    )

    private val _dimReadArticles = MutableStateFlow(
        settings.get(KEY_DIM_READ_ARTICLES, false)
    )
    private val _imagePosition = MutableStateFlow(
        settings.get(KEY_IMAGE_POSITION, DEFAULT_IMAGE_POSITION)
    )
    private val _imageSize = MutableStateFlow(
        settings.get(KEY_IMAGE_SIZE, DEFAULT_IMAGE_SIZE)
    )

    // Navigation Settings
    private val _folderTapBehavior = MutableStateFlow(
        settings.get(KEY_FOLDER_TAP_BEHAVIOR, DEFAULT_FOLDER_TAP_BEHAVIOR)
    )

    // Reading Settings
    private val _markReadOnOpen = MutableStateFlow(
        settings.get(KEY_MARK_READ_ON_OPEN, true)
    )
    private val _markReadOnScroll = MutableStateFlow(
        settings.get(KEY_MARK_READ_ON_SCROLL, false)
    )
    private val _openInExternalBrowser = MutableStateFlow(
        settings.get(KEY_OPEN_IN_EXTERNAL_BROWSER, false)
    )

    // Sync Settings
    private val _refreshOnOpen = MutableStateFlow(
        settings.get(KEY_REFRESH_ON_OPEN, true)
    )
    // Article Settings
    private val _sortNewestFirst = MutableStateFlow(
        settings.get(KEY_SORT_NEWEST_FIRST, true)
    )
    private val _sortOption = MutableStateFlow(
        settings.get(KEY_SORT_OPTION, DEFAULT_SORT_OPTION)
    )
    private val _swipeLeftAction = MutableStateFlow(
        settings.get(KEY_SWIPE_LEFT_ACTION, DEFAULT_SWIPE_LEFT_ACTION)
    )
    private val _swipeRightAction = MutableStateFlow(
        settings.get(KEY_SWIPE_RIGHT_ACTION, DEFAULT_SWIPE_RIGHT_ACTION)
    )

    // Display Settings
    override fun getShowThumbnails(): StateFlow<Boolean> = _showThumbnails.asStateFlow()

    override suspend fun setShowThumbnails(enabled: Boolean) {
        settings[KEY_SHOW_THUMBNAILS] = enabled
        _showThumbnails.value = enabled
    }

    override fun getHideEmptyFolders(): StateFlow<Boolean> = _hideEmptyFolders.asStateFlow()

    override suspend fun setHideEmptyFolders(enabled: Boolean) {
        settings[KEY_HIDE_EMPTY_FOLDERS] = enabled
        _hideEmptyFolders.value = enabled
    }

    override fun getDimReadArticles(): StateFlow<Boolean> = _dimReadArticles.asStateFlow()

    override suspend fun setDimReadArticles(enabled: Boolean) {
        settings[KEY_DIM_READ_ARTICLES] = enabled
        _dimReadArticles.value = enabled
    }

    override fun getImagePosition(): StateFlow<String> = _imagePosition.asStateFlow()

    override suspend fun setImagePosition(position: String) {
        settings[KEY_IMAGE_POSITION] = position
        _imagePosition.value = position
    }

    override fun getImageSize(): StateFlow<String> = _imageSize.asStateFlow()

    override suspend fun setImageSize(size: String) {
        settings[KEY_IMAGE_SIZE] = size
        _imageSize.value = size
    }

    // Navigation Settings
    override fun getFolderTapBehavior(): StateFlow<String> = _folderTapBehavior.asStateFlow()

    override suspend fun setFolderTapBehavior(behavior: String) {
        settings[KEY_FOLDER_TAP_BEHAVIOR] = behavior
        _folderTapBehavior.value = behavior
    }

    // Reading Settings
    override fun getMarkReadOnOpen(): StateFlow<Boolean> = _markReadOnOpen.asStateFlow()

    override suspend fun setMarkReadOnOpen(enabled: Boolean) {
        settings[KEY_MARK_READ_ON_OPEN] = enabled
        _markReadOnOpen.value = enabled
    }

    override fun getMarkReadOnScroll(): StateFlow<Boolean> = _markReadOnScroll.asStateFlow()

    override suspend fun setMarkReadOnScroll(enabled: Boolean) {
        settings[KEY_MARK_READ_ON_SCROLL] = enabled
        _markReadOnScroll.value = enabled
    }

    override fun getOpenInExternalBrowser(): StateFlow<Boolean> = _openInExternalBrowser.asStateFlow()

    override suspend fun setOpenInExternalBrowser(enabled: Boolean) {
        settings[KEY_OPEN_IN_EXTERNAL_BROWSER] = enabled
        _openInExternalBrowser.value = enabled
    }

    // Sync Settings
    override fun getRefreshOnOpen(): StateFlow<Boolean> = _refreshOnOpen.asStateFlow()

    override suspend fun setRefreshOnOpen(enabled: Boolean) {
        settings[KEY_REFRESH_ON_OPEN] = enabled
        _refreshOnOpen.value = enabled
    }

    // Article Settings
    override fun getSortNewestFirst(): StateFlow<Boolean> = _sortNewestFirst.asStateFlow()

    override suspend fun setSortNewestFirst(enabled: Boolean) {
        settings[KEY_SORT_NEWEST_FIRST] = enabled
        _sortNewestFirst.value = enabled
    }

    override fun getSortOption(): StateFlow<String> = _sortOption.asStateFlow()

    override suspend fun setSortOption(option: String) {
        settings[KEY_SORT_OPTION] = option
        _sortOption.value = option
    }

    override fun getSwipeLeftAction(): StateFlow<String> = _swipeLeftAction.asStateFlow()

    override suspend fun setSwipeLeftAction(action: String) {
        settings[KEY_SWIPE_LEFT_ACTION] = action
        _swipeLeftAction.value = action
    }

    override fun getSwipeRightAction(): StateFlow<String> = _swipeRightAction.asStateFlow()

    override suspend fun setSwipeRightAction(action: String) {
        settings[KEY_SWIPE_RIGHT_ACTION] = action
        _swipeRightAction.value = action
    }
}
