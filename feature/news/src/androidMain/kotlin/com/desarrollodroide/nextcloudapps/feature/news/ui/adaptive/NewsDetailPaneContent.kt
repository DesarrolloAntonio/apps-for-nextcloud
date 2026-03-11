package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsDetailContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

/**
 * Content for the article detail pane in the adaptive layout.
 * Contains the TopAppBar with actions, NewsDetailContent, and bottom toolbar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailPane(
    item: NewsItem,
    feedTitle: String?,
    isExpanded: Boolean,
    onToggleRead: () -> Unit,
    onToggleStarred: () -> Unit,
    onBackClick: (() -> Unit)?,
    hasPreviousItem: Boolean = false,
    hasNextItem: Boolean = false,
    onPreviousItem: () -> Unit = {},
    onNextItem: () -> Unit = {},
    onShare: () -> Unit = {}
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradient
        GradientBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                // Minimalist top bar with just back button
                if (onBackClick != null) {
                    TopAppBar(
                        title = { },
                        navigationIcon = {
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
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    )
                }
            },
            bottomBar = {
                // Bottom toolbar like the reference app
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    tonalElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Toggle read (envelope icons matching iOS)
                        IconButton(onClick = onToggleRead) {
                            Icon(
                                imageVector = if (item.unread) Icons.Outlined.MarkEmailUnread else Icons.Outlined.Drafts,
                                contentDescription = if (item.unread) "Mark as read" else "Mark as unread",
                                tint = if (!item.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Toggle starred
                        IconButton(onClick = onToggleStarred) {
                            Icon(
                                imageVector = if (item.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (item.starred) "Unstar" else "Star",
                                tint = if (item.starred) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Previous article
                        IconButton(
                            onClick = onPreviousItem,
                            enabled = hasPreviousItem
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "Previous article",
                                tint = if (hasPreviousItem) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }

                        // Next article
                        IconButton(
                            onClick = onNextItem,
                            enabled = hasNextItem
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = "Next article",
                                tint = if (hasNextItem) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }

                        // Share
                        IconButton(
                            onClick = {
                                item.url?.let { url ->
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, url)
                                        putExtra(Intent.EXTRA_SUBJECT, item.title ?: "")
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share article"))
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Open in browser
                        IconButton(
                            onClick = { item.url?.let { uriHandler.openUri(it) } },
                            enabled = item.url != null
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInBrowser,
                                contentDescription = "Open in browser",
                                tint = if (item.url != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            NewsDetailContent(
                item = item,
                feedTitle = feedTitle,
                onOpenInBrowser = { url -> uriHandler.openUri(url) },
                modifier = Modifier.padding(
                    top = paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding()
                )
            )
        }
    }
}
