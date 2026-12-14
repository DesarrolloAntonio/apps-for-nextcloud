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
            // News lists carry the body cut to 500 characters and the cut can land inside a tag:
            // `<a target="_blank" rel=…` without a `>` would show up as is in the preview. Whatever
            // is left open is removed.
            .replace(Regex("<[^>]*$"), "")
            // The same cut can also land inside an ENTITY: "'GTA VI&" would show a dangling "&".
            // A half-written entity at the end of the cut is removed.
            .replace(Regex("&[#a-zA-Z0-9]{0,8}$"), "")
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

    /** `&#039;`, `&#8217;`, `&#x2019;`… — decimal and hexadecimal, with or without leading zeros. */
    private val NUMERIC_ENTITY = Regex("&#(x|X)?([0-9a-fA-F]+);")

    /**
     * Numeric entities go through a regular expression, so any of them is decoded. A literal list
     * would miss most: feeds write `&#39;` and `&#039;` interchangeably, and also use a lot of
     * `&#8217;` (the typographic quote), `&#8230;` (…) and the hexadecimal forms.
     *
     * Named entities are still listed by hand because the KMP stdlib has no HTML entity table and
     * the usual five cover what shows up.
     *
     * **`&amp;` is decoded LAST on purpose.** If it ran earlier, `&amp;#39;` — which is the literal
     * text "&#39;", not a quote — would become `&#39;` and the next pass would turn it into a
     * quote: double decoding, and the original text lost.
     */
    private fun String.decodeEntities(): String {
        return this
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace(NUMERIC_ENTITY) { match ->
                val isHex = match.groupValues[1].isNotEmpty()
                val code = match.groupValues[2].toIntOrNull(if (isHex) 16 else 10)
                when {
                    code == null || code !in 1..0x10FFFF -> match.value
                    code <= 0xFFFF -> code.toChar().toString()
                    else -> {
                        // Outside the BMP (emoji): a surrogate pair, which `Char` cannot hold.
                        val v = code - 0x10000
                        charArrayOf(
                            (0xD800 + (v shr 10)).toChar(),
                            (0xDC00 + (v and 0x3FF)).toChar()
                        ).concatToString()
                    }
                }
            }
            .replace("&amp;", "&")
    }

    /**
     * Extracts the first image URL from HTML content.
     * Used for generating thumbnails from article body.
     */
    fun extractFirstImageUrl(html: String): String? {
        // Pattern to match img src attribute
        val pattern = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val match = pattern.find(html) ?: return null
        val imageUrl = match.groupValues.getOrNull(1) ?: return null

        // Skip data URLs and tracking pixels
        if (imageUrl.startsWith("data:") ||
            imageUrl.contains("1x1") ||
            imageUrl.contains("pixel") ||
            imageUrl.contains("tracking")) {
            return null
        }

        return imageUrl
    }

    /**
     * Upgrades `http://` image URLs to `https://`.
     *
     * Some feeds (a WordPress one, for instance) write `src="http://..."` while their own `srcset`,
     * in the same tag, uses `https`. On Android the images show because the app allows cleartext
     * traffic (`network_security_config.xml`, **on purpose**: many people run their Nextcloud on a
     * home router over HTTP). On iOS they do not: App Transport Security blocks the cleartext
     * request **before** the server can answer with its redirect to https, so the image is never
     * even tried.
     *
     * The scheme is upgraded instead of opening a hole in ATS because these are images from
     * third-party sites, not the user's server: there is no reason to request them in cleartext.
     * The user's server goes through another path and **keeps** its HTTP permission.
     *
     * **Local hosts are left alone** ([isLocalHost]): a blog on the LAN over http will not have a
     * certificate, and upgrading it to https would break it on Android, which shows it today.
     */
    fun upgradeToHttps(url: String?): String? {
        if (url == null || !url.startsWith("http://", ignoreCase = true)) return url
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        return if (isLocalHost(host)) url else "https://" + url.substring("http://".length)
    }

    /** The same upgrade, but for every `src` in an HTML body. See [upgradeToHttps]. */
    fun upgradeHtmlImagesToHttps(html: String?): String? {
        if (html == null || !html.contains("http://", ignoreCase = true)) return html
        return html.replace(IMG_SRC) { match ->
            val (prefix, url) = match.destructured
            prefix + upgradeToHttps(url)
        }
    }

    /** `src="..."` / `src='...'`, capturing what comes before the URL separately to rebuild it. */
    private val IMG_SRC = Regex("""(src\s*=\s*["'])(http://[^"']+)""", RegexOption.IGNORE_CASE)

    /** Private names and ranges: none of these can have a public certificate. */
    private fun isLocalHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan")) return true
        val octets = host.split('.')
        if (octets.size != 4 || octets.any { it.toIntOrNull() == null }) return false
        val (a, b) = octets[0].toInt() to octets[1].toInt()
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
    }
}
