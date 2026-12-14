package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import com.desarrollodroide.nextcloudapps.domain.usecase.share.appendShared

/*
 * The Android-independent parts of the share sheets: the id of the Direct Share shortcuts,
 * appending what was shared to the end of something that already exists, and a page's title.
 * Separate from ShareTargets.kt so it can be tested without a device.
 */

private const val SHORTCUT_PREFIX = "share."

/**
 * Id of the Direct Share shortcut: `share.<target>.<chosen item>` — "share.deck.12.40" (board 12,
 * list 40), "share.notes.Recipes", "share.bookmarks.7". It changes if the target changes, as
 * Android requires (an id is never reused for something else).
 */
fun shareShortcutId(target: ShareTarget, destination: String): String =
    "$SHORTCUT_PREFIX${target.key}.$destination"

/** The target and chosen item of an id from [shareShortcutId]; `null` if it is not one of ours. */
fun parseShareShortcutId(id: String): Pair<ShareTarget, String>? {
    if (!id.startsWith(SHORTCUT_PREFIX)) return null
    val rest = id.removePrefix(SHORTCUT_PREFIX)
    val target = ShareTarget.entries.firstOrNull { rest.startsWith("${it.key}.") } ?: return null
    return target to rest.removePrefix("${target.key}.")
}

/** Deck target in a shortcut: board and list. */
fun deckShortcutDestination(boardId: Int, stackId: Int): String = "$boardId.$stackId"

fun parseDeckShortcutDestination(destination: String): Pair<Int, Int>? {
    val parts = destination.split('.')
    if (parts.size != 2) return null
    val board = parts[0].toIntOrNull() ?: return null
    val stack = parts[1].toIntOrNull() ?: return null
    return board to stack
}

/**
 * [existing] with [addition] at the end, separated by a blank line. It is what "Add to card" /
 * "Add to note" does: nothing that was already there is touched. The same rule as the iOS
 * extension's import, which is why it lives in core/domain.
 */
fun appendSharedText(existing: String?, addition: String): String = appendShared(existing, addition)

private val ogTitleRegexes = listOf(
    Regex("""<meta[^>]+property\s*=\s*["']og:title["'][^>]*content\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE),
    Regex("""<meta[^>]+content\s*=\s*["']([^"']*)["'][^>]*property\s*=\s*["']og:title["']""", RegexOption.IGNORE_CASE)
)
private val titleRegex = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)

/**
 * The title of an HTML page: the `og:title` if it has one (usually the clean one, without
 * " | Site") and otherwise the `<title>`. `null` if there is none or it is empty.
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
