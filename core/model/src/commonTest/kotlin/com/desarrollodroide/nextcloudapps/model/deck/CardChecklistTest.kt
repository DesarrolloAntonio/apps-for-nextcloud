package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The "3/5" counter shown on the card, as in the Deck web UI. */
class CardChecklistTest {

    @Test
    fun `counts checked and total`() {
        val progress = checklistProgressOf(
            """
            Things to do:
            - [x] buy bread
            - [ ] call the plumber
            - [X] pay the electricity bill
            """.trimIndent()
        )
        assertEquals(ChecklistProgress(done = 2, total = 3), progress)
    }

    @Test
    fun `no checkboxes returns null and not a zero`() {
        // The negative pair: "not a list" and "a list with 0 done" are drawn differently, so they
        // must not collapse to the same value.
        assertNull(checklistProgressOf("A perfectly ordinary description"))
        assertNull(checklistProgressOf(""))
        assertNull(checklistProgressOf(null))
        assertEquals(ChecklistProgress(0, 2), checklistProgressOf("- [ ] a\n- [ ] b"))
    }

    @Test
    fun `accepts the variants people really write`() {
        val progress = checklistProgressOf(
            """
            * [x] with asterisk
            + [ ] with plus
              - [x] indented
            -  [ ] with two spaces
            """.trimIndent()
        )
        assertEquals(ChecklistProgress(done = 2, total = 4), progress)
    }

    @Test
    fun `a bracket in the middle of a sentence is not a checkbox`() {
        assertNull(checklistProgressOf("Look at the [ ] item of the contract"))
        assertNull(checklistProgressOf("note [x] important"))
    }

    @Test
    fun `isComplete only when all are checked`() {
        assertTrue(checklistProgressOf("- [x] a\n- [x] b")!!.isComplete)
        assertEquals(false, checklistProgressOf("- [x] a\n- [ ] b")!!.isComplete)
    }

    // ── Checkboxes are tappable on iOS too ────────────────────────────────

    @Test
    fun `toggling a checkbox changes only that line`() {
        val text = "Before\n- [ ] one\n- [x] two\nAfter"

        assertEquals("Before\n- [x] one\n- [x] two\nAfter", toggleTaskAt(text, 1))
        assertEquals("Before\n- [ ] one\n- [ ] two\nAfter", toggleTaskAt(text, 2))
    }

    @Test
    fun `toggling keeps the format the user wrote`() {
        // Indentation, bullet and extra spaces are kept: the description is the user's text, not ours.
        assertEquals("   *  [x]  task", toggleTaskAt("   *  [ ]  task", 0))
        assertEquals("+ [ ] task", toggleTaskAt("+ [x] task", 0))
    }

    @Test
    fun `a line that is not a checkbox is left alone`() {
        // The negative pair: without this, `toggleTaskAt` could rewrite any line.
        val text = "just text\n| table | here |"
        assertEquals(text, toggleTaskAt(text, 0))
        assertEquals(text, toggleTaskAt(text, 1))
        assertEquals(text, toggleTaskAt(text, 99), "an out-of-range index must not crash")
    }

    @Test
    fun `a text with Windows line breaks has checkboxes too`() {
        val text = "Before\r\n- [ ] one\r\n- [x] two"

        assertEquals(listOf("one", "two"), checklistLinesOf(text).map { it.label })
        assertEquals("Before\r\n- [x] one\r\n- [x] two", toggleTaskAt(text, 1))
        assertEquals("Before\r\n- [ ] one\r\n- [ ] two", toggleTaskAt(text, 2))
    }

    @Test
    fun `checklistLinesOf gives the real line index`() {
        // The index is what iOS will later pass to `toggleTaskAt`, so it has to be the one of the
        // line inside the whole text, not the one of the checkbox inside the list.
        val lines = checklistLinesOf("title\n\n- [ ] one\ntext\n- [x] two")

        assertEquals(listOf(2, 4), lines.map { it.lineIndex })
        assertEquals(listOf(false, true), lines.map { it.checked })
        assertEquals(listOf("one", "two"), lines.map { it.label })
    }

    @Test
    fun `checklistLinesOf does not see checkboxes where there are none`() {
        assertEquals(emptyList(), checklistLinesOf("a loose [ ] in the sentence"))
        assertEquals(emptyList(), checklistLinesOf(null))
    }
}
