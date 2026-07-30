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
}
