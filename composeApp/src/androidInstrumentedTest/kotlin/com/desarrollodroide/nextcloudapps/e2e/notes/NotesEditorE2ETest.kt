package com.desarrollodroide.nextcloudapps.e2e.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The full walk through the Notes editor: create, save, reopen, edit and delete.
 *
 * ⚠️ **What this test does NOT prove: fast typing.** The editor field has to win over the ViewModel state while
 * it has focus, or typing quickly loses and reorders letters. Instrumentation does not reproduce that failure:
 * neither `UiObject2.text = …` (sets the text at once), nor a burst of `input text`, nor a burst right when the
 * autosave fires. So it covers the walk; that failure has to be checked by hand.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NotesEditorE2ETest : NotesE2EBase() {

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
        val title = "QA_E2E_type_${System.currentTimeMillis() % 1_000_000}"
        createNote(title, body = "base")

        // And it is reopened: an EXISTING note has its Room row emitting while typing. On a new note the editor
        // is not bound to any yet.
        openNote(title)
        device.wait(Until.findObject(By.desc("Edit")), TIMEOUT)?.click()
        device.waitForIdle(1_000)

        val body = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), TIMEOUT)?.last()
        assertNotNull("The editor has no body field", body)
        body!!.click()
        device.waitForIdle(500)
        // `UiObject2.text = …` sets the text at once (ACTION_SET_TEXT); `input text` sends key presses, like a
        // person typing.
        device.executeShellCommand("input keyevent KEYCODE_MOVE_END")
        // First burst, wait for the autosave to fire (2 s) and, RIGHT then, the second one: that way a
        // ViewModel state arrives while typing.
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
            deleteOpenNote()
        }
    }

    /** Read, a task has its style like the rest of the note, and not the marks it is written with. */
    @Test
    fun aTaskIsReadWithItsStyle() {
        launchAppAuthenticated()
        device.wait(Until.findObject(By.res("home_tile_notes")), TIMEOUT)?.click()
            ?: throw AssertionError("The Notes tile is not visible on Home")
        device.wait(Until.hasObject(By.textContains("Search notes")), TIMEOUT)

        val title = "QA_E2E_task_${System.currentTimeMillis() % 1_000_000}"
        createNote(title, body = "- [ ] Book **the tower** for \$5")
        openNote(title)
        try {
            assertNotNull("The task is not read", device.wait(Until.findObject(By.text("Book the tower for \$5")), TIMEOUT))
        } finally {
            deleteOpenNote()
        }
    }
}
