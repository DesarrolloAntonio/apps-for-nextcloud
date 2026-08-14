package com.desarrollodroide.nextcloudapps.e2e.deck

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.desarrollodroide.nextcloudapps.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import java.io.File

/**
 * Base class for E2E tests.
 * Provides common setup/teardown and utility methods.
 */
@RunWith(AndroidJUnit4::class)
abstract class BaseE2ETest {

    protected lateinit var scenario: ActivityScenario<MainActivity>
    protected lateinit var device: UiDevice

    @Before
    open fun setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        // Ensure we start with a clean state
        if (!E2ETestConfig.isConfigured) {
            throw IllegalStateException(
                "E2E test credentials not configured. " +
                "Please create e2e.properties file with E2E_SERVER_URL, E2E_USERNAME, and E2E_APP_PASSWORD"
            )
        }
    }

    @After
    open fun tearDown() {
        // Ensure network is restored after each test
        NetworkHelper.goOnline()

        if (::scenario.isInitialized) {
            scenario.close()
        }
    }

    /**
     * Launches the app with an authenticated session already injected.
     * Use this for tests that don't need to test the login flow.
     *
     * @param account cuál de las cuentas de test. Por defecto la **A** (dueña). Los tests de
     *   carpetas compartidas pasan [E2ETestConfig.accountB] / [E2ETestConfig.accountC], pero como
     *   la app sólo guarda una sesión, un device = una cuenta: ver `docs/testplans/README.md` §6.
     */
    protected fun launchAppAuthenticated(
        account: E2ETestConfig.Account = E2ETestConfig.accountA
    ) {
        AuthHelper.injectAuthenticatedSession(account)
        launchApp()
    }

    /**
     * Launches the app without any session (logged out state).
     * Use this for tests that need to verify the login flow.
     */
    protected fun launchAppLoggedOut() {
        AuthHelper.clearSession()
        launchApp()
    }

    /**
     * Launches the MainActivity.
     */
    protected fun launchApp() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        scenario = ActivityScenario.launch(intent)

        // Wait for the app to fully load
        Thread.sleep(2000)
    }

    /**
     * Waits for a specified duration.
     * Use sparingly - prefer UI-based waiting when possible.
     */
    protected fun waitFor(millis: Long) {
        Thread.sleep(millis)
    }

    /**
     * Takes a screenshot for debugging purposes.
     * Screenshots are saved to /sdcard/Pictures/e2e_tests/
     */
    protected fun takeScreenshot(name: String) {
        val file = File("/sdcard/Pictures/e2e_tests/${name}_${System.currentTimeMillis()}.png")
        file.parentFile?.mkdirs()
        device.takeScreenshot(file)
    }
}
