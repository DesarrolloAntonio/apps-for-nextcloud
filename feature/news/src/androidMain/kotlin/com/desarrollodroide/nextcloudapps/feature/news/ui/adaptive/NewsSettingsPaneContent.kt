package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalRight
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.SwipeRight
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.label
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsGroup
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Content for the settings pane in the adaptive layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsSettingsPaneContent(
    settings: NewsSettings,
    onSettingsChange: (NewsSettings) -> Unit,
    onBackClick: (() -> Unit)?
) {
    val scrollState = rememberScrollState()
    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // No background wash here — Settings stays on a flat surface like the
        // News list panes, the Haze top bar gives all the visual layering.

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.news_news_settings),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (onBackClick != null) {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(UiR.string.common_back)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val bottomInset = paddingValues.calculateBottomPadding()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = if (backdropBlur.isSupported) 0.dp else bottomInset
                    )
                    .backdropBlurSource(backdropBlur)
                    .verticalScroll(scrollState)
                    // Same side margin as the app's Settings: without it the groups stick to the
                    // edges and stop reading as blocks.
                    .padding(horizontal = 16.dp)
            ) {
                if (backdropBlur.isSupported) {
                    Spacer(modifier = Modifier.height(topInset))
                }
                // The same pieces as the app's Settings, from `feature/ui`, so that both look the same.
                SettingsSectionHeader(icon = Icons.Outlined.Visibility, label = stringResource(R.string.news_display))
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Image,
                        title = stringResource(R.string.news_show_thumbnails),
                        subtitle = stringResource(R.string.news_display_article_images_in_the_list),
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onSettingsChange(settings.copy(showThumbnails = !settings.showThumbnails)) },
                        trailing = {
                            Switch(
                                checked = settings.showThumbnails,
                                onCheckedChange = { onSettingsChange(settings.copy(showThumbnails = it)) },
                            )
                        },
                    )

                    if (settings.showThumbnails) {
                        NewsChoiceRow(
                            icon = Icons.AutoMirrored.Outlined.AlignHorizontalRight,
                            title = stringResource(R.string.news_image_position),
                            restShape = ExpressiveShape.Clover,
                            pressShape = ExpressiveShape.Squircle,
                            options = ImagePosition.entries,
                            selected = settings.imagePosition,
                            label = { stringResource(it.label) },
                            onSelect = { onSettingsChange(settings.copy(imagePosition = it)) },
                        )
                        NewsChoiceRow(
                            icon = Icons.Outlined.PhotoSizeSelectLarge,
                            title = stringResource(R.string.news_image_size),
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Burst,
                            options = ImageSize.entries,
                            selected = settings.imageSize,
                            label = { stringResource(it.label) },
                            onSelect = { onSettingsChange(settings.copy(imageSize = it)) },
                        )
                    }

                    SettingsRow(
                        icon = Icons.Outlined.Opacity,
                        title = stringResource(R.string.news_dim_read_articles),
                        subtitle = stringResource(R.string.news_reduce_opacity_of_read_articles),
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onSettingsChange(settings.copy(dimReadArticles = !settings.dimReadArticles)) },
                        trailing = {
                            Switch(
                                checked = settings.dimReadArticles,
                                onCheckedChange = { onSettingsChange(settings.copy(dimReadArticles = it)) },
                            )
                        },
                    )

                    SettingsRow(
                        icon = Icons.Outlined.FolderOff,
                        title = stringResource(R.string.news_hide_empty_folders),
                        subtitle = stringResource(R.string.news_dont_show_folders_without_feeds),
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Clover,
                        showDivider = false,
                        onClick = { onSettingsChange(settings.copy(hideEmptyFolders = !settings.hideEmptyFolders)) },
                        trailing = {
                            Switch(
                                checked = settings.hideEmptyFolders,
                                onCheckedChange = { onSettingsChange(settings.copy(hideEmptyFolders = it)) },
                            )
                        },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.TouchApp, label = stringResource(R.string.news_navigation))
                SettingsGroup {
                    // The explanation goes as the row's SUBTITLE: in a loose paragraph below the group it would be
                    // unclear which setting it refers to.
                    NewsChoiceRow(
                        icon = Icons.Outlined.UnfoldMore,
                        title = stringResource(R.string.news_expand_folder_by_tapping),
                        subtitle = stringResource(R.string.news_tap_anywhere_on_the_folder_row_to_expand_it),
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        showDivider = false,
                        options = FolderTapBehavior.entries,
                        selected = settings.folderTapBehavior,
                        label = { stringResource(it.label) },
                        onSelect = { onSettingsChange(settings.copy(folderTapBehavior = it)) },
                    )
                }

                SettingsSectionHeader(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    label = stringResource(R.string.news_reading)
                )
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Drafts,
                        title = stringResource(R.string.news_mark_as_read_when_opened),
                        subtitle = stringResource(R.string.news_automatically_mark_articles_as_read),
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onSettingsChange(settings.copy(markReadOnOpen = !settings.markReadOnOpen)) },
                        trailing = {
                            Switch(
                                checked = settings.markReadOnOpen,
                                onCheckedChange = { onSettingsChange(settings.copy(markReadOnOpen = it)) },
                            )
                        },
                    )
                    SettingsRow(
                        icon = Icons.Outlined.SwipeVertical,
                        title = stringResource(R.string.news_mark_as_read_on_scroll),
                        subtitle = stringResource(R.string.news_mark_articles_as_read_when_scrolling_past),
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = { onSettingsChange(settings.copy(markReadOnScroll = !settings.markReadOnScroll)) },
                        trailing = {
                            Switch(
                                checked = settings.markReadOnScroll,
                                onCheckedChange = { onSettingsChange(settings.copy(markReadOnScroll = it)) },
                            )
                        },
                        showDivider = false,
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.Sync, label = stringResource(R.string.news_sync))
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Refresh,
                        title = stringResource(R.string.news_refresh_on_app_open),
                        subtitle = stringResource(R.string.news_sync_articles_when_opening_the_app),
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Clover,
                        showDivider = false,
                        onClick = { onSettingsChange(settings.copy(refreshOnOpen = !settings.refreshOnOpen)) },
                        trailing = {
                            Switch(
                                checked = settings.refreshOnOpen,
                                onCheckedChange = { onSettingsChange(settings.copy(refreshOnOpen = it)) },
                            )
                        },
                    )
                }

                SettingsSectionHeader(
                    icon = Icons.AutoMirrored.Outlined.Article,
                    label = stringResource(R.string.news_articles)
                )
                SettingsGroup {
                    NewsChoiceRow(
                        icon = Icons.AutoMirrored.Outlined.Sort,
                        title = stringResource(R.string.news_sort_order),
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        options = NewsSortOption.entries,
                        selected = settings.sortOption,
                        label = { stringResource(it.label) },
                        onSelect = { option ->
                            onSettingsChange(settings.copy(sortOption = option))
                        },
                    )
                    NewsChoiceRow(
                        icon = Icons.Outlined.SwipeLeft,
                        title = stringResource(R.string.news_swipe_left_action),
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        options = NewsSwipeAction.entries,
                        selected = settings.swipeLeftAction,
                        label = { stringResource(it.label) },
                        onSelect = { onSettingsChange(settings.copy(swipeLeftAction = it)) },
                    )
                    NewsChoiceRow(
                        icon = Icons.Outlined.SwipeRight,
                        title = stringResource(R.string.news_swipe_right_action),
                        restShape = ExpressiveShape.Sunny,
                        pressShape = ExpressiveShape.Burst,
                        showDivider = false,
                        options = NewsSwipeAction.entries,
                        selected = settings.swipeRightAction,
                        label = { stringResource(it.label) },
                        onSelect = { onSettingsChange(settings.copy(swipeRightAction = it)) },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.Info, label = stringResource(UiR.string.common_about))
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Tag,
                        title = stringResource(UiR.string.common_version),
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        trailing = {
                            Text(
                                text = "1.0.0",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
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
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }

                Spacer(
                    modifier = Modifier.height(
                        if (backdropBlur.isSupported) 32.dp + bottomInset else 32.dp
                    )
                )
            }
        }
    }
}

/**
 * A settings row with several options: the pill on the right shows the current one and opens a menu with all of them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> NewsChoiceRow(
    icon: ImageVector,
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    subtitle: String? = null,
    // No limit: on narrow screens or with large fonts the help text would be cut off, and it is the
    // explanation of what the setting does.
    subtitleMaxLines: Int = Int.MAX_VALUE,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    showDivider: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = subtitleMaxLines,
        restShape = restShape,
        pressShape = pressShape,
        showDivider = showDivider,
        trailing = {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    contentPadding = PaddingValues(start = 20.dp, end = 12.dp),
                ) {
                    Text(text = label(selected), style = MaterialTheme.typography.labelLarge)
                    Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null)
                }
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            onClick = {
                                onSelect(option)
                                expanded = false
                            },
                            trailingIcon = if (option == selected) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
    )
}
