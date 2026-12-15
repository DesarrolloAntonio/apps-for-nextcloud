package com.desarrollodroide.nextcloudapps.e2e.login

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotating the phone on the **login** screen must not wipe the form.
 *
 * ## Why it exists
 *
 * It was reproduced on the emulator: the server was typed, the phone was rotated, and the field
 * went back to its *placeholder*. The mechanism was three pieces at once:
 *
 * 1. the manifest declares no `configChanges`, so rotating **recreates the Activity**;
 * 2. `LoginViewModel` was registered as `factory`, i.e. a new instance on every request;
 * 3. the screen requested it with `koinInject()` and not `koinViewModel()`, so it **did not hang
 *    from the `ViewModelStore`** and died with the Activity.
 *
 * The whole form lives in the ViewModel (`loginFormState`, `manualLoginState`), so the URL, user,
 * password and "remember me" were lost, and with them the `pollingJob` of a half-done web login.
 * The fix is to register the ViewModel with `viewModel { }` and request it with `koinViewModel()`.
 *
 * ## The oracle
 *
 * The field text is compared **before and after** rotating, not against a constant: what matters is
 * that what the user typed survives. And the rotation is really checked: a
 * `settings put system user_rotation` that does not actually rotate leaves the test green without
 * proving anything, which is exactly how this failure had been slipping through.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LoginRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 8_000L
        const val SERVER = "rot01.example.org"
        const val USER = "qa-rot-user"
        const val EDIT_TEXT = "android.widget.EditText"
    }

    @After
    fun restoreOrientation() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /** The first `EditText` on the screen; on the login it is always the server URL one. */
    private fun serverField(): UiObject2? =
        device.wait(Until.findObject(By.clazz(EDIT_TEXT)), TIMEOUT)

    private fun rotateToLandscape() {
        val before = device.displayWidth
        device.setOrientationLeft()
        device.waitForIdle(TIMEOUT)
        // Without this check the test would be worth little: if the emulator ignores the rotation,
        // everything "survives" because nothing happened. The width must really change.
        assertNotEquals(
            "The screen never rotated (width $before before and after), so the test " +
                "proved nothing",
            before.toLong(),
            device.displayWidth.toLong()
        )
    }

    @Test
    fun login_onRotation_keepsTheServerUrl() {
        launchAppLoggedOut()

        val field = serverField()
        assertNotNull("The server field does not show up on the login", field)
        field!!.text = SERVER
        waitFor(1_000)
        assertEquals("The field never accepted the text", SERVER, serverField()?.text)

        rotateToLandscape()
        takeScreenshot("rot01_login_landscape")

        assertEquals(
            "On rotation the typed URL was lost. LoginViewModel is not surviving " +
                "the Activity being recreated (is it `factory` + `koinInject()` again?)",
            SERVER,
            serverField()?.text
        )
    }

    @Test
    fun login_onRotation_keepsTheCredentialsSheet() {
        launchAppLoggedOut()

        serverField()?.text = SERVER
        waitFor(500)

        val openSheet = device.wait(Until.findObject(By.text("Login with Credentials")), TIMEOUT)
        assertNotNull("The entry to the credentials sheet is not visible", openSheet)
        openSheet!!.click()
        waitFor(1_500)

        // Inside the sheet the first EditText is the user name. The password is not checked: the
        // field masks it and its `text` is dots, so it could not tell "it was kept" from "something
        // else of the same length was filled in".
        val username = device.wait(Until.findObject(By.clazz(EDIT_TEXT)), TIMEOUT)
        assertNotNull("The credentials sheet fields do not show up", username)
        username!!.text = USER
        waitFor(500)

        rotateToLandscape()
        takeScreenshot("rot01_credentials_landscape")

        assertNotNull(
            "On rotation the credentials sheet closed (it lives in `manualLoginState`, " +
                "inside the ViewModel)",
            device.wait(Until.findObject(By.text("Remember username and server")), TIMEOUT)
        )
        assertEquals(
            "On rotation the typed user name was lost",
            USER,
            device.findObject(By.clazz(EDIT_TEXT))?.text
        )
    }
}
