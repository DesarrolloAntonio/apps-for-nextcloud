package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Ids de los atajos de Direct Share y el título de una página compartida («Add to …» en core/domain). */
class ShareDestinationsTest {

    @Test
    fun given_deckDestination_shortcutIdRoundTrips() {
        val id = shareShortcutId(ShareTarget.DECK, deckShortcutDestination(boardId = 12, stackId = 40))

        assertEquals("share.deck.12.40", id)
        val (target, destination) = parseShareShortcutId(id)!!
        assertEquals(ShareTarget.DECK, target)
        assertEquals(12 to 40, parseDeckShortcutDestination(destination))
    }

    @Test
    fun given_notesCategoryWithDotsAndSlashes_destinationIsKeptWhole() {
        val id = shareShortcutId(ShareTarget.NOTES, "Work/v1.2 notes")

        assertEquals(ShareTarget.NOTES to "Work/v1.2 notes", parseShareShortcutId(id))
    }

    @Test
    fun given_noCategory_destinationIsEmpty() {
        assertEquals(ShareTarget.NOTES to "", parseShareShortcutId(shareShortcutId(ShareTarget.NOTES, "")))
    }

    @Test
    fun given_foreignShortcutId_parseIsNull() {
        assertNull(parseShareShortcutId("open_deck"))
        assertNull(parseShareShortcutId("share.news.3"))
        assertNull(parseDeckShortcutDestination("12"))
        assertNull(parseDeckShortcutDestination("a.b"))
    }

    @Test
    fun given_ogTitle_itWinsOverTitleTag() {
        val html = """<html><head><title>Article | Site</title>
            <meta property="og:title" content="Article &amp; more"></head>"""

        assertEquals("Article & more", extractHtmlTitle(html))
    }

    @Test
    fun given_ogTitleWithContentFirst_itIsFound() {
        assertEquals("Hi", extractHtmlTitle("""<meta content="Hi" property="og:title" />"""))
    }

    @Test
    fun given_onlyTitleTagOnSeveralLines_itIsCollapsed() {
        assertEquals("Café — día 1", extractHtmlTitle("<TITLE>\n  Caf&#233; &#x2014;\n día 1 </TITLE>"))
    }

    @Test
    fun given_noTitle_isNull() {
        assertNull(extractHtmlTitle("<html><head></head></html>"))
        assertNull(extractHtmlTitle("<title>   </title>"))
    }
}
