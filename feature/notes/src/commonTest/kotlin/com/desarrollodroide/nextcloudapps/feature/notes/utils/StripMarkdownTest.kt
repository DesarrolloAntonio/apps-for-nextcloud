package com.desarrollodroide.nextcloudapps.feature.notes.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** The summary of a note in the lists. It runs on iOS too: its regex engine is not the one of the JVM. */
class StripMarkdownTest {

    @Test
    fun `it strips the markdown`() {
        assertEquals(
            "Title bold italics code link",
            stripMarkdown("# Title\n**bold** _italics_ `code` [link](http://x.com)")
        )
    }

    @Test
    fun `bullets and quotes and numbers disappear`() {
        assertEquals("one two quoted", stripMarkdown("- one\n- two\n> quoted"))
        assertEquals("one two", stripMarkdown("1. one\n2. two"))
    }

    @Test
    fun `the fences of a code block go and the code stays`() {
        assertEquals("before val x = 1 after", stripMarkdown("before\n```kotlin\nval x = 1\n```\nafter"))
    }

    @Test
    fun `an image leaves its description`() {
        assertEquals("see the map here", stripMarkdown("see ![the map](attachment/map.png) here"))
    }

    @Test
    fun `text struck through and in italics loses the marks`() {
        assertEquals("old new", stripMarkdown("~~old~~ *new*"))
    }

    @Test
    fun `an underscore inside a word is NOT emphasis`() {
        // Reading `_EDIT_` as italics would draw `OFFLINEEDITBACK`.
        assertEquals("no category OFFLINE_EDIT_BACK", stripMarkdown("no category OFFLINE_EDIT_BACK"))
        assertEquals("Sample_Note1 body", stripMarkdown("# Sample_Note1\n\nbody"))
        // Nor next to a digit, or to a letter that is not ASCII.
        assertEquals("1_2_3", stripMarkdown("1_2_3"))
        assertEquals("ñ_uno_ñ", stripMarkdown("ñ_uno_ñ"))
    }

    @Test
    fun `a loose underscore IS emphasis`() {
        // The negative pair: without this, the test above would also pass with a cleaner that never touches the `_`.
        assertEquals("hello world", stripMarkdown("_hello_ world"))
        assertEquals("hello world", stripMarkdown("__hello__ world"))
    }

    @Test
    fun `what is around an emphasis with underscores stays`() {
        assertEquals("one two three", stripMarkdown("one _two_ three"))
        assertEquals("one two (three)", stripMarkdown("_one_ __two__ (_three_)"))
        assertEquals("one two", stripMarkdown("one\n_two_"))
    }

    @Test
    fun `a long note does not freeze the list`() {
        val page = "- [ ] a *task* of some_long_name\n\nAnd a _paragraph_ with a [link](https://example.com).\n\n"

        val time = measureTime {
            stripMarkdown(page.repeat(250))
            assertEquals("above below", stripMarkdown("above" + "\n".repeat(1_000) + "below"))
        }

        assertTrue(time < 20.seconds, "it took $time")
    }

    @Test
    fun `the lines that end as in Windows are the same`() {
        val note = "- one\n\n  - two\n\n| a | b |\n|---|:-:|\n| 1 | 2 |\n"

        assertEquals("one two a b 1 2", stripMarkdown(note))
        assertEquals("one two a b 1 2", stripMarkdown(note.replace("\n", "\r\n")))
    }

    @Test
    fun `a table does not sneak into the summary`() {
        assertEquals("a b 1 2", stripMarkdown("| a | b |\n|---|---|\n| 1 | 2 |"))
    }

    @Test
    fun `task checkboxes lose the bracket`() {
        assertEquals("pending task done task", stripMarkdown("- [ ] pending task\n- [x] done task"))
    }

    @Test
    fun `a whole sample note stays readable`() {
        val note = "# H1\n\n- [ ] pending task\n- [x] done task\n\n" +
            "**bold** and `code`\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n" +
            "> quote\n\n[link](https://nextcloud.com)"
        assertEquals("H1 pending task done task bold and code a b 1 2 quote link", stripMarkdown(note))
    }

    @Test
    fun `a blank line does not split the summary in two`() {
        // Without collapsing, it would be the second line of the summary, with only the "…" of the overflow in it.
        val summary = stripMarkdown("\n1×30\n\n11×30,66   \n367,26\n")

        assertEquals("1×30 11×30,66 367,26", summary)
        assertFalse(summary.contains("\n"), "the summary is a single run, it cannot contain line breaks")
    }

    @Test
    fun `an empty note has no summary`() {
        assertEquals("", stripMarkdown(""))
        assertEquals("", stripMarkdown("\n  \n"))
    }
}
