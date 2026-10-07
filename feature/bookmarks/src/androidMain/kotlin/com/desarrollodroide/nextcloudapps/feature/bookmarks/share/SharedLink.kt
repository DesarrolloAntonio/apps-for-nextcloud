package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText

/** Lo que llega al compartir con «Save to Bookmarks»: la dirección y, si viene, su título. */
data class SharedLink(val url: String, val title: String?)

/**
 * El enlace de un `ACTION_SEND` de texto (ver [parseSharedText]). El título sale del asunto o, si
 * no hay, de lo que acompaña a la URL en el texto.
 *
 * Devuelve `null` si en lo compartido no hay ninguna URL: no hay nada que guardar como marcador.
 */
fun parseSharedLink(text: String?, subject: String?): SharedLink? {
    val shared = parseSharedText(text, subject) ?: return null
    val url = shared.url ?: return null
    return SharedLink(url = url, title = shared.subject ?: shared.textWithoutUrl.takeIf { it.isNotEmpty() })
}
