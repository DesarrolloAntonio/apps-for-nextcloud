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
            // Las listas de News traen el cuerpo cortado a 500 caracteres y el corte puede caer
            // dentro de una etiqueta: `<a target="_blank" rel=…` sin `>` salía tal cual en la
            // vista previa (prueba interna de Play, 2026-11-11). Se quita lo que queda abierto.
            .replace(Regex("<[^>]*$"), "")
            // F42 (QA 2026-11-13): el mismo corte puede caer dentro de una ENTIDAD: «'GTA VI&» salía
            // con el «&» colgando (Xataka). Una entidad a medias al final del recorte se quita.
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

    /**
     * QA 2026-08-12 — «en iOS, sólo en este feed, no se ven las imágenes».
     *
     * El feed en cuestión (un WordPress) escribe `src="http://..."` mientras que su propio
     * `srcset`, en la misma etiqueta, va por `https`. En Android se ven porque la app permite
     * tráfico sin cifrar (`network_security_config.xml`, y está permitido **a propósito**: mucha
     * gente tiene su Nextcloud en el router de casa por HTTP). En iOS no: App Transport Security
     * corta la petición en claro **antes** de que el servidor pueda contestar con su redirección a
     * https, así que la imagen ni se intenta. De 1715 artículos con imagen, 21 —todos de ese
     * feed— venían por http.
     *
     * Se sube el esquema en vez de abrir un agujero en ATS porque esto son imágenes de webs
     * ajenas, no el servidor del usuario: no hay motivo para pedirlas en claro. El servidor del
     * usuario va por otro camino y **conserva** su permiso de HTTP.
     *
     * **No se tocan los hosts locales** ([isLocalHost]): un blog en la LAN por http no va a tener
     * certificado, y subirlo a https lo rompería en Android, que hoy sí lo muestra.
     */
    fun upgradeToHttps(url: String?): String? {
        if (url == null || !url.startsWith("http://", ignoreCase = true)) return url
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        return if (isLocalHost(host)) url else "https://" + url.substring("http://".length)
    }

    /** El mismo salto, pero para todos los `src` de un cuerpo HTML. Ver [upgradeToHttps]. */
    fun upgradeHtmlImagesToHttps(html: String?): String? {
        if (html == null || !html.contains("http://", ignoreCase = true)) return html
        return html.replace(IMG_SRC) { match ->
            val (prefix, url) = match.destructured
            prefix + upgradeToHttps(url)
        }
    }

    /** `src="..."` / `src='...'`, capturando por separado lo de antes de la URL para recomponerlo. */
    private val IMG_SRC = Regex("""(src\s*=\s*["'])(http://[^"']+)""", RegexOption.IGNORE_CASE)

    /** Nombres y rangos privados: nada de esto puede tener un certificado público. */
    private fun isLocalHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan")) return true
        val octets = host.split('.')
        if (octets.size != 4 || octets.any { it.toIntOrNull() == null }) return false
        val (a, b) = octets[0].toInt() to octets[1].toInt()
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
    }
}
