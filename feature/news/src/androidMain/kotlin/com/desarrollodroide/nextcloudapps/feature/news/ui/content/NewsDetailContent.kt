package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.desarrollodroide.nextcloudapps.common.utils.HtmlUtils
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.HtmlText
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R

/**
 * The text of an article under its image and its title, and what it brings attached.
 *
 * @param onOpenInBrowser a link of the text, or the attachment.
 * @param contentPadding what the bars take from the article, which passes under them.
 */
@Composable
fun NewsDetailContent(
    item: NewsItem,
    feedTitle: String?,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    // Header image. [HtmlText] removes it from the body and [Attachment] skips images, so without this header the
    // article would lose it.
    val headerUrl = item.mediaThumbnail?.takeIf { it.isNotBlank() }
        ?: item.enclosureLink?.takeIf { item.enclosureMime?.startsWith("image") == true }
    // If the header fails to load (e.g. an image over the size cap), it goes back to the attachment: otherwise there
    // would be no way to reach it.
    var hasHeaderFailed by remember(headerUrl) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(modifier = Modifier.height(contentPadding.calculateTopPadding()))
        headerUrl?.let {
            HeaderImage(it, onError = { hasHeaderFailed = true })
            Spacer(modifier = Modifier.height(4.dp))
        }
        ArticleHeader(item, feedTitle)
        SelectionContainer {
            HtmlText(
                html = item.body ?: stringResource(R.string.news_p_no_content_p),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                onLinkClick = onOpenInBrowser,
                // Both candidates, not just the one that ended up as the header: the body may contain the other one.
                featuredImageUrls = listOfNotNull(item.mediaThumbnail, item.enclosureLink).filter { it.isNotBlank() }
            )
        }
        // An image is already in the header, unless that one has failed.
        item.enclosureLink
            ?.takeIf { hasHeaderFailed || item.enclosureMime?.startsWith("image") != true }
            ?.let { url -> Attachment(item.enclosureMime, onOpen = { onOpenInBrowser(url) }) }
        Spacer(modifier = Modifier.height(32.dp + contentPadding.calculateBottomPadding()))
    }
}

@Composable
private fun HeaderImage(url: String, onError: () -> Unit) {
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 250.dp)
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp)),
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        },
        // If the image fails to load, nothing is drawn: better than an empty rectangle at the very top.
        error = {},
        success = { SubcomposeAsyncImageContent() },
        onError = { onError() }
    )
}

/** Where it comes from, when, and its title. */
@Composable
private fun ArticleHeader(item: NewsItem, feedTitle: String?) {
    val author = item.author?.takeIf { it.isNotBlank() }
    val source = if (feedTitle != null && author != null) "$feedTitle ($author)" else feedTitle ?: author
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        source?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item.pubDate?.let {
            Text(
                text = articleDate(it),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        SelectionContainer {
            Text(
                text = HtmlUtils.decodeHtmlEntities(item.title ?: stringResource(R.string.news_no_title)),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** A podcast, a video or any other file, which another app opens. */
@Composable
private fun Attachment(mimeType: String?, onOpen: () -> Unit) {
    val (icon, action) = when (mimeType?.substringBefore('/')) {
        "audio" -> Icons.Default.Audiotrack to R.string.news_play_audio
        "video" -> Icons.Default.VideoLibrary to R.string.news_play_video
        "image" -> Icons.Default.Image to R.string.news_open_image
        else -> Icons.Default.AttachFile to R.string.news_open_attachment
    }
    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            text = stringResource(R.string.news_attachment),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(action))
        }
    }
}
