package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import com.desarrollodroide.nextcloudapps.domain.usecase.share.appendShared

/*
 * Lo que no depende de Android de las hojas de compartir: el id de los atajos de Direct Share,
 * añadir lo compartido al final de algo que ya existe y el título de una página. Separado de
 * ShareTargets.kt para poder probarlo sin dispositivo.
 */

private const val SHORTCUT_PREFIX = "share."

/**
 * Id del atajo de Direct Share: `share.<destino>.<lo elegido>` — «share.deck.12.40» (tablero 12,
 * lista 40), «share.notes.Recetas», «share.bookmarks.7». Cambia si cambia el destino, como pide
 * Android (un id nunca se reutiliza para otra cosa).
 */
fun shareShortcutId(target: ShareTarget, destination: String): String =
    "$SHORTCUT_PREFIX${target.key}.$destination"

/** El destino y lo elegido de un id de [shareShortcutId]; `null` si no es uno de los nuestros. */
fun parseShareShortcutId(id: String): Pair<ShareTarget, String>? {
    if (!id.startsWith(SHORTCUT_PREFIX)) return null
    val rest = id.removePrefix(SHORTCUT_PREFIX)
    val target = ShareTarget.entries.firstOrNull { rest.startsWith("${it.key}.") } ?: return null
    return target to rest.removePrefix("${target.key}.")
}

/** Destino de Deck en un atajo: tablero y lista. */
fun deckShortcutDestination(boardId: Int, stackId: Int): String = "$boardId.$stackId"

fun parseDeckShortcutDestination(destination: String): Pair<Int, Int>? {
    val parts = destination.split('.')
    if (parts.size != 2) return null
    val board = parts[0].toIntOrNull() ?: return null
    val stack = parts[1].toIntOrNull() ?: return null
    return board to stack
}

/**
 * [existing] con [addition] al final, separados por una línea en blanco. Es lo que hace «Add to
 * card» / «Add to note»: no se toca nada de lo que ya había. La misma regla que la importación de
 * la extensión de iOS, por eso vive en core/domain.
 */
fun appendSharedText(existing: String?, addition: String): String = appendShared(existing, addition)

private val ogTitleRegexes = listOf(
    Regex("""<meta[^>]+property\s*=\s*["']og:title["'][^>]*content\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE),
    Regex("""<meta[^>]+content\s*=\s*["']([^"']*)["'][^>]*property\s*=\s*["']og:title["']""", RegexOption.IGNORE_CASE)
)
private val titleRegex = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)

/**
 * El título de una página HTML: el `og:title` si lo tiene (suele ser el limpio, sin « | Sitio») y
 * si no el `<title>`. `null` si no hay ninguno o está vacío.
 */
fun extractHtmlTitle(html: String): String? {
    val raw = ogTitleRegexes.firstNotNullOfOrNull { it.find(html)?.groupValues?.get(1) }
        ?.takeIf { it.isNotBlank() }
        ?: titleRegex.find(html)?.groupValues?.get(1)
        ?: return null
    return decodeHtmlEntities(raw).replace(Regex("""\s+"""), " ").trim().takeIf { it.isNotEmpty() }
}

private fun decodeHtmlEntities(text: String): String =
    Regex("""&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos|#39|nbsp);""").replace(text) { match ->
        when (val entity = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39" -> "'"
            "nbsp" -> " "
            else -> {
                val code = if (entity.startsWith("#x")) entity.drop(2).toIntOrNull(16) else entity.drop(1).toIntOrNull()
                code?.let { String(Character.toChars(it)) } ?: match.value
            }
        }
    }
