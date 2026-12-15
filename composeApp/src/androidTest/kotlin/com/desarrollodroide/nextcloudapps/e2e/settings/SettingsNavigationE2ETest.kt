package com.desarrollodroide.nextcloudapps.e2e.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Two quick taps on the ← of Settings used to leave the app **blank**.
 *
 * The second tap arrived before the screen was gone, so two `popBackStack()` calls ran: the first
 * removed Settings and the second removed **Home**, and the `NavHost` was left with nothing to draw.
 * There was no way back: only Back, which closes the app.
 *
 * The test was written to **fail first**: with the old code, after the double tap there is no tile.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SettingsNavigationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 8_000L
    }

    @Test
    fun doubleTapOnBack_returnsToHome_andDoesNotLeaveTheScreenBlank() {
        launchAppAuthenticated()

        openSettings()

        val back = device.wait(Until.findObject(By.desc("Back")), TIMEOUT)
        assertNotNull("The ← of Settings is not visible", back)
        // Both taps, without waiting in between: that is exactly the race that broke navigation.
        val (x, y) = back.visibleCenter.let { it.x to it.y }
        device.click(x, y)
        device.click(x, y)
        device.waitForIdle(2_000)

        assertNotNull(
            "After the double ← the app has no screen: there are no Home tiles",
            device.wait(Until.findObject(By.res("home_tile_deck")), TIMEOUT)
        )
    }

    @Test
    fun appTheme_goesBackToSettings_andThenToHome() {
        launchAppAuthenticated()
        openSettings()

        device.findObject(By.text("App Theme")).click()
        assertTrue(
            "App Theme did not open",
            device.wait(Until.gone(By.text("Customize your experience")), TIMEOUT)
        )

        device.wait(Until.findObject(By.desc("Back")), TIMEOUT).click()
        assertNotNull(
            "The ← of App Theme does not go back to Settings",
            device.wait(Until.findObject(By.text("Customize your experience")), TIMEOUT)
        )

        device.wait(Until.findObject(By.desc("Back")), TIMEOUT).click()
        assertNotNull(
            "The ← of Settings does not go back to Home",
            device.wait(Until.findObject(By.res("home_tile_deck")), TIMEOUT)
        )
    }

    private fun openSettings() {
        val settings = device.wait(Until.findObject(By.res("home_settings")), TIMEOUT)
        assertNotNull("The settings button is not visible on Home", settings)
        settings.click()
        assertNotNull(
            "Settings did not open",
            device.wait(Until.findObject(By.text("Customize your experience")), TIMEOUT)
        )
    }
}
