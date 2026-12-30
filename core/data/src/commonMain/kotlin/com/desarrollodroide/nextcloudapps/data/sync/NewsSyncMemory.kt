package com.desarrollodroide.nextcloudapps.data.sync

import com.russhwolf.settings.Settings

/** What the sync of News has to remember from one launch to the next and is not in the articles. */
class NewsSyncMemory(private val settings: Settings) {

    /**
     * It is here because this is what everything that saves the news has in common.
     *
     * The ViewModel of News outlives the session and waits for each answer to go on. So here nobody is stopped: what
     * arrives late is left out, with [SignOutGuard.Session.saveIfOpen].
     */
    val signOutGuard = SignOutGuard()

    /** The download of the older articles goes on from this one. `null` if it has not started. */
    var downloadedDownTo: Long?
        get() = settings.getLongOrNull(KEY_DOWNLOADED_DOWN_TO)
        set(value) = if (value == null) settings.remove(KEY_DOWNLOADED_DOWN_TO)
        else settings.putLong(KEY_DOWNLOADED_DOWN_TO, value)

    /** There are no older articles left to download. */
    var hasAllArticles: Boolean
        get() = settings.getBoolean(KEY_HAS_ALL_ARTICLES, false)
        set(value) = settings.putBoolean(KEY_HAS_ALL_ARTICLES, value)

    /** Stars put here that the server has accepted, but nothing yet says that it has them. */
    var starsToCheck: Set<Long>
        get() = getIds(KEY_STARS_TO_CHECK)
        set(value) = setIds(KEY_STARS_TO_CHECK, value)

    /** Stars put here on articles that the server no longer has: there is no other copy of them. */
    var starsOnlyHere: Set<Long>
        get() = getIds(KEY_STARS_ONLY_HERE)
        set(value) = setIds(KEY_STARS_ONLY_HERE, value)

    /** The articles have to be downloaded from the beginning. */
    fun forgetDownload() {
        downloadedDownTo = null
        hasAllArticles = false
    }

    fun clear() {
        forgetDownload()
        starsToCheck = emptySet()
        starsOnlyHere = emptySet()
    }

    private fun getIds(key: String): Set<Long> =
        settings.getStringOrNull(key)?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet().orEmpty()

    private fun setIds(key: String, ids: Set<Long>) {
        if (ids.isEmpty()) settings.remove(key) else settings.putString(key, ids.joinToString(","))
    }

    private companion object {
        const val KEY_DOWNLOADED_DOWN_TO = "news_downloaded_down_to"
        const val KEY_HAS_ALL_ARTICLES = "news_has_all_articles"
        const val KEY_STARS_TO_CHECK = "news_stars_to_check"
        const val KEY_STARS_ONLY_HERE = "news_stars_only_here"
    }
}
