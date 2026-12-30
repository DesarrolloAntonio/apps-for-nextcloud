package com.desarrollodroide.nextcloudapps.model.notes

/** The title of a note is the name of its file, so the server does not always keep it as it was written. */
object NoteTitle {
    private const val NOT_IN_A_FILE_NAME = "*|/\\:\"<>?"
    private const val MAX_LENGTH = 100

    /** The name that the server gives to a note whose title is taken. */
    private val NUMBERED = Regex("""(.*) \(\d+\)""")

    /** What the server makes of a title, or an empty text if nothing is left and it chooses one. */
    fun asFileName(written: String): String = allowedInFiles(written)
        .lineSequence().first()
        .map { if (it.isWhitespace()) ' ' else it }.joinToString("")
        .take(MAX_LENGTH)
        .trim()

    /** A category as the server writes it: a folder. */
    fun asFolder(category: String): String =
        category.split("/").map { allowedInFiles(it) }.filter { it.isNotEmpty() }.joinToString("/")

    /**
     * Whether [title] can be the one that the server gives to a note called [written]. Without a name, any: it is
     * called "New note", in the language of the server. If it already has a number, only the same one: the server
     * counts on from it, but "Week (13)" is more likely to be another note than "Week (12)" with its title taken.
     */
    fun comesFrom(title: String, written: String): Boolean {
        val name = asFileName(written)
        return name.isEmpty() || title == name || NUMBERED.matchEntire(title)?.groupValues?.get(1) == name
    }

    private fun allowedInFiles(text: String): String =
        text.filterNot { it in NOT_IN_A_FILE_NAME }.trimStart { it == '.' || it.isWhitespace() }.trimEnd()
}
