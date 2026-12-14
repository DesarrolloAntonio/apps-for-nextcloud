package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The two-line summary shown on each row of the list.
 *
 * It lives in `androidUnitTest` and not in `commonTest` because `stripMarkdown` is in `androidMain`: iOS
 * has its own copy in Swift (`NoteContentUtils.preview`). If you touch one, touch the other.
 */
class StripMarkdownTest {

    @Test
    fun `an underscore inside a word is NOT emphasis`() {
        // The row used to draw `OFFLINEEDITBACK`.
        // The old rule was `_{1,3}(.*?)_{1,3}`, which read `_EDIT_` as italics.
        assertEquals(
            "no category OFFLINE_EDIT_BACK",
            stripMarkdown("no category OFFLINE_EDIT_BACK")
        )
        assertEquals("Sample_Note1 body", stripMarkdown("# Sample_Note1\n\nbody"))
    }

    @Test
    fun `a loose underscore IS emphasis`() {
        // The negative pair: without this, "it does not eat underscores" would also pass if the cleaner
        // had simply stopped touching the `_`.
        assertEquals("hello world", stripMarkdown("_hello_ world"))
        assertEquals("hello world", stripMarkdown("__hello__ world"))
    }

    @Test
    fun `a table does not sneak into the summary`() {
        assertEquals(
            "a b 1 2",
            stripMarkdown("| a | b |\n|---|---|\n| 1 | 2 |")
        )
    }

    @Test
    fun `task checkboxes lose the bracket`() {
        assertEquals(
            "pending task done task",
            stripMarkdown("- [ ] pending task\n- [x] done task")
        )
    }

    @Test
    fun `a whole sample note stays readable`() {
        val note = "# H1\n\n- [ ] pending task\n- [x] done task\n\n" +
            "**bold** and `code`\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n" +
            "> quote\n\n[link](https://nextcloud.com)"
        assertEquals(
            "H1 pending task done task bold and code a b 1 2 quote link",
            stripMarkdown(note)
        )
    }

    @Test
    fun `it collapses spaces and trims`() {
        // A note that starts with a blank line used to leave the overflow "…" alone on its own line.
        assertEquals("1x30 11x30,66", stripMarkdown("\n1x30\n\n11x30,66\n"))
    }
}
