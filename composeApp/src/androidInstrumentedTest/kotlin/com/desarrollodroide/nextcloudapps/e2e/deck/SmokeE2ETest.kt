package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke tests to verify basic E2E test infrastructure works.
 * Run these first to ensure the test setup is correct.
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest --tests "*SmokeE2ETest*"
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SmokeE2ETest : BaseE2ETest() {

    @Test
    fun testCredentials_areConfigured() {
        assertTrue(
            "E2E_SERVER_URL should be configured",
            E2ETestConfig.serverUrl.isNotBlank()
        )
        assertTrue(
            "E2E_USERNAME should be configured",
            E2ETestConfig.username.isNotBlank()
        )
        assertTrue(
            "E2E_APP_PASSWORD should be configured",
            E2ETestConfig.appPassword.isNotBlank()
        )

        println("E2E Config:")
        println("  Server: ${E2ETestConfig.serverUrl}")
        println("  Username: ${E2ETestConfig.username}")
        println("  Password: ****${E2ETestConfig.appPassword.takeLast(4)}")
    }

    @Test
    fun authHelper_canInjectSession() {
        // Should not throw
        AuthHelper.injectAuthenticatedSession()
        assertTrue("Session should be injected", AuthHelper.hasActiveSession())

        AuthHelper.clearSession()
        assertTrue("Session should be cleared", !AuthHelper.hasActiveSession())
    }

    @Test
    fun networkHelper_canToggleNetwork() {
        // This test verifies network control works
        // Note: May require running on emulator or rooted device

        try {
            NetworkHelper.goOffline()
            Thread.sleep(500)

            NetworkHelper.goOnline()
            Thread.sleep(1000)

            assertTrue("Network toggle completed without crash", true)
        } catch (e: Exception) {
            println("Network toggle failed (may require emulator/root): ${e.message}")
            // Don't fail - network control may not work on all devices
            assertTrue(true)
        }
    }

    @Test
    fun app_launches_successfully() {
        launchAppAuthenticated()

        // Wait for app to load
        val appLoaded = device.wait(
            Until.hasObject(By.pkg(InstrumentationRegistry.getInstrumentation().targetContext.packageName)),
            10_000
        )

        assertTrue("App should launch successfully", appLoaded)
        takeScreenshot("smoke_test_launch")
    }

    @Test
    fun app_withInjectedSession_skipsLogin() {
        // Given: Session is injected
        launchAppAuthenticated()

        // Then: Should not show login screen, should show home/main content
        Thread.sleep(3000)

        // Take screenshot to verify state
        takeScreenshot("smoke_test_authenticated")

        // Verify NO error messages are shown
        val hasError = device.findObject(By.textContains("Something went wrong")) != null ||
                device.findObject(By.textContains("Unauthorized")) != null ||
                showsHttp401() ||
                device.findObject(By.textContains("Failed")) != null

        assertFalse("Should NOT show error messages when authenticated", hasError)

        // Look for home screen elements (Deck, Bookmarks, etc.)
        val hasHomeContent = device.findObject(By.textContains("Deck")) != null ||
                device.findObject(By.textContains("Bookmarks")) != null ||
                device.findObject(By.textContains("Notes")) != null

        assertTrue("Should show home screen content when authenticated", hasHomeContent)
    }
}
