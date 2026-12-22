package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.annotation.StringRes
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** How each option of the News settings is called on screen. */

@get:StringRes
internal val NewsSwipeAction.label: Int
    get() = when (this) {
        NewsSwipeAction.MARK_READ -> R.string.news_mark_as_read
        NewsSwipeAction.STAR -> R.string.news_star
        NewsSwipeAction.SHARE -> UiR.string.common_share
        NewsSwipeAction.NONE -> R.string.news_none
    }

@get:StringRes
internal val ImagePosition.label: Int
    get() = when (this) {
        ImagePosition.RIGHT -> R.string.news_right
        ImagePosition.LEFT -> R.string.news_left
    }

@get:StringRes
internal val ImageSize.label: Int
    get() = when (this) {
        ImageSize.COMPACT -> R.string.news_size_compact
        ImageSize.LARGE -> R.string.news_size_large
        ImageSize.SQUARE -> R.string.news_size_square
    }

@get:StringRes
internal val FolderTapBehavior.label: Int
    get() = when (this) {
        FolderTapBehavior.CHEVRON_ONLY -> R.string.news_chevron_only
        FolderTapBehavior.ENTIRE_ROW -> R.string.news_entire_row
    }

@get:StringRes
internal val NewsSortOption.label: Int
    get() = when (this) {
        NewsSortOption.NEWEST_FIRST -> R.string.news_newest_first
        NewsSortOption.OLDEST_FIRST -> R.string.news_oldest_first
    }
