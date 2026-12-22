package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.news.NewsPreferencesUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction

/** The settings of News as they were left on this device. */
internal fun NewsPreferencesUseCase.loadSettings() = NewsSettings(
    showThumbnails = getShowThumbnails().value,
    dimReadArticles = getDimReadArticles().value,
    hideEmptyFolders = getHideEmptyFolders().value,
    imagePosition = getImagePosition().value.toEnum(ImagePosition.RIGHT),
    imageSize = getImageSize().value.toEnum(ImageSize.COMPACT),
    folderTapBehavior = getFolderTapBehavior().value.toEnum(FolderTapBehavior.ENTIRE_ROW),
    markReadOnOpen = getMarkReadOnOpen().value,
    markReadOnScroll = getMarkReadOnScroll().value,
    openInExternalBrowser = getOpenInExternalBrowser().value,
    refreshOnOpen = getRefreshOnOpen().value,
    sortOption = getSortOption().value.toEnum(NewsSortOption.NEWEST_FIRST),
    swipeLeftAction = getSwipeLeftAction().value.toEnum(NewsSwipeAction.STAR),
    swipeRightAction = getSwipeRightAction().value.toEnum(NewsSwipeAction.MARK_READ)
)

/** Writes only what has changed from [previous]. */
internal suspend fun NewsPreferencesUseCase.saveSettings(settings: NewsSettings, previous: NewsSettings) {
    if (settings.showThumbnails != previous.showThumbnails) setShowThumbnails(settings.showThumbnails)
    if (settings.dimReadArticles != previous.dimReadArticles) setDimReadArticles(settings.dimReadArticles)
    if (settings.hideEmptyFolders != previous.hideEmptyFolders) setHideEmptyFolders(settings.hideEmptyFolders)
    if (settings.imagePosition != previous.imagePosition) setImagePosition(settings.imagePosition.name)
    if (settings.imageSize != previous.imageSize) setImageSize(settings.imageSize.name)
    if (settings.folderTapBehavior != previous.folderTapBehavior) setFolderTapBehavior(settings.folderTapBehavior.name)
    if (settings.markReadOnOpen != previous.markReadOnOpen) setMarkReadOnOpen(settings.markReadOnOpen)
    if (settings.markReadOnScroll != previous.markReadOnScroll) setMarkReadOnScroll(settings.markReadOnScroll)
    if (settings.openInExternalBrowser != previous.openInExternalBrowser) {
        setOpenInExternalBrowser(settings.openInExternalBrowser)
    }
    if (settings.refreshOnOpen != previous.refreshOnOpen) setRefreshOnOpen(settings.refreshOnOpen)
    if (settings.sortOption != previous.sortOption) setSortOption(settings.sortOption.name)
    if (settings.swipeLeftAction != previous.swipeLeftAction) setSwipeLeftAction(settings.swipeLeftAction.name)
    if (settings.swipeRightAction != previous.swipeRightAction) setSwipeRightAction(settings.swipeRightAction.name)
}

/** The option stored by its name, or [default] if it no longer exists. */
private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    enumValues<T>().find { it.name == this } ?: default
