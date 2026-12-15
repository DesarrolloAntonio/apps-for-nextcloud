package com.desarrollodroide.nextcloudapps.model.news

/** Names that trackers give to their servers (`pixel.wp.com`) and to their images (`/1x1.gif`). */
private val TRACKER_NAMES = setOf(
    "pixel", "beacon", "analytics", "tracking", "track", "counter", "stat", "stats",
    "1x1", "spacer", "blank", "transparent"
)

private val TRACKER_HOSTS = listOf("feedburner", "feedproxy", "doubleclick", "googlesyndication", "adsense")

private val TRACKER_PATHS = listOf("facebook.com/tr", "twitter.com/i/", "linkedin.com/px")

/**
 * Is this image of an article something to see, and not a tracker?
 *
 * The names are compared whole: looking for them anywhere in the address would hide the images of any
 * `static.example.com`, or a `pixel-9-review.jpg`.
 */
fun isContentImage(url: String): Boolean {
    val address = url.lowercase().substringBefore('#').substringBefore('?')
    if (!address.startsWith("http://") && !address.startsWith("https://")) return false
    val location = address.substringAfter("://").trimEnd('/')
    val host = location.substringBefore('/')
    val file = location.substringAfter('/', missingDelimiterValue = "").substringAfterLast('/').substringBeforeLast('.')
    return file !in TRACKER_NAMES &&
        host.split('.').none { it in TRACKER_NAMES } &&
        TRACKER_HOSTS.none { it in host } &&
        TRACKER_PATHS.none { it in location }
}
