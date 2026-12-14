package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.cardReferenceOf

/**
 * Height of the strip. It has to fit two lines of title + two of description + the domain:
 * at 104dp iOS cut the title mid-word instead of wrapping to the second line.
 */
private val PreviewHeight = 124.dp

/** Width of the thumbnail. The web gives it much more, but there is room to spare there and not on a phone. */
private val ThumbWidth = 124.dp

/**
 * The preview of the link the card carries in its title, like the web's in the detail dialog
 * header: thumbnail, page title, description and domain. Tapping it opens the link.
 *
 * Draws nothing if the card has no resolved link, which is most of them.
 *
 * **The thumbnail is served by Nextcloud, not by the linked site**: `thumb` comes as
 * `…/index.php/core/references/preview/<hash>`, so it needs the session and the authentication
 * header, like attachments. Hence `AuthenticatedAsyncImage` and not a bare load.
 */
@Composable
fun CardLinkPreview(
    card: Card,
    authHeader: String,
    modifier: Modifier = Modifier
) {
    val reference = remember(card.referenceData) { cardReferenceOf(card.referenceData) } ?: return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            // The fixed height is for the thumbnail. Without it the card fits the text: with a plain
            // `height`, a link without og:image left an empty gap under the domain.
            .then(if (reference.imageUrl != null) Modifier.height(PreviewHeight) else Modifier)
            // `openUrl` (core/common) and not `uriHandler.openUri`: the URL comes from a card that anyone
            // may have written, and that is where the http/https allowlist lives.
            .clickable { openUrl(reference.link) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            reference.imageUrl?.let { thumb ->
                AuthenticatedAsyncImage(
                    url = thumb,
                    contentDescription = null,
                    authToken = authHeader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(ThumbWidth)
                        .fillMaxHeight(),
                    // No noise while loading: the strip already has its space reserved, and an error cross where
                    // a thumbnail should go looks worse than a blank space.
                    showLoadingIndicator = false,
                    showErrorIcon = false
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = reference.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                reference.description?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = hostOf(reference.link),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * The domain, which is what the web shows under the description.
 *
 * It is deliberately not in `core/model`: in Swift this is `URL.host`, which does it better,
 * and adding a function to the framework would force a ~15 minute Kotlin/Native link for
 * nothing.
 */
private fun hostOf(link: String): String =
    link.substringAfter("://")
        .substringBefore('/')
        .substringBefore(':')
        .removePrefix("www.")
