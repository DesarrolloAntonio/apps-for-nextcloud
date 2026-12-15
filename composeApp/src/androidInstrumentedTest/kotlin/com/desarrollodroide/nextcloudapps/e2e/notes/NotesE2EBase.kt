package com.desarrollodroide.nextcloudapps.e2e.notes

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest

/** What the Notes tests share: each one works with its own note, and deletes it. */
abstract class NotesE2EBase : BaseE2ETest() {

    /** From the list: creates a note and goes back to the list. */
    protected fun createNote(title: String, body: String) {
        device.wait(Until.findObject(By.descContains("New note")), TIMEOUT)?.click()
            ?: throw AssertionError("The new note button is not visible")
        device.wait(Until.hasObject(By.desc("Save note")), TIMEOUT)
        device.waitForIdle(1_000)
        device.findObjects(EDIT_TEXT).first().text = title
        device.findObjects(EDIT_TEXT).last().text = body
        device.waitForIdle(500)
        device.findObject(By.desc("Save note"))?.click()
        device.wait(Until.gone(By.desc("Save note")), TIMEOUT)
        device.waitForIdle(1_000)
    }

    /** From the list: opens a note, which shows it in reading mode. */
    protected fun openNote(title: String) {
        device.wait(Until.findObject(By.textContains(title)), TIMEOUT)?.click()
            ?: throw AssertionError("The note \"$title\" is not in the list")
        if (!device.wait(Until.hasObject(By.desc("Edit")), TIMEOUT)) throw AssertionError("The note did not open")
        device.waitForIdle(1_000)
    }

    /** With the note open, with its confirmation. */
    protected fun deleteOpenNote() {
        device.findObject(By.desc("Delete note"))?.click()
        device.waitForIdle(1_000)
        confirmDialog("Delete")
        device.waitForIdle(2_000)
    }

    private companion object {
        const val TIMEOUT = 15_000L
        val EDIT_TEXT = By.clazz("android.widget.EditText")
    }
}
