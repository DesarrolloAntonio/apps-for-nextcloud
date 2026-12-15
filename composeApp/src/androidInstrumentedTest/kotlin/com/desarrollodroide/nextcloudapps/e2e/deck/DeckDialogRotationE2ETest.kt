package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotating the screen with a Deck dialog open.
 *
 * Rotating recreates the Activity (the manifest does not declare `configChanges`). On a tablet
 * the «Add card» dialog used to close and the typed title was lost. It is the same hole as in
 * Bookmarks: the switches and text fields lived in a plain `remember`.
 *
 * It saves nothing: the test cancels the dialog. It only reads the suites' `stack_tests` board.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DeckDialogRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val ROTATION_SETTLE = 3_000L
        const val TEST_BOARD = "stack_tests"
        const val TYPED = "E2E_RotateList"
    }

    @Before
    fun openTheBoard() {
        launchAppAuthenticated()
        dismissCompatDialog()
        device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)?.click()
        waitFor(3_000)
        val board = findBoardScrolling(TEST_BOARD)
            ?: throw AssertionError("Board $TEST_BOARD not found")
        board.click()
        waitFor(3_000)
    }

    @After
    fun backToPortrait() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    @Test
    fun rotatingWithTheStackDialogOpenKeepsWhatWasTyped() {
        val button = device.wait(Until.findObject(By.res("board_action_add_stack")), TIMEOUT)
            ?: device.findObject(By.desc("Add stack"))
            ?: throw AssertionError("The add stack button was not found")
        button.click()
        waitFor(1_000)

        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), TIMEOUT)
            ?: throw AssertionError("The stack field was not found")
        field.text = TYPED
        waitFor(500)
        assertEquals("The field did not take what was typed", TYPED, field.text)

        // Check that the screen REALLY rotated. Without this, a `setOrientation*` that does not
        // take effect leaves the test green with and without the fix (the first version of this
        // test passed just the same with a plain `remember`).
        val before = device.displayRotation
        device.setOrientationLeft()
        waitFor(ROTATION_SETTLE)
        assertNotEquals("The screen never rotated", before, device.displayRotation)

        val fieldAfterRotating = device.findObject(By.clazz("android.widget.EditText"))
        assertNotNull("The dialog closed on rotation", fieldAfterRotating)
        assertEquals("What was typed was lost on rotation", TYPED, fieldAfterRotating.text)

        device.findObject(By.text("Cancel"))?.click()
        waitFor(500)
    }
}
