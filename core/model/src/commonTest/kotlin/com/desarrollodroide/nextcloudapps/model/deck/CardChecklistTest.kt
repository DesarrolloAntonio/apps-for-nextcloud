package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El contador «3/5» que la web de Deck enseña en la tarjeta y la app no tenía.
 */
class CardChecklistTest {

    @Test
    fun `cuenta marcadas y totales`() {
        val progress = checklistProgressOf(
            """
            Cosas que hacer:
            - [x] comprar pan
            - [ ] llamar al fontanero
            - [X] pagar la luz
            """.trimIndent()
        )
        assertEquals(ChecklistProgress(done = 2, total = 3), progress)
    }

    @Test
    fun `sin casillas devuelve null y no un cero`() {
        // La pareja negativa: «no es una lista» y «una lista con 0 hechas» se pintan distinto, así
        // que no pueden colapsar al mismo valor.
        assertNull(checklistProgressOf("Una descripción normal y corriente"))
        assertNull(checklistProgressOf(""))
        assertNull(checklistProgressOf(null))
        assertEquals(ChecklistProgress(0, 2), checklistProgressOf("- [ ] a\n- [ ] b"))
    }

    @Test
    fun `acepta las variantes que la gente escribe de verdad`() {
        val progress = checklistProgressOf(
            """
            * [x] con asterisco
            + [ ] con más
              - [x] con sangría
            -  [ ] con dos espacios
            """.trimIndent()
        )
        assertEquals(ChecklistProgress(done = 2, total = 4), progress)
    }

    @Test
    fun `un corchete en mitad de una frase no es una casilla`() {
        assertNull(checklistProgressOf("Mira el punto [ ] del contrato"))
        assertNull(checklistProgressOf("nota [x] importante"))
    }

    @Test
    fun `isComplete solo cuando estan todas`() {
        assertTrue(checklistProgressOf("- [x] a\n- [x] b")!!.isComplete)
        assertEquals(false, checklistProgressOf("- [x] a\n- [ ] b")!!.isComplete)
    }

    // ── QA-14: casillas clicables también en iOS ──────────────────────────

    @Test
    fun `alternar una casilla cambia solo esa linea`() {
        val texto = "Antes\n- [ ] uno\n- [x] dos\nDespues"

        assertEquals("Antes\n- [x] uno\n- [x] dos\nDespues", toggleTaskAt(texto, 1))
        assertEquals("Antes\n- [ ] uno\n- [ ] dos\nDespues", toggleTaskAt(texto, 2))
    }

    @Test
    fun `alternar respeta el formato que escribio el usuario`() {
        // Sangría, viñeta y espacios de más se conservan: la descripción es texto suyo, no nuestro.
        assertEquals("   *  [x]  tarea", toggleTaskAt("   *  [ ]  tarea", 0))
        assertEquals("+ [ ] tarea", toggleTaskAt("+ [x] tarea", 0))
    }

    @Test
    fun `una linea que no es casilla no se toca`() {
        // La pareja negativa: sin esto, `toggleTaskAt` podría reescribir cualquier línea.
        val texto = "sólo texto\n| tabla | aquí |"
        assertEquals(texto, toggleTaskAt(texto, 0))
        assertEquals(texto, toggleTaskAt(texto, 1))
        assertEquals(texto, toggleTaskAt(texto, 99), "un índice fuera de rango no puede reventar")
    }

    @Test
    fun `checklistLinesOf da el indice de linea real`() {
        // El índice es lo que iOS le pasará luego a `toggleTaskAt`, así que tiene que ser el de la
        // línea dentro del texto entero, no el de la casilla dentro de la lista.
        val lineas = checklistLinesOf("titulo\n\n- [ ] uno\ntexto\n- [x] dos")

        assertEquals(listOf(2, 4), lineas.map { it.lineIndex })
        assertEquals(listOf(false, true), lineas.map { it.checked })
        assertEquals(listOf("uno", "dos"), lineas.map { it.label })
    }

    @Test
    fun `checklistLinesOf no ve casillas donde no las hay`() {
        assertEquals(emptyList(), checklistLinesOf("un [ ] suelto en la frase"))
        assertEquals(emptyList(), checklistLinesOf(null))
    }
}
