package com.desarrollodroide.nextcloudapps.e2e.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Settings screen says which **server** and which **user** you are connected with.
 *
 * ## Why it exists
 *
 * On Android the *Account* section used to be **only** the log out button, and the app did not say
 * anywhere which account it was working with. iOS did show it, so it was a parity gap. No other
 * test touched Settings.
 *
 * This test was written to **fail first**: before the fix there was nothing to assert.
 *
 * ## The oracle
 *
 * It is not compared against a fixed text but against the **injected session** ([E2ETestConfig]):
 * what the screen shows has to be the server and the user that were really logged in. A test that
 * only checked "something is written" would pass just the same showing the wrong account, which is
 * the failure that hurts most when someone has several.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SettingsAccountE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 8_000L
        const val HOME_SETTINGS = "home_settings"
        const val ACCOUNT_USER = "set_account_user"
        const val ACCOUNT_SERVER = "set_account_server"
    }

    private fun openSettings() {
        assertNotNull(
            "The settings button is not visible on Home ($HOME_SETTINGS). If no other identifier " +
                "shows up either, suspect testTagsAsResourceId in MainActivity.",
            device.wait(Until.findObject(By.res(HOME_SETTINGS)), TIMEOUT)
        )
        // Looked up again right before the click: between the `wait` and the `click` the top bar
        // can recompose and the UiObject2 goes stale (StaleObjectException).
        device.findObject(By.res(HOME_SETTINGS))?.click()
        device.wait(Until.findObject(By.res(ACCOUNT_USER)), TIMEOUT)
    }

    @Test
    fun settings_showsTheConnectedUser() {
        launchAppAuthenticated()
        openSettings()
        takeScreenshot("settings_account")

        val user = device.wait(Until.findObject(By.res(ACCOUNT_USER)), TIMEOUT)
        assertNotNull("Settings shows no user", user)

        // `displayName` can differ from `username`; either is accepted, but it has to be the one of
        // the session that was injected, not a blank or another account.
        val shown = user!!.text.orEmpty()
        assertTrue(
            "Settings shows '$shown', which does not match the connected user " +
                "'${E2ETestConfig.accountA.username}'",
            shown.contains(E2ETestConfig.accountA.username, ignoreCase = true) ||
                shown.isNotBlank() && E2ETestConfig.accountA.username.contains(shown, true)
        )
    }

    @Test
    fun settings_showsTheConnectedServer() {
        launchAppAuthenticated()
        openSettings()

        val server = device.wait(Until.findObject(By.res(ACCOUNT_SERVER)), TIMEOUT)
        assertNotNull("Settings shows no server", server)

        // The card strips the scheme on purpose (what the user recognises is the host), so it is
        // compared against the host, not the whole URL.
        val host = E2ETestConfig.serverUrl
            .removePrefix("https://")
            .removePrefix("http://")
        val shown = server!!.text.orEmpty()
        assertTrue(
            "Settings shows the server '$shown' and the session is against '$host'",
            shown.contains(host, ignoreCase = true)
        )
    }
}
