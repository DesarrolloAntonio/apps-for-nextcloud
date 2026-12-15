package com.desarrollodroide.nextcloudapps.e2e.notes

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
 * The full walk through the Notes editor: create, save, reopen, edit and delete.
 *
 * ⚠️ **What this test does NOT prove: fast typing.** Typing quickly used to lose and reorder
 * letters ("FAST0123456789" ended up as something like "FAT034679…1S"), and that reached the
 * server. It was found by hand on the emulator and fixed by making the field win while it has
 * focus. But **it could not be reproduced from instrumentation**: with the fix reverted, neither
 * `UiObject2.text = …` (sets the text at once), nor a burst of `input text`, nor a burst right when
 * the autosave fires makes it fail. So this test stays as coverage of the walk, not as a net for
 * that failure: a test that documents a bug and passes anyway is a test that lies.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NotesEditorE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val BURST = "FAST0123456789"
    }

    @Test
    fun createEditAndDeleteANote() {
        launchAppAuthenticated()

        device.wait(Until.findObject(By.res("home_tile_notes")), TIMEOUT)?.click()
            ?: throw AssertionError("The Notes tile is not visible on Home")
        device.wait(Until.hasObject(By.textContains("Search notes")), TIMEOUT)

        // Our own note, so as not to touch the user's ones or the QA_ fixtures.
        val title = "TYPE_${System.currentTimeMillis() % 1_000_000}"
        device.wait(Until.findObject(By.descContains("New note")), TIMEOUT)?.click()
            ?: throw AssertionError("The new note button is not visible")
        device.waitForIdle(1_000)
        device.wait(Until.findObjects(By.clazz("android.widget.EditText")), TIMEOUT)
        device.findObjects(By.clazz("android.widget.EditText")).first().text = title
        device.findObjects(By.clazz("android.widget.EditText")).last().text = "base"
        device.waitForIdle(500)
        device.findObject(By.desc("Save note"))?.click()
        device.waitForIdle(2_000)

        // And it is reopened: the failure needs an EXISTING note, with its Room row emitting while
        // typing. On a new note the editor is not bound to any yet.
        device.wait(Until.findObject(By.textContains(title)), TIMEOUT)?.click()
            ?: throw AssertionError("The note \"$title\" is not in the list")
        device.waitForIdle(1_500)
        device.wait(Until.findObject(By.desc("Edit")), TIMEOUT)?.click()
        device.waitForIdle(1_000)

        val body = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), TIMEOUT)?.last()
        assertNotNull("The editor has no body field", body)
        body!!.click()
        device.waitForIdle(500)
        // `UiObject2.text = …` sets the text at once (ACTION_SET_TEXT) and does NOT reproduce the
        // failure: a burst of key presses is needed, which is what `input text` sends.
        device.executeShellCommand("input keyevent KEYCODE_MOVE_END")
        // First burst, wait for the autosave to fire (2 s) and, RIGHT then, the second one: the
        // failure needs a ViewModel state to arrive while typing.
        device.executeShellCommand("input text FIRST")
        Thread.sleep(2_300)
        device.executeShellCommand("input text $BURST")
        device.waitForIdle(2_000)

        val typed = device.findObjects(By.clazz("android.widget.EditText")).last().text.orEmpty()
        try {
            assertTrue(
                "What was typed is not in the editor: \"$typed\" should contain \"$BURST\"",
                typed.contains(BURST)
            )
        } finally {
            // Cleanup: delete the newly created note, with its confirmation.
            device.findObject(By.desc("Delete note"))?.click()
            device.waitForIdle(1_000)
            confirmDialog("Delete")
            device.waitForIdle(2_000)
        }
    }
}
