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

    /** `&#039;`, `&#8217;`, `&#x2019;`… — decimales y hexadecimales, con o sin ceros delante. */
    private val NUMERIC_ENTITY = Regex("&#(x|X)?([0-9a-fA-F]+);")

    /**
     * QA 2026-08-11: en la lista de artículos se leía **«Marvel&#039;s»** tal cual.
     *
     * La lista era literal, y sólo traía `&#39;` — la forma **sin** el cero de relleno. Los feeds
     * escriben las dos indistintamente, y además usan muchísimo `&#8217;` (la comilla tipográfica),
     * `&#8230;` (…) y las hexadecimales. Todas esas salían crudas en pantalla.
     *
     * Ahora las numéricas van por expresión regular, así que valen todas. Las con nombre siguen a
     * mano porque no hay una tabla de entidades HTML en el stdlib de KMP y las cinco de siempre
     * cubren lo que aparece.
     *
     * **`&amp;` se decodifica la ÚLTIMA a propósito.** Si fuera antes, `&amp;#39;` —que es el texto
     * literal «&#39;», no una comilla— se convertiría en `&#39;` y la pasada siguiente lo volvería
     * una comilla: doble decodificación, y el texto original perdido.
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
                        // Fuera del BMP (emoji): pareja de sustitutos, que `Char` no cubre.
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
}
