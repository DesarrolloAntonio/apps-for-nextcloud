package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.ChecklistLine
import com.desarrollodroide.nextcloudapps.model.deck.checklistLinesOf
import com.desarrollodroide.nextcloudapps.model.deck.toggleTaskAt
import com.mikepenz.markdown.m3.Markdown

/**
 * Reading Markdown with REAL task checkboxes.
 *
 * mikepenz's `Markdown` draws `- [ ]` as a checkbox that does not respond to taps, while on the web, both in Deck and
 * in Notes, they are ticked with a click. Here only the task lines are intercepted and drawn with a real [Checkbox];
 * the rest goes to the usual renderer, in contiguous blocks, so tables and code are not broken.
 *
 * @param onToggleTask null = read-only (archived card, read-only note).
 * @param renderMarkdown how non-task Markdown is drawn (Notes brings its own typography).
 */
@Composable
fun TaskListMarkdown(
    content: String,
    modifier: Modifier = Modifier,
    onToggleTask: ((newContent: String) -> Unit)? = null,
    renderMarkdown: @Composable (content: String, modifier: Modifier) -> Unit = { c, m ->
        Markdown(content = c, modifier = m)
    }
) {
    val lines = content.split("\n")
    if (checklistLinesOf(content).isEmpty()) {
        renderMarkdown(content, modifier)
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Runs that are not tasks are accumulated and drawn at once: one `Markdown` per line would
        // break paragraphs and lists into loose pieces.
        val pending = StringBuilder()

        @Composable
        fun flush() {
            val text = pending.toString().trim('\n')
            if (text.isNotEmpty()) renderMarkdown(text, Modifier.fillMaxWidth())
            pending.clear()
        }

        val tasksByLine = checklistLinesOf(content).associateBy { it.lineIndex }
        lines.forEachIndexed { index, line ->
            val task = tasksByLine[index]
            if (task == null) {
                pending.append(line).append('\n')
            } else {
                flush()
                TaskRow(
                    task = task,
                    indent = line.takeWhile { it.isWhitespace() }.length
                ) { onToggleTask?.invoke(toggleTaskAt(content, index)) }
            }
        }
        flush()
    }
}

@Composable
private fun TaskRow(task: ChecklistLine, indent: Int, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indent > 0) {
            Spacer(Modifier.width((indent * 8).dp))
        }
        Checkbox(
            checked = task.checked,
            onCheckedChange = { onToggle() },
            modifier = Modifier.size(32.dp)
        )
        // The colours and styles of the usual renderer, so that a task reads like the rest of the text.
        val code = SpanStyle(
            fontFamily = FontFamily.Monospace,
            background = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)
        )
        Text(
            text = remember(task.label, code) { inlineMarkdown(task.label, code, LINK) },
            fontSize = 14.sp,
            textDecoration = if (task.checked) TextDecoration.LineThrough else null,
            color = if (task.checked) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

private val LINK = SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
