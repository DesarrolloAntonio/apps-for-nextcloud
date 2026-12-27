package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.StarColor
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.previewArticle
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.pullToDismiss
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.rememberPullToDismiss
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.shareArticle
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsDetailContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurBottomBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with the open article. */
data class NewsDetailActions(
    val onToggleRead: (NewsItem) -> Unit,
    val onToggleStarred: (NewsItem) -> Unit,
    /** The arrows, to the article before or after it. */
    val onArticleChange: (NewsItem) -> Unit
)

/**
 * An article to read. Pulling it down from its top does the same as the arrow back.
 *
 * @param previous the one above it in the list, or null.
 * @param next the one below it in the list, or null.
 */
@Composable
fun NewsDetailPaneContent(
    item: NewsItem,
    feedTitle: String?,
    previous: NewsItem?,
    next: NewsItem?,
    actions: NewsDetailActions,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val blur = rememberBackdropBlurState()
    val pull = rememberPullToDismiss(onDismiss = onBackClick)

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Scaffold(
            modifier = Modifier.fillMaxSize().pullToDismiss(pull),
            containerColor = Color.Transparent,
            topBar = { BackdropBlurTopBar(state = blur) { DetailTopBar(onBackClick) } },
            bottomBar = {
                BackdropBlurBottomBar(state = blur) {
                    DetailToolbar(item, previous, next, actions, isBlurred = blur.isSupported)
                }
            }
        ) { insets ->
            val bars = PaddingValues(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding())
            val none = PaddingValues(0.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (blur.isSupported) none else bars)
                    .backdropBlurSource(blur)
            ) {
                NewsDetailContent(
                    item = item,
                    feedTitle = feedTitle,
                    // The addresses are remote content: `openUrl` only lets http and https through.
                    onOpenInBrowser = { openUrl(it) },
                    contentPadding = if (blur.isSupported) bars else none
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(onBackClick: () -> Unit) {
    TopAppBar(
        title = { },
        navigationIcon = {
            TopBarButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(UiR.string.common_back),
                onClick = onBackClick
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        )
    )
}

@Composable
private fun DetailToolbar(
    item: NewsItem,
    previous: NewsItem?,
    next: NewsItem?,
    actions: NewsDetailActions,
    isBlurred: Boolean
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val shareTitle = stringResource(R.string.news_share_article)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (isBlurred) Color.Transparent else colors.surface.copy(alpha = 0.95f),
        tonalElevation = if (isBlurred) 0.dp else 3.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The envelopes are the ones of iOS.
            ToolbarButton(
                icon = if (item.unread) Icons.Outlined.MarkEmailUnread else Icons.Outlined.Drafts,
                description = stringResource(
                    if (item.unread) R.string.news_mark_as_read else R.string.news_mark_as_unread
                ),
                onClick = { actions.onToggleRead(item) },
                color = if (item.unread) colors.onSurfaceVariant else colors.primary
            )
            ToolbarButton(
                icon = if (item.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                description = stringResource(if (item.starred) R.string.news_unstar else R.string.news_star),
                onClick = { actions.onToggleStarred(item) },
                color = if (item.starred) StarColor else colors.onSurfaceVariant
            )
            ToolbarButton(
                icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                description = stringResource(R.string.news_previous_article),
                onClick = { previous?.let(actions.onArticleChange) },
                isEnabled = previous != null
            )
            ToolbarButton(
                icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                description = stringResource(R.string.news_next_article),
                onClick = { next?.let(actions.onArticleChange) },
                isEnabled = next != null
            )
            ToolbarButton(
                icon = Icons.Outlined.Share,
                description = stringResource(UiR.string.common_share),
                onClick = { context.shareArticle(item, chooserTitle = shareTitle) }
            )
            ToolbarButton(
                icon = Icons.Outlined.OpenInBrowser,
                description = stringResource(UiR.string.common_open_in_browser),
                // Remote content too, as the links of the text.
                onClick = { item.url?.let { openUrl(it) } },
                isEnabled = item.url != null
            )
        }
    }
}

@Composable
private fun ToolbarButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    isEnabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    IconButton(onClick = onClick, enabled = isEnabled) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (isEnabled) color else color.copy(alpha = 0.3f)
        )
    }
}

@Composable
private fun PanePreview(item: NewsItem, next: NewsItem? = null) {
    AppTheme {
        NewsDetailPaneContent(
            item = item,
            feedTitle = "Nextcloud Blog",
            previous = null,
            next = next,
            actions = NewsDetailActions(onToggleRead = {}, onToggleStarred = {}, onArticleChange = {}),
            onBackClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun NewsDetailPreview() =
    PanePreview(previewArticle.copy(starred = true, unread = false), next = previewArticle.copy(id = 2))

// A podcast without text nor address: what there is not is left out or disabled.
@ThemePreviews
@Composable
private fun NewsDetailWithoutTextPreview() = PanePreview(
    previewArticle.copy(
        body = null,
        url = null,
        author = null,
        enclosureLink = "https://example.org/1.mp3",
        enclosureMime = "audio/mpeg"
    )
)
