package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/**
 * Represents a segment of HTML content - either text or an image
 */
private sealed class HtmlSegment {
    data class TextSegment(val html: String) : HtmlSegment()
    data class ImageSegment(val url: String, val alt: String?) : HtmlSegment()
}

/**
 * Android implementation that renders HTML with inline images.
 * Parses HTML into segments and renders text with AnnotatedString.fromHtml()
 * and images with Coil's AsyncImage.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun HtmlText(
    html: String,
    modifier: Modifier,
    onLinkClick: ((String) -> Unit)?,
    featuredImageUrls: List<String> = emptyList()
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val linkColor = MaterialTheme.colorScheme.primary
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        color = textColor,
        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.5f
    )

    // Cada enlace lleva este listener propio y no el que pone Compose por defecto, que abre con
    // `LocalUriHandler` cualquier esquema que traiga el feed (`javascript:`, `intent:`…) y revienta si
    // no hay quien lo atienda. Así el toque va a [onLinkClick], que es `openUrl` con su lista blanca
    // http/https (O5-P0-3). Con el `ClickableText` de antes el enlace se comía el toque y
    // [onLinkClick] no llegaba a llamarse: medido en el emulador el 2026-12-10, el navegador se
    // abría sin el `FLAG_ACTIVITY_NEW_TASK` que pone `openUrl`. Sin [onLinkClick], el enlace no abre.
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkListener = remember {
        LinkInteractionListener { link ->
            (link as? LinkAnnotation.Url)?.let { currentOnLinkClick?.invoke(it.url) }
        }
    }

    // Parse HTML into segments (text and images), removing duplicate featured image
    val segments = remember(html, featuredImageUrls) {
        parseHtmlSegments(html).filterDuplicateFeaturedImage(featuredImageUrls)
    }

    Column(modifier = modifier) {
        segments.forEachIndexed { index, segment ->
            when (segment) {
                is HtmlSegment.TextSegment -> {
                    if (segment.html.isNotBlank()) {
                        val annotatedString = remember(segment.html, linkColor) {
                            AnnotatedString.fromHtml(
                                htmlString = segment.html,
                                linkStyles = TextLinkStyles(
                                    style = SpanStyle(color = linkColor)
                                ),
                                linkInteractionListener = linkListener
                            )
                        }

                        if (annotatedString.text.isNotBlank()) {
                            Text(
                                text = annotatedString,
                                style = textStyle
                            )
                        }
                    }
                }

                is HtmlSegment.ImageSegment -> {
                    // Filter out tracking pixels and tiny images
                    if (isValidContentImage(segment.url)) {
                        Spacer(modifier = Modifier.height(12.dp))
                        AsyncImage(
                            model = segment.url,
                            contentDescription = segment.alt,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 100.dp, max = 400.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

/**
 * Parses HTML into segments of text and images
 */
private fun parseHtmlSegments(html: String): List<HtmlSegment> {
    val segments = mutableListOf<HtmlSegment>()

    // Regex to match img tags
    val imgRegex = Regex(
        """<img[^>]+src\s*=\s*["']([^"']+)["'][^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    var lastIndex = 0

    imgRegex.findAll(html).forEach { match ->
        // Add text before this image
        if (match.range.first > lastIndex) {
            val textBefore = html.substring(lastIndex, match.range.first)
            if (textBefore.isNotBlank()) {
                segments.add(HtmlSegment.TextSegment(textBefore))
            }
        }

        // Extract image URL and alt text
        val imageUrl = match.groupValues[1]
        val altRegex = Regex("""alt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        val altMatch = altRegex.find(match.value)
        val altText = altMatch?.groupValues?.getOrNull(1)

        segments.add(HtmlSegment.ImageSegment(imageUrl, altText))

        lastIndex = match.range.last + 1
    }

    // Add remaining text after last image
    if (lastIndex < html.length) {
        val remainingText = html.substring(lastIndex)
        if (remainingText.isNotBlank()) {
            segments.add(HtmlSegment.TextSegment(remainingText))
        }
    }

    // If no images found, return the whole HTML as text
    if (segments.isEmpty()) {
        segments.add(HtmlSegment.TextSegment(html))
    }

    return segments
}

/**
 * Quita del cuerpo la primera imagen si es una de las que ya pinta la cabecera.
 *
 * Recibe una **lista** y no una URL: el servidor inyecta preferentemente la `enclosure` y sólo cae a
 * `media:thumbnail`, mientras que el cliente prefiere el `thumbnail` para la cabecera. Si el
 * artículo trae las dos y no coinciden, comparar contra una sola no casaba y salían apiladas.
 */
private fun List<HtmlSegment>.filterDuplicateFeaturedImage(
    featuredImageUrls: List<String>
): List<HtmlSegment> {
    val featuredPaths = featuredImageUrls.filter { it.isNotBlank() }.map { extractImagePath(it) }
    if (featuredPaths.isEmpty()) return this
    val firstImageIndex = indexOfFirst { it is HtmlSegment.ImageSegment }
    if (firstImageIndex == -1) return this
    val firstImage = this[firstImageIndex] as HtmlSegment.ImageSegment
    return if (extractImagePath(firstImage.url) in featuredPaths) {
        toMutableList().apply { removeAt(firstImageIndex) }
    } else {
        this
    }
}

/**
 * Extracts the path component from a URL, ignoring query params and protocol,
 * so URLs like "https://cdn.com/img.jpg?w=800" and "https://cdn.com/img.jpg" match.
 */
private fun extractImagePath(url: String): String {
    return url
        .substringAfter("://")
        .substringBefore("?")
        .substringBefore("#")
        .trimEnd('/')
        .lowercase()
}

/**
 * Filters out tracking pixels, ads, and other non-content images
 */
private fun isValidContentImage(url: String): Boolean {
    val lowercaseUrl = url.lowercase()

    // Skip common tracking/pixel patterns
    val invalidPatterns = listOf(
        "tracking", "pixel", "beacon", "analytics",
        "1x1", "spacer", "blank", "transparent",
        "feedburner", "feedproxy", "stat", "counter",
        "doubleclick", "googlesyndication", "adsense",
        "facebook.com/tr", "twitter.com/i/", "linkedin.com/px"
    )

    if (invalidPatterns.any { lowercaseUrl.contains(it) }) {
        return false
    }

    // Must be a valid image URL
    if (!lowercaseUrl.startsWith("http")) {
        return false
    }

    return true
}
