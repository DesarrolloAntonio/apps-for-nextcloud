package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsDetailContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurBottomBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/**
 * Content for the article detail pane in the adaptive layout.
 * Contains the TopAppBar with actions, NewsDetailContent, and bottom toolbar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailPane(
    item: NewsItem,
    feedTitle: String?,
    onToggleRead: () -> Unit,
    onToggleStarred: () -> Unit,
    onBackClick: (() -> Unit)?,
    hasPreviousItem: Boolean = false,
    hasNextItem: Boolean = false,
    onPreviousItem: () -> Unit = {},
    onNextItem: () -> Unit = {}
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val backdropBlur = rememberBackdropBlurState()

    // Pull-to-dismiss state
    val dismissThresholdPx = with(density) { 150.dp.toPx() }
    val dismissExitPx = with(density) { 400.dp.toPx() }
    val pullOffset = remember { Animatable(0f) }
    val dampingFactor = 0.45f

    val pullToDismissConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // Content is at the top and user is pulling down → accumulate offset
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    scope.launch {
                        pullOffset.snapTo(
                            (pullOffset.value + available.y * dampingFactor).coerceAtLeast(0f)
                        )
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // User is scrolling back up while pull offset is active → reduce offset
                if (pullOffset.value > 0f && available.y < 0f) {
                    val consumed = available.y.coerceAtLeast(-pullOffset.value)
                    scope.launch {
                        pullOffset.snapTo(
                            (pullOffset.value + consumed).coerceAtLeast(0f)
                        )
                    }
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullOffset.value >= dismissThresholdPx) {
                    // Animate content off-screen, then dismiss
                    pullOffset.animateTo(
                        targetValue = dismissExitPx,
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = FastOutLinearInEasing
                        )
                    )
                    onBackClick?.invoke()
                } else {
                    // Snap back to 0
                    pullOffset.animateTo(0f)
                }
                return Velocity.Zero
            }
        }
    }

    // Derived visual values — progressive fade & scale during drag and exit
    val pullProgress = pullOffset.value / dismissThresholdPx
    val contentScale = (1f - pullProgress * 0.04f).coerceIn(0.88f, 1f)
    val contentAlpha = (1f - pullProgress * 0.35f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(pullToDismissConnection)
                .graphicsLayer {
                    translationY = pullOffset.value
                    scaleX = contentScale
                    scaleY = contentScale
                    alpha = contentAlpha
                },
            containerColor = Color.Transparent,
            topBar = {
                // Minimalist top bar with just back button
                if (onBackClick != null) {
                    BackdropBlurTopBar(state = backdropBlur) {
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
                                        contentDescription = stringResource(UiR.string.common_back)
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                scrolledContainerColor = Color.Transparent
                            )
                        )
                    }
                }
            },
            bottomBar = {
                BackdropBlurBottomBar(state = backdropBlur) {
                // Bottom toolbar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (backdropBlur.isSupported) {
                        Color.Transparent
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    },
                    tonalElevation = if (backdropBlur.isSupported) 0.dp else 3.dp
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
                                contentDescription = stringResource(
                                    if (item.unread) R.string.news_mark_as_read else R.string.news_mark_as_unread
                                ),
                                tint = if (!item.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Toggle starred
                        IconButton(onClick = onToggleStarred) {
                            Icon(
                                imageVector = if (item.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = stringResource(
                                    if (item.starred) R.string.news_unstar else R.string.news_star
                                ),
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
                                contentDescription = stringResource(R.string.news_previous_article),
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
                                contentDescription = stringResource(R.string.news_next_article),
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
                                    context.startActivity(
                                        Intent.createChooser(
                                            sendIntent,
                                            resources.getString(R.string.news_share_article)
                                        )
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(UiR.string.common_share),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Open in browser
                        IconButton(
                            // The article URL is remote content (it comes from the RSS feed), so it goes through
                            // openUrl's http/https allowlist instead of uriHandler.openUri, which would pass it raw
                            // to startActivity.
                            onClick = { item.url?.let { openUrl(it) } },
                            enabled = item.url != null
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInBrowser,
                                contentDescription = stringResource(UiR.string.common_open_in_browser),
                                tint = if (item.url != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val bottomInset = paddingValues.calculateBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = if (backdropBlur.isSupported) 0.dp else bottomInset
                    )
                    .backdropBlurSource(backdropBlur)
            ) {
                NewsDetailContent(
                    item = item,
                    feedTitle = feedTitle,
                    onOpenInBrowser = { url -> openUrl(url) },  // Same: remote content
                    contentPadding = if (backdropBlur.isSupported) {
                        PaddingValues(top = topInset, bottom = bottomInset)
                    } else {
                        PaddingValues(0.dp)
                    }
                )
            }
        }
    }
}
