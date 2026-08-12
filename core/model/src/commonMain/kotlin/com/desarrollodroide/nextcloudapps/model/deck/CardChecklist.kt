package com.desarrollodroide.nextcloudapps.model.deck

/**
 * Progreso de la lista de tareas que hay dentro de la descripción de una card.
 *
 * La web de Deck enseña «3/5» en la tarjeta cuando su descripción tiene casillas markdown, y la app
 * no lo hacía: tenías que abrir la card para saber por dónde ibas. Esto vive en `core/model` porque
 * lo necesitan las dos plataformas y es lo único que el framework de iOS exporta.
 */
data class ChecklistProgress(
    val done: Int,
    val total: Int
) {
    val isComplete: Boolean get() = total > 0 && done == total
}

/**
 * Cuenta las casillas markdown de un texto: `- [ ]` sin marcar, `- [x]` marcada.
 *
 * Acepta las variantes que de hecho escribe la gente y que el propio Deck acepta: viñeta con `-`,
 * `*` o `+`, sangría por delante, `[X]` en mayúscula, y espacios de más entre la viñeta y el
 * corchete. Lo que NO cuenta es un `[ ]` suelto en mitad de una frase, porque eso no es una casilla
 * sino texto: tiene que estar al principio de la línea y detrás de una viñeta.
 *
 * @return `null` si no hay ninguna casilla — así quien lo llama distingue «no es una lista de
 *   tareas» de «una lista con 0 hechas», que en pantalla son cosas distintas.
 */
fun checklistProgressOf(description: String?): ChecklistProgress? {
    if (description.isNullOrBlank()) return null

    var done = 0
    var total = 0
    for (rawLine in description.lineSequence()) {
        val line = rawLine.trimStart()
        if (line.length < 5) continue
        // Viñeta + al menos un espacio + '['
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
 * Una línea de la descripción que **es** una casilla, con el número de línea para poder tocarla.
 *
 * @param lineIndex el índice en `content.split("\n")` — el que hay que pasarle a [toggleTaskAt].
 */
data class ChecklistLine(
    val lineIndex: Int,
    val checked: Boolean,
    val label: String
)

/**
 * `- [ ] texto` / `* [x] texto`, con sangría delante y espacios de más permitidos, igual que
 * [checklistProgressOf]. Los grupos se capturan enteros para poder reescribir la línea **sin
 * tocarle el formato** al usuario.
 */
private val TASK_LINE = Regex("""^(\s*)([-*+])(\s+)\[([ xX])](\s?)(.*)$""")

/**
 * Las casillas de [content], en orden.
 *
 * Existe para que iOS pueda pintar las líneas de tarea por su cuenta —con su gesto— y mandar el
 * resto del texto al renderer de markdown, que es el mismo reparto que hace Android en
 * `TaskListMarkdown`. Desde Swift: `CardChecklistKt.checklistLinesOf(content:)`.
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
 * Marca/desmarca la línea [lineIndex] y devuelve la descripción entera reescrita.
 *
 * Toca SÓLO esa línea, y dentro de ella sólo el carácter de dentro de los corchetes: la descripción
 * es texto libre y puede llevar tablas, código o enlaces que no nos toca reinterpretar. Se conservan
 * la sangría, la viñeta y los espacios tal cual estaban.
 */
fun toggleTaskAt(content: String, lineIndex: Int): String {
    val lines = content.split("\n").toMutableList()
    val line = lines.getOrNull(lineIndex) ?: return content
    val match = TASK_LINE.matchEntire(line) ?: return content

    val (indent, bullet, gap, mark, space) = match.destructured
    val label = match.groupValues[6]
    val newMark = if (mark == " ") "x" else " "
    lines[lineIndex] = "$indent$bullet$gap[$newMark]$space$label"
    return lines.joinToString("\n")
}
