package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import kotlin.test.Test
import kotlin.test.assertEquals

class InlineMarkdownTest {

    /** A weight nothing else has, to tell it apart. */
    private val code = SpanStyle(fontWeight = FontWeight.Thin)
    private val link = SpanStyle(textDecoration = TextDecoration.Underline)

    private fun render(text: String) = inlineMarkdown(text, code, link)

    /** The pieces that have [matches], without the spaces around. */
    private fun styled(text: String, matches: (SpanStyle) -> Boolean): List<String> = render(text).run {
        spanStyles.filter { matches(it.item) }.map { this.text.substring(it.start, it.end).trim() }
    }

    @Test
    fun `the marks are not shown and the text has their style`() {
        assertEquals("Book Neuschwanstein online", render("Book **Neuschwanstein** online").text)
        assertEquals(listOf("Neuschwanstein"), styled("Book **Neuschwanstein**") { it.fontWeight == FontWeight.Bold })
        assertEquals(listOf("soon"), styled("Go *soon*") { it.fontStyle == FontStyle.Italic })
        assertEquals(listOf("old"), styled("The ~~old~~ way") { it.textDecoration == TextDecoration.LineThrough })
        assertEquals(listOf("adb devices"), styled("Run `adb devices` first") { it.fontWeight == FontWeight.Thin })
    }

    @Test
    fun `a link shows its text and opens its address`() {
        val result = render("Read [the guide](https://example.com/guide) and <https://example.org>")
        assertEquals("Read the guide and https://example.org", result.text)
        assertEquals(
            listOf("https://example.com/guide", "https://example.org"),
            result.getLinkAnnotations(0, result.length).map { (it.item as LinkAnnotation.Url).url }
        )
    }

    /** At the start of a line these are a title, a list, a quote or a rule. In a task they are what was written. */
    @Test
    fun `what looks like another block is only text`() {
        listOf(
            "1. Buy milk", "# Kitchen", "> 5 people", "- dash", "---", "| a | b |", "```", "    far", "[ ] box"
        ).forEach { assertEquals(it.trim(), render(it).text.trim()) }
    }

    @Test
    fun `nothing of what is written is lost`() {
        listOf(
            "From \$5 to \$10", "About ~5 km", "a < b && c > d", "Say \"hi\" (now)!", "snake_case_name", "2 * 3 * 4",
            "50% & more", "[one][two]", "- [ ] nested",
            "<b>Bold</b>", "C:\\Users\\me", "Málaga – Ñuñoa 🏰", "**half", "[half](", "a ` b", ""
        ).forEach { assertEquals(it, render(it).text) }
    }

    @Test
    fun `a picture shows what it is of`() {
        assertEquals("See the castle here", render("See ![the castle](https://example.com/a.jpg) here").text)
    }
}
