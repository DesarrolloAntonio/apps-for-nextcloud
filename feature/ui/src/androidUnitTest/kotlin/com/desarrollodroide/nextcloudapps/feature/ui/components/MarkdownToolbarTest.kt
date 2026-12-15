package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownToolbarTest {

    private val bold = MarkdownAction.Wrap("**", "**", "text")
    private val list = MarkdownAction.LinePrefix("- ")

    @Test
    fun `bold wraps the selection and leaves it selected`() {
        val result = applyMarkdown(TextFieldValue("one two three", TextRange(4, 7)), bold)

        assertEquals("one **two** three", result.text)
        assertEquals(TextRange(6, 9), result.selection)
    }

    @Test
    fun `without a selection it writes at the cursor - and not at the end`() {
        val result = applyMarkdown(TextFieldValue("one three", TextRange(4)), bold)

        assertEquals("one **text**three", result.text)
        assertEquals(TextRange(6, 10), result.selection)
    }

    @Test
    fun `a list goes to the start of the line of the cursor`() {
        assertEquals("one\n- two", applyMarkdown(TextFieldValue("one\ntwo", TextRange(5)), list).text)
        assertEquals("one\n- two", applyMarkdown(TextFieldValue("one\ntwo", TextRange(4)), list).text)
        assertEquals("- one", applyMarkdown(TextFieldValue("one", TextRange(0)), list).text)
    }
}
