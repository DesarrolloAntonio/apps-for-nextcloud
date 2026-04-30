package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

        // Article body with HTML rendering (filter duplicate featured image)
        val featuredImageUrl = item.mediaThumbnail?.takeIf { it.isNotBlank() }
            ?: item.enclosureLink?.takeIf { item.enclosureMime?.startsWith("image") == true }

        SelectionContainer {
            HtmlText(
                html = item.body ?: "<p>No content</p>",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                onLinkClick = { url -> onOpenInBrowser(url) },
                featuredImageUrl = featuredImageUrl
            )
        }

        // Enclosure (podcast/video) - only show if not an image (already shown as header)
        item.enclosureLink?.let { enclosureUrl ->
            if (item.enclosureMime?.startsWith("image") != true) {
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
                                else -> Icons.Default.AttachFile
                            },
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                item.enclosureMime?.startsWith("audio") == true -> "Play Audio"
                                item.enclosureMime?.startsWith("video") == true -> "Play Video"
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
