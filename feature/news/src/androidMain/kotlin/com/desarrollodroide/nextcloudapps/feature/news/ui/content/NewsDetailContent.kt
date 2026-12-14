package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.DateUtils
import com.desarrollodroide.nextcloudapps.common.utils.HtmlUtils
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.HtmlText
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

/**
 * Reusable content for article detail.
 * Can be used in both full-screen mode and as a pane in adaptive layouts.
 */
@Composable
fun NewsDetailContent(
    item: NewsItem,
    feedTitle: String?,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
    ) {
        // Top spacer to push content below a transparent top bar (when applicable).
        Spacer(modifier = Modifier.height(contentPadding.calculateTopPadding()))

        // Header image.
        //
        // It was always computed, but ONLY to pass it to [HtmlText], which removes the first image
        // from the body if it matches, "because the header already shows it". On Android there was no
        // header (iOS has one, `NewsArticleDetailView.swift:62`), so the article ended up without its
        // main image: not on top, not in the body, and not as an attachment (the «Attachment» block
        // below also skips images "because they already show as the header"). With the server's
        // full-text scraping the body ALWAYS starts with that image, so it hit every article.
        val featuredImageUrl = item.mediaThumbnail?.takeIf { it.isNotBlank() }
            ?: item.enclosureLink?.takeIf { item.enclosureMime?.startsWith("image") == true }
        // If the header fails to load (e.g. a 200 MB PNG that the size cap does not let download), the
        // image attachment goes back to the «Attachment» block below: without that the article had no
        // way to reach its image.
        var featuredImageFailed by remember(featuredImageUrl) { mutableStateOf(false) }
        featuredImageUrl?.let { url ->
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
                // If the image fails to load, no grey gap is left: the body already comes without it and an
                // empty rectangle at the very top is worse than nothing.
                error = {},
                success = { SubcomposeAsyncImageContent() },
                onError = { featuredImageFailed = true }
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Article header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Feed title + author on one line (truncated if long)
            val author = item.author?.takeIf { it.isNotBlank() }
            val feedAuthorText = when {
                feedTitle != null && author != null -> "$feedTitle ($author)"
                feedTitle != null -> feedTitle
                author != null -> author
                else -> null
            }
            feedAuthorText?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Date on its own line below
            item.pubDate?.let { timestamp ->
                Text(
                    text = DateUtils.formatFullTimestamp(timestamp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Title
            SelectionContainer {
                Text(
                    text = HtmlUtils.decodeHtmlEntities(item.title ?: "No title"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        SelectionContainer {
            HtmlText(
                html = item.body ?: "<p>No content</p>",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                onLinkClick = { url -> onOpenInBrowser(url) },
                // Both candidates, not just the one that ended up as the header: the body may contain the
                // other one.
                featuredImageUrls = listOfNotNull(item.mediaThumbnail, item.enclosureLink)
                    .filter { it.isNotBlank() }
            )
        }

        // Enclosure (podcast/video). Images are skipped, as they already show in the header, unless
        // the header failed to load.
        item.enclosureLink?.let { enclosureUrl ->
            val isImage = item.enclosureMime?.startsWith("image") == true
            if (!isImage || featuredImageFailed) {
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Attachment",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { onOpenInBrowser(enclosureUrl) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = when {
                                item.enclosureMime?.startsWith("audio") == true -> Icons.Default.Audiotrack
                                item.enclosureMime?.startsWith("video") == true -> Icons.Default.VideoLibrary
                                isImage -> Icons.Default.Image
                                else -> Icons.Default.AttachFile
                            },
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                item.enclosureMime?.startsWith("audio") == true -> "Play Audio"
                                item.enclosureMime?.startsWith("video") == true -> "Play Video"
                                isImage -> "Open Image"
                                else -> "Open Attachment"
                            }
                        )
                    }
                }
            }
        }

        Spacer(
            modifier = Modifier.height(32.dp + contentPadding.calculateBottomPadding())
        )
    }
}
