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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.ChecklistLine
import com.desarrollodroide.nextcloudapps.model.deck.checklistLinesOf
import com.desarrollodroide.nextcloudapps.model.deck.toggleTaskAt
import com.mikepenz.markdown.m3.Markdown

/**
 * Markdown de lectura con las casillas de tarea REALES.
 *
 * El `Markdown` de mikepenz pinta `- [ ]` como un checkbox y ahí acaba: es decorativo, no responde
 * al toque. En el Deck web se marcan con un clic, así que la app parecía rota. Aquí se interceptan
 * sólo las líneas de tarea y se pintan con un [Checkbox] de verdad; el resto va al renderer de
 * siempre, en bloques contiguos, para no romper tablas ni código.
 *
 * Vive en `feature/ui` desde el 2026-11-13 (F15): Notes la necesitaba igual —en la web las casillas
 * de una nota se marcan con un toque y en la app no hacían nada—.
 *
 * @param onToggleTask null = sólo lectura (card archivada, nota de sólo lectura).
 * @param renderMarkdown cómo se pinta el Markdown que no es de tareas (Notes trae su tipografía).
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
        // Los tramos que no son tareas se acumulan y se pintan de una vez: un `Markdown` por línea
        // partiría párrafos y listas en trozos sueltos.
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
