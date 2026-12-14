package com.desarrollodroide.nextcloudapps.feature.deck.utils

/**
 * A card title is a single line: an Enter in the field used to save it with a trailing newline.
 * Line breaks, including those of pasted text, become spaces and the edges are trimmed before
 * sending it.
 */
internal fun cleanCardTitle(raw: String): String = raw.replace(Regex("[\\r\\n]+"), " ").trim()
