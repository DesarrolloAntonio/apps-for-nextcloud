package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The preview of the note card.
 */
class NoteCardPreviewTest {

    @Test
    fun `the Markdown blank line does not split the preview in two`() {
        // The real case that exposed it: a note "1×30" from the server starts with a blank line,
        // which is normal in Markdown. Without collapsing, the second line of the preview was empty
        // and the "…" of `maxLines = 2` appeared ALONE, on its own line.
        val preview = stripMarkdown("1×30\n\n11×30,66   \n367,26")

        assertEquals("1×30 11×30,66 367,26", preview)
        assertFalse(preview.contains("\n"), "the preview is a single run, it cannot contain line breaks")
    }

    @Test
    fun `it still strips the markdown`() {
        // The negative pair: collapsing the blanks cannot have eaten the rest of the work.
        assertEquals(
            "Title bold italics code link",
            stripMarkdown("# Title\n**bold** _italics_ `code` [link](http://x.com)")
        )
    }

    @Test
    fun `bullets and quotes still disappear`() {
        assertEquals("one two quoted", stripMarkdown("- one\n- two\n> quoted"))
    }
}
