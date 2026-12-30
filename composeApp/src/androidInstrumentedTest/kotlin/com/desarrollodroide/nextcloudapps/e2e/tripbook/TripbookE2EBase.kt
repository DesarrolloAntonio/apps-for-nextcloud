package com.desarrollodroide.nextcloudapps.e2e.tripbook

import android.app.ActivityManager
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import com.desarrollodroide.nextcloudapps.e2e.deck.AuthHelper
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import java.util.regex.Pattern

/** Tripbook against a real server. Everything is made by each test, and deleted at the end. */
abstract class TripbookE2EBase : BaseE2ETest() {

    override fun setUp() {
        super.setUp()
        AuthHelper.injectAuthenticatedSession()
        TripbookFixture.clean()
    }

    override fun tearDown() {
        super.tearDown()
        // The demo data stays where it was asked for.
        if (argument("tripbook_seed") == null) runCatching { TripbookFixture.clean() }
    }

    protected fun argument(name: String): String? = InstrumentationRegistry.getArguments().getString(name)

    protected fun find(tag: String): UiObject2 =
        waitFresh(By.res(tag), TIMEOUT)
            ?: throw AssertionError("There is no $tag on screen, but ${tagsOnScreen()}")

    private fun tagsOnScreen(): List<String> =
        device.findObjects(By.res(Pattern.compile(".*"))).mapNotNull { runCatching { it.resourceName }.getOrNull() }

    protected fun findText(text: String): UiObject2 =
        waitFresh(By.textContains(text), TIMEOUT) ?: throw AssertionError("It does not say $text")

    protected fun isGone(what: BySelector): Boolean {
        val limit = System.currentTimeMillis() + TIMEOUT
        clearA11yCache()
        while (device.hasObject(what)) {
            if (System.currentTimeMillis() > limit) return false
            waitFor(500)
            clearA11yCache()
        }
        return true
    }

    protected fun openTripbook() {
        launchApp()
        find("home_tile_tripbook").click()
        find("tb_new_place")
        // Until the screen has finished coming in: the app does not open anything from one that is still on its way.
        waitFor(1_000)
    }

    /** The way it was left. Launching it again starts from the home screen. */
    protected fun comeBackToTheApp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSystemService(ActivityManager::class.java).appTasks.first().moveToFront()
    }

    protected fun openPlace(placeId: String) {
        openTripbook()
        find("tb_place_$placeId").click()
        find("tb_place_detail")
        waitFor(1_000)
    }

    protected fun openTrip(tripId: String) {
        openTripbook()
        find("tb_tab_trips").click()
        find("tb_trip_$tripId").click()
        find("tb_trip")
    }

    protected fun waitFor(what: String, timeout: Long = TIMEOUT, condition: () -> Boolean) {
        val limit = System.currentTimeMillis() + timeout
        // What it looks at on screen may be a copy from before the last change.
        clearA11yCache()
        while (!condition()) {
            if (System.currentTimeMillis() > limit) {
                takeScreenshot("tripbook_did_not_happen")
                throw AssertionError("It did not happen: $what")
            }
            Thread.sleep(500)
            clearA11yCache()
        }
    }

    protected companion object {
        /** Only a test that fails waits for all of it, and a busy computer makes the emulator very slow. */
        const val TIMEOUT = 45_000L
    }
}
