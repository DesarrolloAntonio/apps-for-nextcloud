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
    val clean = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val match = urlRegex.find(clean)
    // Los paréntesis y la puntuación de cierre pegados a la URL son de la frase, no del enlace.
    val url = match?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
    val rest = match?.let { clean.removeRange(it.range) } ?: clean
    return SharedText(
        text = clean,
        subject = subject?.trim()?.takeIf { it.isNotEmpty() },
        url = url,
        textWithoutUrl = rest.trim().trim(':', '-', '–', '—', '(', ')').trim()
    )
}
