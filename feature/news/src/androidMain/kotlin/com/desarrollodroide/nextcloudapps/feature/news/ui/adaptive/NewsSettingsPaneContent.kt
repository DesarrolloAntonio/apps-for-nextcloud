package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalRight
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.SwipeRight
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.label
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsGroup
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The settings of News, with the same pieces as the ones of the app. */
@Composable
fun NewsSettingsPaneContent(
    settings: NewsSettings,
    onSettingsChange: (NewsSettings) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val blur = rememberBackdropBlurState()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackdropBlurTopBar(state = blur) {
                AppPaneBar(title = stringResource(R.string.news_news_settings), onBackClick = onBackClick)
            }
        }
    ) { insets ->
        val bars = PaddingValues(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding())
        val none = PaddingValues(0.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (blur.isSupported) none else bars)
                .backdropBlurSource(blur)
                .verticalScroll(rememberScrollState())
                // The rows pass under the bars, so the room for them scrolls too.
                .padding(if (blur.isSupported) bars else none)
                .padding(horizontal = 16.dp)
        ) {
            DisplaySettings(settings, onSettingsChange)
            NavigationSettings(settings, onSettingsChange)
            ReadingSettings(settings, onSettingsChange)
            SyncSettings(settings, onSettingsChange)
            ArticleSettings(settings, onSettingsChange)
            AboutNews()
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun DisplaySettings(settings: NewsSettings, onChange: (NewsSettings) -> Unit) {
    SettingsSectionHeader(icon = Icons.Outlined.Visibility, label = stringResource(R.string.news_display))
    SettingsGroup {
        SwitchRow(
            icon = Icons.Outlined.Image,
            title = stringResource(R.string.news_show_thumbnails),
            subtitle = stringResource(R.string.news_display_article_images_in_the_list),
            isOn = settings.showThumbnails,
            onChange = { onChange(settings.copy(showThumbnails = it)) }
        )
        if (settings.showThumbnails) {
            ChoiceRow(
                icon = Icons.AutoMirrored.Outlined.AlignHorizontalRight,
                title = stringResource(R.string.news_image_position),
                options = ImagePosition.entries,
                selected = settings.imagePosition,
                label = { stringResource(it.label) },
                onSelect = { onChange(settings.copy(imagePosition = it)) },
                restShape = ExpressiveShape.Clover,
                pressShape = ExpressiveShape.Squircle
            )
            ChoiceRow(
                icon = Icons.Outlined.PhotoSizeSelectLarge,
                title = stringResource(R.string.news_image_size),
                options = ImageSize.entries,
                selected = settings.imageSize,
                label = { stringResource(it.label) },
                onSelect = { onChange(settings.copy(imageSize = it)) },
                restShape = ExpressiveShape.Sunny,
                pressShape = ExpressiveShape.Burst
            )
        }
        SwitchRow(
            icon = Icons.Outlined.Opacity,
            title = stringResource(R.string.news_dim_read_articles),
            subtitle = stringResource(R.string.news_reduce_opacity_of_read_articles),
            isOn = settings.dimReadArticles,
            onChange = { onChange(settings.copy(dimReadArticles = it)) }
        )
        SwitchRow(
            icon = Icons.Outlined.FolderOff,
            title = stringResource(R.string.news_hide_empty_folders),
            subtitle = stringResource(R.string.news_dont_show_folders_without_feeds),
            isOn = settings.hideEmptyFolders,
            onChange = { onChange(settings.copy(hideEmptyFolders = it)) },
            restShape = ExpressiveShape.Flower,
            showDivider = false
        )
    }
}

@Composable
private fun NavigationSettings(settings: NewsSettings, onChange: (NewsSettings) -> Unit) {
    SettingsSectionHeader(icon = Icons.Outlined.TouchApp, label = stringResource(R.string.news_navigation))
    SettingsGroup {
        ChoiceRow(
            icon = Icons.Outlined.UnfoldMore,
            title = stringResource(R.string.news_expand_folder_by_tapping),
            // In a loose paragraph below the group it would be unclear which setting it refers to.
            subtitle = stringResource(R.string.news_tap_anywhere_on_the_folder_row_to_expand_it),
            options = FolderTapBehavior.entries,
            selected = settings.folderTapBehavior,
            label = { stringResource(it.label) },
            onSelect = { onChange(settings.copy(folderTapBehavior = it)) },
            restShape = ExpressiveShape.Clover,
            pressShape = ExpressiveShape.Squircle,
            showDivider = false
        )
    }
}

@Composable
private fun ReadingSettings(settings: NewsSettings, onChange: (NewsSettings) -> Unit) {
    SettingsSectionHeader(icon = Icons.AutoMirrored.Outlined.MenuBook, label = stringResource(R.string.news_reading))
    SettingsGroup {
        SwitchRow(
            icon = Icons.Outlined.Drafts,
            title = stringResource(R.string.news_mark_as_read_when_opened),
            subtitle = stringResource(R.string.news_automatically_mark_articles_as_read),
            isOn = settings.markReadOnOpen,
            onChange = { onChange(settings.copy(markReadOnOpen = it)) }
        )
        SwitchRow(
            icon = Icons.Outlined.SwipeVertical,
            title = stringResource(R.string.news_mark_as_read_on_scroll),
            subtitle = stringResource(R.string.news_mark_articles_as_read_when_scrolling_past),
            isOn = settings.markReadOnScroll,
            onChange = { onChange(settings.copy(markReadOnScroll = it)) },
            restShape = ExpressiveShape.Clover,
            pressShape = ExpressiveShape.Squircle,
            showDivider = false
        )
    }
}

@Composable
private fun SyncSettings(settings: NewsSettings, onChange: (NewsSettings) -> Unit) {
    SettingsSectionHeader(icon = Icons.Outlined.Sync, label = stringResource(R.string.news_sync))
    SettingsGroup {
        SwitchRow(
            icon = Icons.Outlined.Refresh,
            title = stringResource(R.string.news_refresh_on_app_open),
            subtitle = stringResource(R.string.news_sync_articles_when_opening_the_app),
            isOn = settings.refreshOnOpen,
            onChange = { onChange(settings.copy(refreshOnOpen = it)) },
            restShape = ExpressiveShape.Flower,
            showDivider = false
        )
    }
}

@Composable
private fun ArticleSettings(settings: NewsSettings, onChange: (NewsSettings) -> Unit) {
    SettingsSectionHeader(icon = Icons.AutoMirrored.Outlined.Article, label = stringResource(R.string.news_articles))
    SettingsGroup {
        ChoiceRow(
            icon = Icons.AutoMirrored.Outlined.Sort,
            title = stringResource(R.string.news_sort_order),
            options = NewsSortOption.entries,
            selected = settings.sortOption,
            label = { stringResource(it.label) },
            onSelect = { onChange(settings.copy(sortOption = it)) }
        )
        ChoiceRow(
            icon = Icons.Outlined.SwipeLeft,
            title = stringResource(R.string.news_swipe_left_action),
            options = NewsSwipeAction.entries,
            selected = settings.swipeLeftAction,
            label = { stringResource(it.label) },
            onSelect = { onChange(settings.copy(swipeLeftAction = it)) },
            restShape = ExpressiveShape.Clover,
            pressShape = ExpressiveShape.Squircle
        )
        ChoiceRow(
            icon = Icons.Outlined.SwipeRight,
            title = stringResource(R.string.news_swipe_right_action),
            options = NewsSwipeAction.entries,
            selected = settings.swipeRightAction,
            label = { stringResource(it.label) },
            onSelect = { onChange(settings.copy(swipeRightAction = it)) },
            restShape = ExpressiveShape.Sunny,
            pressShape = ExpressiveShape.Burst,
            showDivider = false
        )
    }
}

/** The version of the app is not here: the settings of the app have it. */
@Composable
private fun AboutNews() {
    SettingsSectionHeader(icon = Icons.Outlined.Info, label = stringResource(UiR.string.common_about))
    SettingsGroup {
        SettingsRow(
            icon = Icons.Outlined.RssFeed,
            title = stringResource(R.string.news_nextcloud_news),
            subtitle = "apps.nextcloud.com/apps/news",
            restShape = ExpressiveShape.Sunny,
            pressShape = ExpressiveShape.Burst,
            showDivider = false,
            onClick = { openUrl("https://apps.nextcloud.com/apps/news") },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
}

/**
 * A settings row that is a switch.
 *
 * It is the whole row that is announced and touched, with its name and its state: the [Switch] by itself would be
 * another stop for TalkBack, and one without a name.
 */
@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    showDivider: Boolean = true
) {
    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        restShape = restShape,
        pressShape = pressShape,
        showDivider = showDivider,
        onClick = { onChange(!isOn) },
        toggled = isOn,
        trailing = { Switch(checked = isOn, onCheckedChange = null) }
    )
}

/**
 * A settings row with several options: the pill on the right shows the current one and opens a menu with all of them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceRow(
    icon: ImageVector,
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    subtitle: String? = null,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    showDivider: Boolean = true
) {
    var isOpen by remember { mutableStateOf(false) }
    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        // No limit: on narrow screens or with large fonts the help text would be cut off, and it is the explanation of
        // what the setting does.
        subtitleMaxLines = Int.MAX_VALUE,
        restShape = restShape,
        pressShape = pressShape,
        showDivider = showDivider,
        trailing = {
            ExposedDropdownMenuBox(expanded = isOpen, onExpandedChange = { isOpen = it }) {
                OutlinedButton(
                    onClick = { isOpen = true },
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    contentPadding = PaddingValues(start = 20.dp, end = 12.dp)
                ) {
                    Text(text = label(selected), style = MaterialTheme.typography.labelLarge)
                    Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null)
                }
                ExposedDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            onClick = {
                                onSelect(option)
                                isOpen = false
                            },
                            trailingIcon = if (option == selected) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun PanePreview(settings: NewsSettings) {
    AppTheme { NewsSettingsPaneContent(settings = settings, onSettingsChange = {}, onBackClick = {}) }
}

@ThemePreviews
@Composable
private fun NewsSettingsPreview() = PanePreview(NewsSettings())

@ThemePreviews
@Composable
private fun NewsSettingsWithoutThumbnailsPreview() =
    PanePreview(NewsSettings(showThumbnails = false, dimReadArticles = true, markReadOnScroll = true))
