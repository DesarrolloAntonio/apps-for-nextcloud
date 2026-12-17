package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

/** The tags as they are written in the field of a form. [parseTags] reads them back. */
fun joinTags(tags: List<String>): String = tags.joinToString(", ")

/**
 * The tags written in a field, separated by commas.
 *
 * A tag can have a comma of its own: the [known] ones (those of the bookmark and those suggested) are recognised whole,
 * or saving without touching them would turn "a,b" into two.
 */
fun parseTags(text: String, known: Collection<String>): List<String> {
    val pieces = text.split(",")
    val withComma = known.filter { "," in it }.map { it.trim() }.toSet()
    val longest = withComma.maxOfOrNull { tag -> tag.count { it == ',' } + 1 } ?: 1
    val tags = mutableListOf<String>()
    var start = 0
    while (start < pieces.size) {
        val length = (minOf(longest, pieces.size - start) downTo 2).firstOrNull { count ->
            pieces.subList(start, start + count).joinToString(",").trim() in withComma
        } ?: 1
        tags += pieces.subList(start, start + length).joinToString(",").trim()
        start += length
    }
    return tags.filter { it.isNotEmpty() }.distinct()
}
