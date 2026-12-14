package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText

/** What arrives when sharing to "Save to Bookmarks": the address and, if present, its title. */
data class SharedLink(val url: String, val title: String?)

/**
 * The link from a text `ACTION_SEND` (see [parseSharedText]). The title comes from the subject or,
 * if there is none, from what accompanies the URL in the text.
 *
 * Returns `null` if the shared content has no URL: there is nothing to save as a bookmark.
 */
fun parseSharedLink(text: String?, subject: String?): SharedLink? {
    val shared = parseSharedText(text, subject) ?: return null
    val url = shared.url ?: return null
    return SharedLink(url = url, title = shared.subject ?: shared.textWithoutUrl.takeIf { it.isNotEmpty() })
}
