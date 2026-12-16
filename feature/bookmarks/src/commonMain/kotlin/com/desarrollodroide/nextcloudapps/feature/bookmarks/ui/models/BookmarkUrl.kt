package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

/**
 * The URL as it has to be sent, or `null` if it is not valid.
 *
 * `ManageBookmarksUseCase` requires a scheme, so "example.com" is completed to "https://example.com". The forms call
 * this before closing: a rejection that arrives afterwards loses what was typed.
 */
fun normalizeUrl(url: String): String? {
    val cleaned = url.trim()
    if (cleaned.isBlank()) return null
    // A URL has no spaces. The server would answer 400 to "https://qa example" and the change would stay pending
    // forever.
    if (cleaned.any { it.isWhitespace() }) return null
    val withScheme = when {
        cleaned.startsWith("http://") || cleaned.startsWith("https://") -> cleaned
        // A different scheme (ftp://, file://) is respected: the use case accepts them.
        Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(cleaned) -> cleaned
        else -> "https://$cleaned"
    }
    // After the scheme there must be something that looks like a host.
    val rest = withScheme.substringAfter("://")
    return if (rest.isNotBlank() && !rest.startsWith("/")) withScheme else null
}
