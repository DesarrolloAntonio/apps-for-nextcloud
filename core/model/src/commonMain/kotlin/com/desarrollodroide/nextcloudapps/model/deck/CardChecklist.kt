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
