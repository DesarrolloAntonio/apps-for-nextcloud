package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The entry to Deck: it opens with the boards and survives the network coming and going. What is done offline is in
 * `BoardOfflineE2ETest`, `CardOfflineE2ETest` and the stack ones.
 *
 * Prerequisites:
 * - e2e.properties configured with valid Nextcloud credentials
 * - At least one board exists in the test account
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DeckE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT_LONG = 10_000L
        private const val TIMEOUT_SHORT = 5_000L
    }

    // ==================== ONLINE TESTS ====================

    @Test
    fun appLaunches_withAuthenticatedSession_showsBoardList() {
        // Given: An authenticated session
        launchAppAuthenticated()

        // When: The app loads
        waitFor(3000)

        // Then: We should see the home screen or boards
        // Using UiAutomator for more flexible text matching
        val deckFound = device.wait(
            Until.hasObject(By.textContains("Deck")),
            TIMEOUT_LONG
        )

        assert(deckFound) { "Deck option should be visible on home screen" }
    }

    @Test
    fun navigateToDeck_showsBoardList() {
        // Given: App is launched and authenticated
        launchAppAuthenticated()
        waitFor(2000)

        // When: Navigate to Deck
        device.findObject(By.textContains("Deck"))?.click()
        waitFor(3000)

        // Take screenshot for debugging
        takeScreenshot("deck_board_list")

        // Then: Should NOT show error messages
        val hasError = device.findObject(By.textContains("Something went wrong")) != null ||
                device.findObject(By.textContains("Unauthorized")) != null ||
                showsHttp401() ||
                device.findObject(By.textContains("Failed to fetch")) != null

        assert(!hasError) { "Should NOT show error messages - check authentication" }

        // Should show boards or empty state (not error)
        val hasBoard = device.findObject(By.textContains("board")) != null ||
                device.findObject(By.textContains("Board")) != null ||
                device.findObject(By.textContains("No boards")) != null ||
                device.findObject(By.textContains("Create")) != null

        assert(hasBoard) { "Should show board list or empty state" }
    }

    // ==================== STRESS TESTS ====================

    @Test
    fun networkToggle_multipleOfflineOnlineCycles_appRemainsStable() {
        // Given: App is running
        launchAppAuthenticated()
        waitFor(2000)

        device.findObject(By.textContains("Deck"))?.click()
        waitFor(2000)

        // When: Toggle network multiple times
        repeat(3) { cycle ->
            NetworkHelper.goOffline()
            waitFor(500)
            takeScreenshot("cycle_${cycle}_offline")

            NetworkHelper.goOnline()
            waitFor(2000)
            takeScreenshot("cycle_${cycle}_online")
        }

        // Then: App should still be responsive
        val appResponsive = device.findObject(By.textContains("Deck")) != null ||
                device.findObject(By.textContains("board")) != null

        assert(appResponsive) { "App should remain responsive after network toggles" }
    }
}
