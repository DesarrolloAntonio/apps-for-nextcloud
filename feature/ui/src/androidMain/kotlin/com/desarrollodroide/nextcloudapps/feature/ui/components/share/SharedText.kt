package com.desarrollodroide.nextcloudapps.feature.ui.components.share

/**
 * Lo que llega en un `ACTION_SEND` de texto, ya separado.
 *
 * Cada app lo manda a su manera: Chrome pone la URL sola en `EXTRA_TEXT` y el título de la página
 * en `EXTRA_SUBJECT`; otras mandan «Título https://…» o «Mira esto: https://…» todo en el texto; y
 * al compartir un texto seleccionado no hay URL ninguna.
 *
 * @property text el texto completo, sin espacios sobrantes.
 * @property subject el asunto (`EXTRA_SUBJECT`), si viene y no está vacío.
 * @property url la primera dirección http(s) del texto, sin la puntuación de la frase pegada.
 * @property textWithoutUrl lo que queda del texto al quitar esa URL; vacío si sólo era la URL.
 */
data class SharedText(
    val text: String,
    val subject: String?,
    val url: String?,
    val textWithoutUrl: String
) {
    /**
     * El mejor título que se puede sacar: el asunto; si no, lo que acompaña a la URL; si no, la
     * primera línea del texto. Recortado a [maxLength] (Deck no admite más de 255).
     */
    fun suggestedTitle(maxLength: Int = 255): String {
        val candidate = subject
            ?: textWithoutUrl.takeIf { it.isNotEmpty() }?.lineSequence()?.first()
            ?: url
            ?: text.lineSequence().first()
        return candidate.trim().take(maxLength)
    }
}

private val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

/** Devuelve `null` si no se ha compartido ningún texto. */
fun parseSharedText(text: String?, subject: String?): SharedText? {
    val trimmed = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val match = urlRegex.find(trimmed)
    // Los paréntesis y la puntuación de cierre pegados a la URL son de la frase, no del enlace.
    val rawUrl = match?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
    val url = rawUrl?.let(::withoutTracking)
    // La URL limpia también dentro del texto, que es lo que acaba en la nota o la tarjeta.
    val clean = if (rawUrl != null && url != rawUrl) trimmed.replace(rawUrl, url!!) else trimmed
    val rest = rawUrl?.let { trimmed.replace(it, "") } ?: trimmed
    return SharedText(
        text = clean,
        subject = subject?.trim()?.takeIf { it.isNotEmpty() },
        url = url,
        textWithoutUrl = rest.trim().trim(':', '-', '–', '—', '(', ')').trim()
    )
}

/** Parámetros que sólo sirven para seguir de dónde vino la visita. */
private val trackingParams = setOf("fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "igshid")

/**
 * [url] sin los parámetros de seguimiento (`utm_*`, `fbclid`…). Safari, por ejemplo, añade
 * `utm_campaign=safari_share_1` a todo lo que comparte, y acababa guardado en la tarjeta o el
 * marcador. El resto de la URL no se toca, ni el orden de los demás parámetros.
 */
fun withoutTracking(url: String): String {
    val hashAt = url.indexOf('#')
    val beforeHash = if (hashAt >= 0) url.substring(0, hashAt) else url
    val fragment = if (hashAt >= 0) url.substring(hashAt) else ""
    val queryAt = beforeHash.indexOf('?')
    if (queryAt < 0) return url
    val kept = beforeHash.substring(queryAt + 1).split('&').filter { param ->
        val name = param.substringBefore('=').lowercase()
        param.isNotEmpty() && !name.startsWith("utm_") && name !in trackingParams
    }
    val base = beforeHash.substring(0, queryAt)
    return (if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")) + fragment
}
