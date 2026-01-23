package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.RefreshInterval
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground

/**
 * Content for the settings pane in the adaptive layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsSettingsPaneContent(
    settings: NewsSettings,
    onSettingsChange: (NewsSettings) -> Unit,
    onMarkAllAsRead: () -> Unit,
    onBackClick: (() -> Unit)?
) {
    val scrollState = rememberScrollState()
    val uriHandler = LocalUriHandler.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // Background gradient
        GradientBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "News Settings",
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
                                    contentDescription = "Back"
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
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(scrollState)
            ) {
                // Display Section
                SettingsSection(
                    title = "Display",
                    icon = Icons.Outlined.Visibility
                ) {
                    SwitchSettingItem(
                        title = "Show thumbnails",
                        subtitle = "Display article images in the list",
                        checked = settings.showThumbnails,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(showThumbnails = it))
                        }
                    )

                    if (settings.showThumbnails) {
                        ImagePositionSettingItem(
                            currentPosition = settings.imagePosition,
                            onPositionSelected = { position ->
                                onSettingsChange(settings.copy(imagePosition = position))
                            }
                        )

                        ImageSizeSettingItem(
                            currentSize = settings.imageSize,
                            onSizeSelected = { size ->
                                onSettingsChange(settings.copy(imageSize = size))
                            }
                        )
                    }

                    SwitchSettingItem(
                        title = "Dim read articles",
                        subtitle = "Reduce opacity of read articles",
                        checked = settings.dimReadArticles,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(dimReadArticles = it))
                        }
                    )

                    SwitchSettingItem(
                        title = "Hide empty folders",
                        subtitle = "Don't show folders without feeds",
                        checked = settings.hideEmptyFolders,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(hideEmptyFolders = it))
                        }
                    )
                }

                // Navigation Section
                SettingsSection(
                    title = "Navigation",
                    icon = Icons.Outlined.TouchApp
                ) {
                    FolderTapBehaviorSettingItem(
                        currentBehavior = settings.folderTapBehavior,
                        onBehaviorSelected = { behavior ->
                            onSettingsChange(settings.copy(folderTapBehavior = behavior))
                        }
                    )
                }

                // Reading Section
                SettingsSection(
                    title = "Reading",
                    icon = Icons.Outlined.MenuBook
                ) {
                    SwitchSettingItem(
                        title = "Mark as read when opened",
                        subtitle = "Automatically mark articles as read",
                        checked = settings.markReadOnOpen,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(markReadOnOpen = it))
                        }
                    )

                    SwitchSettingItem(
                        title = "Mark as read on scroll",
                        subtitle = "Mark articles as read when scrolling past them",
                        checked = settings.markReadOnScroll,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(markReadOnScroll = it))
                        }
                    )

                    SwitchSettingItem(
                        title = "Open links in browser",
                        subtitle = if (settings.openInExternalBrowser) "Links open in external browser" else "Links open in in-app browser",
                        checked = settings.openInExternalBrowser,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(openInExternalBrowser = it))
                        }
                    )
                }

                // Sync Section
                SettingsSection(
                    title = "Sync",
                    icon = Icons.Outlined.Sync
                ) {
                    SwitchSettingItem(
                        title = "Refresh on app open",
                        subtitle = "Sync articles when opening the app",
                        checked = settings.refreshOnOpen,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(refreshOnOpen = it))
                        }
                    )

                    RefreshIntervalSettingItem(
                        currentInterval = RefreshInterval.fromMinutes(settings.refreshIntervalMinutes),
                        onIntervalSelected = { interval ->
                            onSettingsChange(settings.copy(refreshIntervalMinutes = interval.minutes))
                        }
                    )
                }

                // Articles Section
                SettingsSection(
                    title = "Articles",
                    icon = Icons.Outlined.Article
                ) {
                    SortOrderSettingItem(
                        newestFirst = settings.sortNewestFirst,
                        onSortOrderChange = {
                            onSettingsChange(settings.copy(sortNewestFirst = it))
                        }
                    )

                    SwipeActionSettingItem(
                        title = "Swipe left action",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        currentAction = settings.swipeLeftAction,
                        onActionSelected = {
                            onSettingsChange(settings.copy(swipeLeftAction = it))
                        }
                    )

                    SwipeActionSettingItem(
                        title = "Swipe right action",
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        currentAction = settings.swipeRightAction,
                        onActionSelected = {
                            onSettingsChange(settings.copy(swipeRightAction = it))
                        }
                    )
                }

                // Actions Section
                SettingsSection(
                    title = "Actions",
                    icon = Icons.Outlined.FlashOn
                ) {
                    ActionSettingItem(
                        title = "Mark all as read",
                        icon = Icons.Outlined.DoneAll,
                        onClick = onMarkAllAsRead
                    )
                }

                // About Section
                SettingsSection(
                    title = "About",
                    icon = Icons.Outlined.Info
                ) {
                    InfoSettingItem(
                        title = "Version",
                        value = "1.0.0"
                    )

                    LinkSettingItem(
                        title = "Nextcloud News",
                        onClick = {
                            uriHandler.openUri("https://apps.nextcloud.com/apps/news")
                        }
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        content()

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun SwitchSettingItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefreshIntervalSettingItem(
    currentInterval: RefreshInterval,
    onIntervalSelected: (RefreshInterval) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Auto refresh interval",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = "Syncs with your Nextcloud News server",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
            ) {
                Text(currentInterval.displayName)
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null
                )
            }

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                RefreshInterval.entries.forEach { interval ->
                    DropdownMenuItem(
                        text = { Text(interval.displayName) },
                        onClick = {
                            onIntervalSelected(interval)
                            expanded = false
                        },
                        trailingIcon = if (interval == currentInterval) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortOrderSettingItem(
    newestFirst: Boolean,
    onSortOrderChange: (Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Sort order",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
            ) {
                Text(if (newestFirst) "Newest first" else "Oldest first")
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null
                )
            }

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Newest first") },
                    onClick = {
                        onSortOrderChange(true)
                        expanded = false
                    },
                    trailingIcon = if (newestFirst) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else null
                )
                DropdownMenuItem(
                    text = { Text("Oldest first") },
                    onClick = {
                        onSortOrderChange(false)
                        expanded = false
                    },
                    trailingIcon = if (!newestFirst) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else null
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionSettingItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    currentAction: NewsSwipeAction,
    onActionSelected: (NewsSwipeAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
            ) {
                Text(currentAction.displayName)
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null
                )
            }

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                NewsSwipeAction.entries.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.displayName) },
                        onClick = {
                            onActionSelected(action)
                            expanded = false
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = when (action) {
                                    NewsSwipeAction.MARK_READ -> Icons.Outlined.MarkEmailRead
                                    NewsSwipeAction.STAR -> Icons.Outlined.Star
                                    NewsSwipeAction.SHARE -> Icons.Outlined.Share
                                    NewsSwipeAction.NONE -> Icons.Outlined.RemoveCircleOutline
                                },
                                contentDescription = null
                            )
                        },
                        trailingIcon = if (action == currentAction) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionSettingItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun InfoSettingItem(
    title: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LinkSettingItem(
    title: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.OpenInNew,
                contentDescription = "Open link",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImagePositionSettingItem(
    currentPosition: ImagePosition,
    onPositionSelected: (ImagePosition) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Image position",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
            ) {
                Text(currentPosition.displayName)
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null
                )
            }

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                ImagePosition.entries.forEach { position ->
                    DropdownMenuItem(
                        text = { Text(position.displayName) },
                        onClick = {
                            onPositionSelected(position)
                            expanded = false
                        },
                        trailingIcon = if (position == currentPosition) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageSizeSettingItem(
    currentSize: ImageSize,
    onSizeSelected: (ImageSize) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Image size",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = currentSize.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box {
            OutlinedButton(
                onClick = { expanded = true }
            ) {
                Text(currentSize.displayName)
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                ImageSize.entries.forEach { size ->
                    DropdownMenuItem(
                        text = { Text("${size.displayName} (${size.description})") },
                        onClick = {
                            onSizeSelected(size)
                            expanded = false
                        },
                        trailingIcon = if (size == currentSize) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderTapBehaviorSettingItem(
    currentBehavior: FolderTapBehavior,
    onBehaviorSelected: (FolderTapBehavior) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Expand folder by tapping",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it }
            ) {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                ) {
                    Text(currentBehavior.displayName)
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null
                    )
                }

                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    FolderTapBehavior.entries.forEach { behavior ->
                        DropdownMenuItem(
                            text = { Text(behavior.displayName) },
                            onClick = {
                                onBehaviorSelected(behavior)
                                expanded = false
                            },
                            trailingIcon = if (behavior == currentBehavior) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else null
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = currentBehavior.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
