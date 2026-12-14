package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.UiObject2
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for the **attributes panel** of the card detail.
 *
 * The panel replaced four stacked cards: **an attribute with a value is a row** (assignees, due
 * date, start date, color) and **an empty one is a chip** that opens its editor. Labels are shown
 * in the header, so in the panel they only have a chip.
 *
 * They need the server to seed their column. The `offline_*` test also checks the **offline**
 * branch of the write: `CardRepository` logs «Failed to update card on server, updating locally»
 * and saves locally.
 *
 * Board: `filter_tests`, but each test works in its OWN column `QA_E2E_CardAttributes_<n>`,
 * seeded through the API (see `openSeededColumn`) and deleted in `tearDown`. The cards in «main»,
 * shared by `FilterE2ETest` and `CardDetailE2ETest`, are never touched.
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardAttributesE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardAttributesE2ETest : CardDetailE2EBase() {

    companion object {
        private const val FILTER_BOARD = "filter_tests"

        /** Rows: they only exist when the attribute HAS a value. */
        private const val ROW_ASSIGNEES = "card_attr_assignees"
        private const val ROW_DUE = "card_attr_due"
        private const val ROW_START = "card_attr_start"
        private const val ROW_COLOR = "card_attr_color"

        /** Chips: the empty attribute, or the labels (which are shown above, in the header). */
        private const val CHIP_LABELS = "card_attr_add_labels"
        private const val CHIP_ASSIGNEES = "card_attr_add_assignees"
        private const val CHIP_DUE = "card_attr_add_duedate"
        private const val CHIP_START = "card_attr_add_startdate"
        private const val CHIP_COLOR = "card_attr_add_color"

        private const val COLOR_DIALOG = "card_color_dialog"
        private const val LABELS_DIALOG = "card_labels_dialog"
        private const val ASSIGNEES_DIALOG = "card_assignees_dialog"

        /** Green from the Deck palette. */
        private const val SWATCH_GREEN = "card_color_swatch_31CC7C"
        private const val SWATCH_NONE = "card_color_swatch_none"

        /** Cards in the test's own column (seeded through the API in each test). */
        private const val SIMPLE = "Attr Simple"
        private const val BUG = "Attr Bug"
        private const val ASSIGNED = "Attr Assigned"
        private const val WITH_DUE = "Attr With Due"
        private const val ARCHIVED = "Attr Archived"
    }

    /**
     * Creates the test's own column `QA_E2E_CardAttributes_<n>` in `filter_tests` and seeds it
     * through the API with what the tests need: one card with nothing, one with «Bug», one assigned,
     * one with a due date and one archived. Then it opens the board with that column in view.
     *
     * Using the cards of the «main» column, shared with `FilterE2ETest` and `CardDetailE2ETest`,
     * would be fragile: if the color test failed before clearing the color, «Active Simple» would
     * stay green and `panel_emptyIsAChipNotARow` would fail on the next run. The column is deleted
     * in `tearDown` with everything in it.
     */
    private fun openSeededColumn() {
        val col = createOwnColumns(FILTER_BOARD).first()
        val b = col.boardId
        val s = col.id
        DeckTestApi.createCard(b, s, SIMPLE, order = 0)
        DeckTestApi.createCard(b, s, BUG, order = 1).also {
            DeckTestApi.assignLabel(b, s, it, DeckTestApi.labelId(b, "Bug"))
        }
        DeckTestApi.createCard(b, s, ASSIGNED, order = 2).also {
            DeckTestApi.assignUser(b, s, it, E2ETestConfig.username)
        }
        DeckTestApi.createCard(b, s, WITH_DUE, order = 3, duedate = "2026-02-11T10:34:22+00:00")
        DeckTestApi.createCard(b, s, ARCHIVED, order = 4).also { DeckTestApi.archive(b, s, it) }

        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        requireColumnShown()
    }

    /** Taps a row or a chip of the panel by its tag. */
    private fun openAttribute(tag: String) {
        val target = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            ?: throw AssertionError(
                "$tag is not visible in the panel. If NO id shows up at all, suspect " +
                    "testTagsAsResourceId in MainActivity."
            )
        target.click()
        waitFor(1200)
    }

    /** Clears the color of the open card, to leave it as it was. */
    private fun clearColor() {
        openAttribute(ROW_COLOR)
        device.wait(Until.findObject(By.res(SWATCH_NONE)), TIMEOUT)?.click()
        waitFor(2500)
    }

    // ==================== STRUCTURE ====================

    /**
     * A card with nothing has **no rows at all**: it has five chips.
     *
     * This is the shape test. Empty attributes used to be five rows (44dp icon, small-caps title and
     * a grey «Nobody» / «No due date» / «None»): half a screen to say the card is empty. If someone
     * brings the empty rows back, this fails.
     */
    @Test
    fun panel_emptyIsAChipNotARow() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        listOf(CHIP_LABELS, CHIP_ASSIGNEES, CHIP_DUE, CHIP_START, CHIP_COLOR).forEach { tag ->
            assertNotNull(
                "The chip $tag should be visible in the attributes panel",
                device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            )
        }

        listOf(ROW_ASSIGNEES, ROW_DUE, ROW_START, ROW_COLOR).forEach { tag ->
            assertNull(
                "With no value, $tag should not take a whole row",
                device.findObject(By.res(tag))
            )
        }

        closeCardDetail()
    }

    /**
     * There is no filler text explaining the empty state either: the chip says it with its own name.
     */
    @Test
    fun panel_noEmptyStateTexts() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        listOf("Nobody", "No due date", "No start date").forEach { text ->
            assertNull("«$text» should not be drawn any more", device.findObject(By.text(text)))
        }

        closeCardDetail()
    }

    /**
     * **The palette is NOT on the page.** Eleven always-visible circles for something tapped once in
     * the life of a card wasted half the space. If someone puts them back on the tab, this test
     * says so.
     */
    @Test
    fun panel_colorPaletteDoesNotTakeUpThePage() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        assertNull(
            "The color palette must not be laid out on the tab: it belongs in its dialog",
            device.findObject(By.res(SWATCH_GREEN))
        )

        closeCardDetail()
    }

    // ==================== DIALOG EDITORS ====================

    /**
     * The color is chosen in a dialog, **goes from chip to row** and can be removed.
     *
     * It writes, so it **leaves the card as it was**. Without a server the write falls into the
     * local branch of `CardRepository`, which is exactly what is checked here.
     */
    @Test
    fun color_isChosenInDialogShowsInRowAndCanBeCleared() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        try {
            openAttribute(CHIP_COLOR)
            assertNotNull(
                "The color dialog should open",
                device.wait(Until.findObject(By.res(COLOR_DIALOG)), TIMEOUT)
            )

            device.findObject(By.res(SWATCH_GREEN))?.click()
                ?: throw AssertionError("The palette green is not visible ($SWATCH_GREEN)")

            assertTrue(
                "The color row should say 'Green' (the name, not the hex)",
                waitForText("Green", timeoutMs = 60_000)
            )
            assertNotNull(
                "With a color set, color stops being a chip and becomes a row",
                device.findObject(By.res(ROW_COLOR))
            )
        } finally {
            clearColor()
        }

        // Allow for a full round trip: with a network, clearing the color waits for the PUT response
        // (about eight seconds against the server), so a 10 s timeout was too tight.
        assertNotNull(
            "Once cleared it is a chip again",
            device.wait(Until.findObject(By.res(CHIP_COLOR)), 30_000)
        )
        closeCardDetail()
    }

    /**
     * The labels dialog lists the board's labels. It **changes nothing**: it only looks.
     *
     * Labels are shown in the header, so in the panel they are a chip even when the card has some
     * («Active Bug» does): the chip is the editor, not the empty placeholder.
     */
    @Test
    fun labels_dialogListsTheBoardLabels() {
        openSeededColumn()
        openCardDetail(BUG)

        openAttribute(CHIP_LABELS)
        assertNotNull(
            "The labels dialog should open",
            device.wait(Until.findObject(By.res(LABELS_DIALOG)), TIMEOUT)
        )
        assertNotNull(
            "The dialog should list the board label 'Bug'",
            device.wait(Until.findObject(By.text("Bug")), TIMEOUT)
        )

        device.wait(Until.findObject(By.text("Done")), TIMEOUT)?.click()
        waitFor(800)
        closeCardDetail()
    }

    /** The assignees dialog opens from its chip. It changes nothing. */
    @Test
    fun assignees_dialogOpensFromTheChip() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        openAttribute(CHIP_ASSIGNEES)
        assertNotNull(
            "The assignees dialog should open",
            device.wait(Until.findObject(By.res(ASSIGNEES_DIALOG)), TIMEOUT)
        )

        device.wait(Until.findObject(By.text("Done")), TIMEOUT)?.click()
        waitFor(800)
        closeCardDetail()
    }

    /**
     * A card with an assignee **does** have a row, with the name inside.
     */
    @Test
    fun assignees_withValueIsARow() {
        openSeededColumn()
        openCardDetail(ASSIGNED)

        assertNotNull(
            "With someone assigned, «Assigned to» should be a row of the panel",
            device.wait(Until.findObject(By.res(ROW_ASSIGNEES)), TIMEOUT)
        )
        assertNull(
            "...and no longer a chip",
            device.findObject(By.res(CHIP_ASSIGNEES))
        )

        closeCardDetail()
    }

    /**
     * The due date row shows the date, and tapping it opens the calendar with **Clear**, which is
     * where the old section's X to remove the date went.
     */
    @Test
    fun dueDate_showsTheDateAndOpensThePickerWithClear() {
        openSeededColumn()
        openCardDetail(WITH_DUE)

        assertTrue(
            "The DUE row should show the date (2026)",
            findTextContainsWithScroll("2026")
        )

        openAttribute(ROW_DUE)
        assertNotNull(
            "The date picker should offer 'Next'",
            device.wait(Until.findObject(By.text("Next")), TIMEOUT)
        )
        assertNotNull(
            "With a date set, the picker must offer 'Clear' to remove it",
            device.findObject(By.text("Clear"))
        )

        device.findObject(By.text("Cancel"))?.click()
        waitFor(800)
        closeCardDetail()
    }

    /**
     * An archived card can be read but not edited: no pencils and **no chips** (a chip invites you
     * to fill in something that cannot be filled in here).
     *
     * Archived cards are not stored in the Room cache (they are requested separately with «Show
     * archived cards»), so this one needs a network as well as the seeding.
     */
    @Test
    fun archived_hasNoPencilsOrChips() {
        openSeededColumn()

        // Archived cards are only requested with «Show archived cards» on. It is switched on here and
        // off again at the end, because the preference is global and would change what the other
        // tests see.
        var switchedOnHere = false
        var archived: UiObject2? = findInColumnNow(By.text(ARCHIVED))
        if (archived == null) {
            device.wait(Until.findObject(By.desc("View options")), TIMEOUT)?.click()
            device.wait(Until.findObject(By.text("Show archived cards")), TIMEOUT)?.click()
            switchedOnHere = true
            waitFor(1500)
            if (device.hasObject(By.text("Show archived cards"))) device.pressBack()
            archived = device.wait(Until.findObject(By.text(ARCHIVED)), 20_000)
                ?: findInColumnScrolling(By.text(ARCHIVED))
        }

        try {
            // The test seeds the card itself: if it does not show up with «Show archived cards», that
            // is a failure, not «no data».
            assertNotNull("«$ARCHIVED» does not show up with «Show archived cards» on", archived)
            checkArchivedHasNoPencilsOrChips()
        } finally {
            if (switchedOnHere) {
                // We are on the board (`checkArchived…` closes the detail): switch it off again.
                device.wait(Until.findObject(By.desc("View options")), TIMEOUT)?.click()
                device.wait(Until.findObject(By.text("Show archived cards")), TIMEOUT)?.click()
                waitFor(800)
                if (device.hasObject(By.text("Show archived cards"))) device.pressBack()
            }
        }
    }

    private fun checkArchivedHasNoPencilsOrChips() {
        openCardDetail(ARCHIVED)

        assertNull(
            "An archived card should not offer editing the color",
            device.findObject(By.desc("Edit Color"))
        )
        listOf(CHIP_LABELS, CHIP_ASSIGNEES, CHIP_DUE, CHIP_START, CHIP_COLOR).forEach { tag ->
            assertNull("An archived card should not offer the chip $tag", device.findObject(By.res(tag)))
        }

        closeCardDetail()
    }

    // ==================== OFFLINE ====================

    /**
     * **Offline, the color is still saved and is still there when the card is reopened.**
     *
     * `CardRepository` tries the PUT, fails and writes to the local database. What is checked here
     * is that the screen reads from that database and not from the server, so closing and
     * reopening the card shows the color set while offline.
     */
    @Test
    fun offline_colorIsSavedLocallyAndSurvivesReopening() {
        openSeededColumn()

        NetworkHelper.withOfflineMode {
            openCardDetail(SIMPLE)
            try {
                openAttribute(CHIP_COLOR)
                device.findObject(By.res(SWATCH_GREEN))?.click()
                    ?: throw AssertionError("The palette green is not visible ($SWATCH_GREEN)")
                // Offline, give the PUT time to give up before closing, or the screen is closed
                // with the write half done.
                assertTrue(
                    "The color should be applied even without a network",
                    waitForText("Green", timeoutMs = 60_000)
                )

                closeCardDetail()
                openCardDetail(SIMPLE)

                assertTrue(
                    "Offline, the color should still be set when the card is reopened",
                    waitForText("Green", timeoutMs = 60_000)
                )
            } finally {
                clearColor()
                closeCardDetail()
            }
        }
    }
}
