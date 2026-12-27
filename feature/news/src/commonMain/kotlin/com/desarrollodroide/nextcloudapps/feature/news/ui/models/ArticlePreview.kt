package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.common.utils.HtmlUtils
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.isContentImage

/** What a row of the list takes out of the text of an article: an image, a summary or the link that it is. */
class ArticlePreview(private val item: NewsItem) {

    /** The image that the feed gives, or the first one of the text that is something to see. */
    val thumbnailUrl: String?
        get() = item.mediaThumbnail?.takeIf { it.isNotBlank() }
            ?: item.enclosureLink?.takeIf { it.isNotBlank() && item.enclosureMime?.startsWith("image/") == true }
            ?: IMAGE.findAll(item.body.orEmpty()).map { it.groupValues[1] }.firstOrNull(::isContentImage)

    /** The beginning of the text without its tags, or nothing if there is none. */
    fun summary(maxLength: Int): String = HtmlUtils.stripHtmlTagsForPreview(item.body.orEmpty()).take(maxLength)

    /**
     * The address of an article that is nothing but a link, or null.
     *
     * The feeds of Hacker News send "Article URL: … Comments URL: … Points: … # Comments: …" as the text. The name of
     * the feed is not looked at: without the addresses and those labels, no prose is left.
     */
    val linkUrl: String?
        get() {
            val url = item.url?.takeIf { it.isNotEmpty() } ?: return null
            val prose = HtmlUtils.stripHtmlTagsForPreview(item.body.orEmpty())
                .replace(ADDRESS, " ")
                .replace(LINK_LABELS, " ")
            return url.takeIf { prose.count { it.isLetter() } < MIN_PROSE_LETTERS }
        }

    private companion object {
        val IMAGE = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val ADDRESS = Regex("""https?://\S+""")
        val LINK_LABELS = Regex("(article url|comments url|points|# ?comments)\\s*:?|[0-9#:]", RegexOption.IGNORE_CASE)

        /** With fewer letters than these there is nothing to read. */
        const val MIN_PROSE_LETTERS = 15
    }
}
