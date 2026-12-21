package com.desarrollodroide.nextcloudapps.feature.ui.components.share

/**
 * What arrives in a text `ACTION_SEND`, already split.
 *
 * Each app sends it its own way: Chrome puts the bare URL in `EXTRA_TEXT` and the page title in
 * `EXTRA_SUBJECT`; others send "Title https://…" or "Look at this: https://…" all in the text; and
 * when sharing selected text there is no URL at all.
 *
 * @property text the full text, without surplus whitespace.
 * @property subject the subject (`EXTRA_SUBJECT`), if present and not empty.
 * @property url the first http(s) address in the text, without the punctuation of the sentence.
 * @property textWithoutUrl what is left of the text once that URL is removed; empty if it was only
 *   the URL.
 */
data class SharedText(
    val text: String,
    val subject: String?,
    val url: String?,
    val textWithoutUrl: String
) {
    /**
     * The best title that can be extracted: the subject; otherwise what accompanies the URL;
     * otherwise the first line of the text. Trimmed to [maxLength] (Deck does not accept more than
     * 255).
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

/** Returns `null` if no text was shared. */
fun parseSharedText(text: String?, subject: String?): SharedText? {
    val trimmed = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val match = urlRegex.find(trimmed)
    val rawUrl = match?.value?.withoutSentencePunctuation()
    val url = rawUrl?.let(::withoutTracking)
    // The clean URL also inside the text, which is what ends up in the note or the card.
    val clean = if (rawUrl != null && url != rawUrl) trimmed.replace(rawUrl, url!!) else trimmed
    val rest = rawUrl?.let { trimmed.replace(it, "") } ?: trimmed
    return SharedText(
        text = clean,
        subject = subject?.trim()?.takeIf { it.isNotEmpty() },
        url = url,
        textWithoutUrl = rest.trim().trim(':', '-', '–', '—', '(', ')').trim()
    )
}

/**
 * Without the punctuation stuck to the end, which belongs to the sentence and not to the link. A closing bracket is of
 * the link if it was opened in it: `…/wiki/Blade_Runner_(film)`.
 */
private fun String.withoutSentencePunctuation(): String {
    var url = this
    while (url.isNotEmpty()) {
        val belongsToSentence = when (val last = url.last()) {
            ')' -> url.count { it == ')' } > url.count { it == '(' }
            ']' -> url.count { it == ']' } > url.count { it == '[' }
            else -> last in ".,;:!?\"'"
        }
        if (!belongsToSentence) break
        url = url.dropLast(1)
    }
    return url
}

/** Parameters that only serve to track where the visit came from. */
private val trackingParams = setOf("fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "igshid")

/**
 * [url] without the tracking parameters (`utm_*`, `fbclid`…): Safari, for example, adds `utm_campaign=safari_share_1`
 * to everything it shares, and it would end up stored in the card or the bookmark. The rest of the URL is untouched,
 * and so is the order of the other parameters.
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
