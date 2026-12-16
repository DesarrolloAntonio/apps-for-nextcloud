package com.desarrollodroide.nextcloudapps.model.deck

/**
 * Progress of the task list inside a card's description.
 *
 * Like the Deck web UI, which shows "3/5" on the card when its description has markdown checkboxes, so there is
 * no need to open it to see how far along it is. It lives in `core/model` because both platforms need it and it
 * is the only module the iOS framework exports.
 */
data class ChecklistProgress(
    val done: Int,
    val total: Int
) {
    val isComplete: Boolean get() = total > 0 && done == total
}

/**
 * Counts the markdown checkboxes in a text: `- [ ]` unchecked, `- [x]` checked.
 *
 * It accepts the variants people actually write and that Deck itself accepts: a `-`, `*` or `+`
 * bullet, leading indentation, an uppercase `[X]`, and extra spaces between the bullet and the
 * bracket. It does NOT count a loose `[ ]` in the middle of a sentence, because that is text, not a
 * checkbox: it has to be at the start of the line, after a bullet.
 *
 * @return `null` if there is no checkbox, so the caller can tell "not a task list" from "a list
 *   with 0 done", which are different things on screen.
 */
fun checklistProgressOf(description: String?): ChecklistProgress? {
    if (description.isNullOrBlank()) return null

    var done = 0
    var total = 0
    for (rawLine in description.lineSequence()) {
        val line = rawLine.trimStart()
        if (line.length < 5) continue
        // Bullet + at least one space + '['
        val bullet = line[0]
        if (bullet != '-' && bullet != '*' && bullet != '+') continue
        val afterBullet = line.drop(1)
        if (afterBullet.isEmpty() || !afterBullet[0].isWhitespace()) continue
        val box = afterBullet.trimStart()
        if (box.length < 3 || box[0] != '[' || box[2] != ']') continue
        when (box[1]) {
            ' ' -> total++
            'x', 'X' -> { total++; done++ }
            else -> continue
        }
    }
    return if (total == 0) null else ChecklistProgress(done = done, total = total)
}

/**
 * A line of the description that **is** a checkbox, with its line number so it can be toggled.
 *
 * @param lineIndex the index in `content.split("\n")`, the one to pass to [toggleTaskAt].
 */
data class ChecklistLine(
    val lineIndex: Int,
    val checked: Boolean,
    val label: String
)

/**
 * `- [ ] text` / `* [x] text`, with leading indentation and extra spaces allowed, the same as
 * [checklistProgressOf]. The groups are captured whole so the line can be rewritten **without
 * touching the user's formatting**, the `\r` that a text from Windows leaves at the end included: `.` does not
 * match it, so without a group of its own those lines would not be checkboxes.
 */
private val TASK_LINE = Regex("""^(\s*)([-*+])(\s+)\[([ xX])](\s?)(.*)(\r?)$""")

/**
 * The checkboxes of [content], in order.
 *
 * It exists so that iOS can draw the task lines on its own (with its own gesture) and send the
 * rest of the text to the markdown renderer, which is the same split Android makes in
 * `TaskListMarkdown`. From Swift: `CardChecklistKt.checklistLinesOf(content:)`.
 */
fun checklistLinesOf(content: String?): List<ChecklistLine> {
    if (content.isNullOrEmpty()) return emptyList()
    return content.split("\n").mapIndexedNotNull { index, line ->
        val match = TASK_LINE.matchEntire(line) ?: return@mapIndexedNotNull null
        ChecklistLine(
            lineIndex = index,
            checked = match.groupValues[4] != " ",
            label = match.groupValues[6]
        )
    }
}

/**
 * Checks/unchecks the line [lineIndex] and returns the whole description rewritten.
 *
 * It touches ONLY that line, and within it only the character inside the brackets: the description
 * is free text and may contain tables, code or links that we should not reinterpret. The
 * indentation, the bullet and the spaces are kept as they were.
 */
fun toggleTaskAt(content: String, lineIndex: Int): String {
    val lines = content.split("\n").toMutableList()
    val line = lines.getOrNull(lineIndex) ?: return content
    val match = TASK_LINE.matchEntire(line) ?: return content

    val (indent, bullet, gap, mark, space, label, lineEnd) = match.destructured
    val newMark = if (mark == " ") "x" else " "
    lines[lineIndex] = "$indent$bullet$gap[$newMark]$space$label$lineEnd"
    return lines.joinToString("\n")
}
