package com.desarrollodroide.nextcloudapps.e2e.login

import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import android.view.KeyEvent
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Dragging inside the web login page must not close the sheet.
 *
 * ## Why it exists
 *
 * The Login Flow v2 sheet is a `ModalBottomSheet` with a `WebView` inside. With the sheet gestures
 * active, the sheet kept the vertical drag: the server page barely scrolled (in landscape "Log in"
 * was out of reach) and **dragging down closed the sheet and cancelled the login** halfway.
 *
 * ## The oracle
 *
 * The "Login to Nextcloud" title is still on screen after dragging down through the middle of the
 * page. Before that it checks that the sheet did open: otherwise the test would pass without having
 * dragged anything.
 *
 * It reproduces **the failing state**: in landscape and with the page already scrolled down (with
 * the keyboard, which was the only thing that moved it). In portrait and with the page at the top,
 * the broken sheet did NOT close and the test came out green anyway: checked by breaking the fix.
 *
 * It needs the server from `e2e.properties` to be reachable from the device (it is the real login
 * page).
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LoginWebSheetE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 15_000L
        const val SHEET_TITLE = "Login to Nextcloud"
    }

    @After
    fun restoreOrientation() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    @Test
    fun loginWeb_draggingDownOnThePage_doesNotCloseTheSheet() {
        assumeTrue("No server in e2e.properties", E2ETestConfig.serverUrl.isNotBlank())
        launchAppLoggedOut()

        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), TIMEOUT)
        assertNotNull("The server field does not show up on the login", field)
        field!!.text = E2ETestConfig.serverUrl
        // The inline validation has to accept the server before Connect is enabled. The label is
        // like "Nextcloud 34.0.4"; note that "Nextcloud Apps" (the title) also starts with
        // "Nextcloud ". The system 16 KB warning can show up ON TOP a few seconds after installing,
        // and then UiAutomator does not see the label even though the app has already validated
        // (validated in 1.5 s according to the log and the test waiting in vain). It is dismissed
        // on every turn.
        val serverVersion = By.text(Pattern.compile("Nextcloud \\d+(\\.\\d+)*"))
        val validated = (1..12).any {
            dismissCompatDialog()
            device.wait(Until.hasObject(serverVersion), 3_000)
        }
        assertTrue("The login never validated the server ${E2ETestConfig.serverUrl}", validated)
        // Hide the keyboard without Back: if the keyboard was not there, Back would leave the app and
        // the test would fail for another reason.
        scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime())
        }
        waitFor(1_000)
        device.wait(Until.findObject(By.text("Connect")), TIMEOUT)!!.click()

        assertTrue(
            "The web login sheet never opened, so nothing was dragged",
            device.wait(Until.hasObject(By.text(SHEET_TITLE)), TIMEOUT)
        )
        waitFor(4_000) // let the page load

        val widthBefore = device.displayWidth
        device.setOrientationLeft()
        device.waitForIdle(TIMEOUT)
        assertNotEquals("The screen never rotated", widthBefore.toLong(), device.displayWidth.toLong())
        assertTrue("The sheet closed on rotation", device.wait(Until.hasObject(By.text(SHEET_TITLE)), TIMEOUT))
        waitFor(4_000) // the WebView reloads when the Activity is recreated
        dismissCompatDialog()

        // Page down with the keyboard, as when it was measured: that way the downward drag is a
        // "back to top" of the page, and it is the sheet that must not keep it.
        repeat(6) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_DOWN) }
        device.pressKeyCode(KeyEvent.KEYCODE_PAGE_DOWN)
        waitFor(1_500)

        // `input swipe` and not `UiDevice.swipe`: with the latter the broken sheet did not close,
        // with the former it did, like a finger.
        val x = device.displayWidth / 2
        device.executeShellCommand(
            "input swipe $x ${device.displayHeight * 40 / 100} $x ${device.displayHeight * 95 / 100} 600"
        )
        waitFor(2_000)
        takeScreenshot("web_login_after_drag")

        assertTrue(
            "Dragging down inside the page closed the web login sheet " +
                "(does it have `sheetGesturesEnabled` again?)",
            device.hasObject(By.text(SHEET_TITLE))
        )
    }
}
