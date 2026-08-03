package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikepenz.markdown.m3.Markdown

/** `- [ ] texto` / `* [x] texto`, con sangría opcional. */
private val TASK_LINE = Regex("""^(\s*)([-*+]) \[([ xX])] (.*)$""")

private data class TaskLine(
    val indent: String,
    val bullet: String,
    val checked: Boolean,
    val label: String
)

private fun parse(line: String): TaskLine? {
    val (indent, bullet, mark, label) = (TASK_LINE.matchEntire(line) ?: return null).destructured
    return TaskLine(indent, bullet, mark != " ", label)
}

/**
 * Marca/desmarca la línea [lineIndex] y devuelve la descripción entera reescrita.
 *
 * Toca SÓLO esa línea: la descripción es texto libre y puede llevar tablas, código o enlaces que no
 * nos toca reinterpretar.
 */
internal fun toggleTaskAt(content: String, lineIndex: Int): String {
    val lines = content.split("\n").toMutableList()
    val task = lines.getOrNull(lineIndex)?.let(::parse) ?: return content
    lines[lineIndex] = "${task.indent}${task.bullet} [${if (task.checked) " " else "x"}] ${task.label}"
    return lines.joinToString("\n")
}

/**
 * Markdown de lectura con las casillas de tarea REALES.
 *
 * El `Markdown` de mikepenz pinta `- [ ]` como un checkbox y ahí acaba: es decorativo, no responde
 * al toque. En el Deck web se marcan con un clic, así que la app parecía rota. Aquí se interceptan
 * sólo las líneas de tarea y se pintan con un [Checkbox] de verdad; el resto va al renderer de
 * siempre, en bloques contiguos, para no romper tablas ni código.
 *
 * @param onToggleTask null = sólo lectura (card archivada).
 */
@Composable
fun TaskListMarkdown(
    content: String,
    modifier: Modifier = Modifier,
    onToggleTask: ((newContent: String) -> Unit)? = null
) {
    val lines = content.split("\n")
    if (lines.none { parse(it) != null }) {
        Markdown(content = content, modifier = modifier)
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Los tramos que no son tareas se acumulan y se pintan de una vez: un `Markdown` por línea
        // partiría párrafos y listas en trozos sueltos.
        val pending = StringBuilder()

        @Composable
        fun flush() {
            val text = pending.toString().trim('\n')
            if (text.isNotEmpty()) Markdown(content = text, modifier = Modifier.fillMaxWidth())
            pending.clear()
        }

        lines.forEachIndexed { index, line ->
            val task = parse(line)
            if (task == null) {
                pending.append(line).append('\n')
            } else {
                flush()
                TaskRow(task) { onToggleTask?.invoke(toggleTaskAt(content, index)) }
            }
        }
        flush()
    }
}

@Composable
private fun TaskRow(task: TaskLine, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (task.indent.isNotEmpty()) {
            Spacer(Modifier.width((task.indent.length * 8).dp))
        }
        Checkbox(
            checked = task.checked,
            onCheckedChange = { onToggle() },
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = task.label,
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
