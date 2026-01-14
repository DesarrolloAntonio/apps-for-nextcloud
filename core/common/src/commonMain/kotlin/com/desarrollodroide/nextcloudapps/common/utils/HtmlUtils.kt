package com.desarrollodroide.nextcloudapps.common.utils

object HtmlUtils {

    /**
     * Strips HTML tags and converts to plain text with line breaks preserved.
     * Suitable for full content display.
     */
    fun stripHtmlTags(html: String): String {
        return html
            .replace(Regex("<br\\s*/?>"), "\n")
            .replace(Regex("<p\\s*[^>]*>"), "\n")
            .replace(Regex("</p>"), "\n")
            .replace(Regex("<[^>]*>"), "")
            .decodeEntities()
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    /**
     * Strips HTML tags for preview/summary text.
     * Converts all whitespace to single spaces for compact display.
     */
    fun stripHtmlTagsForPreview(html: String): String {
        return html
            .replace(Regex("<br\\s*/?>"), " ")
            .replace(Regex("<p\\s*[^>]*>"), " ")
            .replace(Regex("</p>"), " ")
            .replace(Regex("<[^>]*>"), "")
            .decodeEntities()
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Decodes common HTML entities to their character equivalents.
     */
    fun decodeHtmlEntities(html: String): String {
        return html.decodeEntities()
    }

    private fun String.decodeEntities(): String {
        return this
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }
}
