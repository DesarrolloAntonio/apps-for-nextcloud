package com.desarrollodroide.nextcloudapps.feature.notes.utils

// Android, the JVM and iOS each have their own regex engine, and these have to work in all of them: every `]` is
// escaped, and the numbers go by their three categories because Kotlin/Native does not know `\p{N}`.

/** A letter, a digit or an underscore, in any language. */
private const val WORD = "[\\p{L}\\p{Nd}\\p{Nl}\\p{No}_]"

/**
 * The marks of Markdown and what is left of each one, in the order they have to go. They are compiled once: every card
 * of the list needs all of them.
 */
private val MARKDOWN_MARKS: List<Pair<Regex, String>> = listOf(
    // Code blocks: the fences go, the code stays.
    lines("^```.*$") to "",
    lines("^#{1,6}\\s+") to "",
    // Task checkboxes BEFORE the bullets, or a loose "[ ]" is left in the summary.
    lines("^\\s*[-*+]\\s+\\[[ xX]\\]\\s*") to "",
    lines("^\\s*[-*+]\\s+") to "",
    lines("^\\s*\\d+\\.\\s+") to "",
    lines("^\\s*>\\s?") to "",
    // Tables: the separator row (|---|---|) says nothing, so it goes entirely; in the others the pipes become spaces.
    lines("^\\s*\\|?[\\s:|-]*-[\\s:|-]*\\|?\\s*$") to "",
    lines("^\\s*\\|(.*)\\|\\s*$") to "$1",
    Regex("\\|") to " ",
    Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)") to "$1",
    Regex("\\*\\*(.+?)\\*\\*") to "$1",
    Regex("\\*(.+?)\\*") to "$1",
    Regex("~~(.+?)~~") to "$1",
    Regex("`+([^`]*)`+") to "$1",
    // The underscore marks emphasis ONLY outside a word, as in CommonMark. Otherwise `OFFLINE_EDIT_BACK` would be drawn
    // as `OFFLINEEDITBACK`.
    Regex("(?<!$WORD)__(.+?)__(?!$WORD)") to "$1",
    Regex("(?<!$WORD)_(.+?)_(?!$WORD)") to "$1",
    Regex("\\s+") to " "
)

private fun lines(pattern: String) = Regex(pattern, RegexOption.MULTILINE)

/**
 * What a note says, without its Markdown and in a single line, for the summary in the lists. Each list cuts it to what
 * fits in it.
 *
 * It has to **collapse the whitespace**. A blank line, which is normal in Markdown (`"1×30\n\n11×30,66"`), would be the
 * second and last line of the summary, with only the overflow "…" in it.
 */
fun stripMarkdown(content: String): String =
    MARKDOWN_MARKS.fold(content) { text, (mark, kept) -> text.replace(mark, kept) }.trim()
