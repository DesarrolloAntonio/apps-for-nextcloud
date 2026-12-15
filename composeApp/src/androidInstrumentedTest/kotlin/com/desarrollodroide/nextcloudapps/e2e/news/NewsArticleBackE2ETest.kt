package com.desarrollodroide.nextcloudapps.e2e.news

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * System Back from an article returns to the list, like the on-screen arrow.
 *
 * It used to go to the feeds sidebar on a phone (skipping the list, which had to be reopened) and to
 * leave News on a landscape tablet. The arrow uses `PopLatest`; system Back fell into the scaffold's
 * `PopUntilScaffoldValueChange`, and the list and the article are both "detail", so it took both away.
 *
 * It uses "Starred": in the test account all starred items are read, so opening one writes nothing
 * to the server. News has no `testTag`: elements are selected by text and description.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NewsArticleBackE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val SYNC_TIMEOUT = 120_000L

        /** The author · date separator of each row: it only exists in the article list. */
        val LIST = By.textContains(" · ")
        val ARTICLE = By.desc("Next article")
    }

    @After
    fun backToPortrait() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /** The list recomposes while the sync arrives: a node found earlier can go stale. */
    private fun tap(selector: BySelector) {
        try {
            device.findObject(selector)?.click()
        } catch (_: StaleObjectException) {
            waitFor(500)
        }
    }

    /** Opens the first starred item: in the test account all are read, so it writes nothing. */
    private fun openStarredArticle() {
        // In portrait the phone has one pane: that is what the checks below assume. It is forced
        // before launching, in case the device comes rotated from another test.
        device.setOrientationNatural()
        launchAppAuthenticated()
        assertNotNull("The News tile is not visible", device.wait(Until.findObject(By.text("News")), TIMEOUT))
        device.findObject(By.text("News"))?.click()

        // The first sync of a fresh install recomposes the sidebar while it arrives, and a tap on
        // "Starred" can land on another row (it opened a real feed and an unread article, which would
        // have been marked read). Wait for it to finish and check where we are before opening anything.
        assertNotNull("\"Starred\" is not visible", device.wait(Until.findObject(By.text("Starred")), SYNC_TIMEOUT))
        device.wait(Until.gone(By.textStartsWith("Syncing feeds")), SYNC_TIMEOUT)
        tap(By.text("Starred"))
        // After a fresh install the articles are still arriving, and the server can take its time.
        assertTrue("The starred list brought no articles", device.wait(Until.hasObject(LIST), SYNC_TIMEOUT))
        assertTrue(
            "Not on \"Starred\" (phone: the sidebar should be gone); nothing is opened",
            device.hasObject(By.text("Starred")) && !device.hasObject(By.text("QUICK ACCESS"))
        )

        for (attempt in 1..3) {
            tap(LIST)
            if (device.wait(Until.hasObject(ARTICLE), 4_000)) break
        }
        assertTrue("The article did not open", device.hasObject(ARTICLE))
    }

    @Test
    fun systemBackFromAnArticle_returnsToTheList() {
        openStarredArticle()

        device.pressBack()
        // The list alone is not enough: the pane that leaves stays in the tree while the animation
        // lasts. On a phone, being back on the list means seeing it WITHOUT the sidebar. And it has
        // to be polled: with a fixed 1.5 s wait the check fell inside the transition and said no,
        // while the screenshot on the next line already showed the list.
        var returned = false
        val limit = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < limit && !returned) {
            returned = device.hasObject(LIST) && !device.hasObject(By.text("QUICK ACCESS"))
            if (!returned) waitFor(250)
        }
        takeScreenshot("news_back_from_article")

        // It is not checked that the article is gone: its pane stays in the accessibility tree while
        // the exit animation lasts (even with the sidebar already on screen).
        assertTrue(
            "System Back did not return to the article list (it went to the sidebar or out of News)",
            returned
        )
    }

    /**
     * Rotating with an article open does not replace it.
     *
     * In portrait the phone has one pane and in landscape two (914 dp), so rotating crosses into
     * expanded mode and used to trigger the auto-selection of the first unread feed: it took away the
     * open article and the "Starred" filter (on tablet and on phone).
     */
    @Test
    fun rotatingWithAnArticleOpen_isNotReplacedByAutoSelection() {
        openStarredArticle()

        device.setOrientationLeft()
        waitFor(3_000)
        takeScreenshot("news_rotation_with_article")

        assertTrue(
            "On rotation the auto-selection took away the open article",
            device.wait(Until.hasObject(ARTICLE), 5_000)
        )
    }

    /**
     * The pair of the one above: without it, a fix that never auto-selected would pass anyway and in
     * landscape News would open with an empty right pane.
     */
    @Test
    fun inLandscape_enteringWithNothingChosen_autoSelectsAFeed() {
        // Rotate with the app in front: with the launcher in the foreground this emulator reverts the
        // rotation (the test stayed in portrait and proved nothing).
        launchAppAuthenticated()
        assertNotNull("The News tile is not visible", device.wait(Until.findObject(By.text("News")), TIMEOUT))
        device.setOrientationLeft()
        waitFor(2_000)
        device.findObject(By.text("News"))?.click()

        // Without touching anything else: the right pane has to bring an article list.
        val hasList = device.wait(Until.hasObject(By.desc("Mark all as read")), SYNC_TIMEOUT)
        takeScreenshot("news_landscape_autoselection")
        assertTrue("In landscape no feed was auto-selected: the right pane stays empty", hasList)
    }
}
