package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.UiObject2
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E del **panel de atributos** del detalle de tarjeta (rediseño 2026-09-08).
 *
 * Cubre lo que sustituyó a las cuatro tarjetas apiladas: una fila por atributo —etiquetas,
 * asignados, vencimiento, inicio y color— y sus editores en diálogo.
 *
 * **Ninguno de estos tests necesita el servidor**: la sesión se inyecta y los tableros salen de la
 * caché de Room. Los que escriben (el color) comprueban a propósito la rama **offline**, que es la
 * que se toma cuando el NAS no se alcanza: `CardRepository` avisa por log
 * («Failed to update card on server, updating locally») y guarda en local.
 *
 * Tablero: `filter_tests`, pila «main» — «Active Simple» (sin nada), «Active Bug» (una etiqueta),
 * «Active With Due» (vence en 2026); pila «view options» — «Archived Simple».
 *
 * Los dos tests que ponen color **lo dejan como estaba**: eligen uno, comprueban y lo quitan.
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardAttributesE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardAttributesE2ETest : CardDetailE2EBase() {

    companion object {
        private const val FILTER_BOARD = "filter_tests"

        private const val ROW_LABELS = "card_attr_labels"
        private const val ROW_ASSIGNEES = "card_attr_assignees"
        private const val ROW_DUE = "card_attr_due"
        private const val ROW_START = "card_attr_start"
        private const val ROW_COLOR = "card_attr_color"

        private const val COLOR_DIALOG = "card_color_dialog"
        private const val LABELS_DIALOG = "card_labels_dialog"
        private const val ASSIGNEES_DIALOG = "card_assignees_dialog"

        /** Verde de la paleta de Deck. */
        private const val SWATCH_GREEN = "card_color_swatch_31CC7C"
        private const val SWATCH_NONE = "card_color_swatch_none"
    }

    private fun openRow(tag: String) {
        val row = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            ?: throw AssertionError(
                "No se ve la fila $tag. Si no aparece NINGÚN id, sospechar de " +
                    "testTagsAsResourceId en MainActivity."
            )
        row.click()
        waitFor(1200)
    }

    /** Quita el color de la tarjeta abierta, para dejarla como estaba. */
    private fun clearColor() {
        openRow(ROW_COLOR)
        device.wait(Until.findObject(By.res(SWATCH_NONE)), TIMEOUT)?.click()
        waitFor(2500)
    }

    // ==================== ESTRUCTURA ====================

    /**
     * Las cinco filas están, y en un solo panel.
     *
     * Es el test de la forma: si alguien vuelve a partirlas en tarjetas sueltas, los tags siguen
     * ahí pero el resto de tests de espacio (abajo) se cae.
     */
    @Test
    fun panel_muestraLasCincoFilas() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active Simple")

        listOf(ROW_LABELS, ROW_ASSIGNEES, ROW_DUE, ROW_START, ROW_COLOR).forEach { tag ->
            assertNotNull(
                "Debería verse la fila $tag en el panel de atributos",
                device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            )
        }

        closeCardDetail()
    }

    /**
     * Una tarjeta sin nada lo dice en cada fila, en vez de dejar el hueco vacío.
     */
    @Test
    fun panel_lasFilasVaciasSeExplican() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active Simple")

        assertTrue("Debería poner 'Nobody' en asignados", findTextWithScroll("Nobody"))
        assertTrue("Debería poner 'No due date'", findTextWithScroll("No due date"))
        assertTrue("Debería poner 'No start date'", findTextWithScroll("No start date"))

        closeCardDetail()
    }

    /**
     * **La paleta NO está en la página.** Once círculos siempre visibles para algo que se toca una
     * vez en la vida de la tarjeta era la mitad del espacio que sobraba; si alguien los devuelve a
     * la pestaña, este test lo dice.
     */
    @Test
    fun panel_laPaletaDeColoresNoOcupaLaPagina() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active Simple")

        assertNull(
            "La paleta de colores no debe estar desplegada en la pestaña: va en su diálogo",
            device.findObject(By.res(SWATCH_GREEN))
        )

        closeCardDetail()
    }

    // ==================== EDITORES EN DIÁLOGO ====================

    /**
     * El color se elige en un diálogo, se ve en la fila y se puede quitar.
     *
     * Escribe, así que **deja la tarjeta como estaba**. Sin servidor la escritura cae en la rama
     * local de `CardRepository`, que es justo lo que se quiere comprobar aquí.
     */
    @Test
    fun color_seEligeEnDialogoSeVeEnLaFilaYSeQuita() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active Simple")

        try {
            openRow(ROW_COLOR)
            assertNotNull(
                "Debería abrirse el diálogo de color",
                device.wait(Until.findObject(By.res(COLOR_DIALOG)), TIMEOUT)
            )

            device.findObject(By.res(SWATCH_GREEN))?.click()
                ?: throw AssertionError("No se ve el verde de la paleta ($SWATCH_GREEN)")

            assertTrue(
                "La fila de color debería poner 'Green' —el nombre, no el hex",
                waitForText("Green", timeoutMs = 60_000)
            )
        } finally {
            clearColor()
        }

        assertTrue("Al quitarlo la fila vuelve a 'None'", waitForText("None"))
        closeCardDetail()
    }

    /**
     * El diálogo de etiquetas lista las del tablero. **No toca nada**: sólo mira.
     */
    @Test
    fun etiquetas_elDialogoListaLasDelTablero() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active Bug")

        openRow(ROW_LABELS)
        assertNotNull(
            "Debería abrirse el diálogo de etiquetas",
            device.wait(Until.findObject(By.res(LABELS_DIALOG)), TIMEOUT)
        )
        assertNotNull(
            "El diálogo debería listar la etiqueta 'Bug' del tablero",
            device.wait(Until.findObject(By.text("Bug")), TIMEOUT)
        )

        device.wait(Until.findObject(By.text("Done")), TIMEOUT)?.click()
        waitFor(800)
        closeCardDetail()
    }

    /** El diálogo de asignados se abre desde su fila. No toca nada. */
    @Test
    fun asignados_elDialogoSeAbreDesdeLaFila() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active Simple")

        openRow(ROW_ASSIGNEES)
        assertNotNull(
            "Debería abrirse el diálogo de asignados",
            device.wait(Until.findObject(By.res(ASSIGNEES_DIALOG)), TIMEOUT)
        )

        device.wait(Until.findObject(By.text("Done")), TIMEOUT)?.click()
        waitFor(800)
        closeCardDetail()
    }

    /**
     * La fila de vencimiento enseña la fecha, y tocarla abre el calendario — con **Clear**, que es
     * donde fue a parar la X de quitar la fecha que tenía la sección vieja.
     */
    @Test
    fun vencimiento_muestraLaFechaYAbreElSelectorConClear() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        openCardDetail("Active With Due")

        assertTrue(
            "La fila DUE debería mostrar la fecha (2026)",
            findTextContainsWithScroll("2026")
        )

        openRow(ROW_DUE)
        assertNotNull(
            "El selector de fecha debería ofrecer 'Next'",
            device.wait(Until.findObject(By.text("Next")), TIMEOUT)
        )
        assertNotNull(
            "Teniendo fecha, el selector debe ofrecer 'Clear' para quitarla",
            device.findObject(By.text("Clear"))
        )

        device.findObject(By.text("Cancel"))?.click()
        waitFor(800)
        closeCardDetail()
    }

    /**
     * Una tarjeta archivada se lee pero no se edita: sin lápiz en ninguna fila.
     *
     * ⚠️ **Éste sí necesita servidor**: las archivadas no se guardan en la caché de Room —se piden
     * aparte—, así que sin red no hay «Archived Simple» que abrir y el test cae en el
     * `openCardDetailWithScroll`. Es el único de la clase que no corre offline.
     */
    @Test
    fun archivada_noTieneLapices() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        swipeToNextStack()

        // `assumeNotNull` en vez de fallar: sin la tarjeta no hay nada que comprobar, y un rojo
        // permanente por una fixture que no está en caché enseña a ignorar el rojo.
        val archivada: UiObject2? = findScrolling(By.text("Archived Simple"), maxScrolls = 5)
        assumeNotNull(
            "«Archived Simple» no está en la caché —las archivadas se piden aparte—: " +
                "este test necesita servidor.",
            archivada
        )

        openCardDetail("Archived Simple")

        assertNull(
            "Una tarjeta archivada no debería ofrecer editar las etiquetas",
            device.findObject(By.desc("Edit Labels"))
        )
        assertNull(
            "Una tarjeta archivada no debería ofrecer editar el color",
            device.findObject(By.desc("Edit Color"))
        )

        closeCardDetail()
    }

    // ==================== OFFLINE ====================

    /**
     * **Sin red, el color se guarda igual y sigue ahí al volver a abrir la tarjeta.**
     *
     * `CardRepository` intenta el PUT, falla y escribe en la base local; lo que se comprueba aquí
     * es que la pantalla lee de esa base y no del servidor, así que cerrar y reabrir la tarjeta
     * enseña el color puesto sin conexión.
     */
    @Test
    fun offline_elColorSeGuardaEnLocalYSobreviveAReabrir() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        NetworkHelper.withOfflineMode {
            openCardDetail("Active Simple")
            try {
                openRow(ROW_COLOR)
                device.findObject(By.res(SWATCH_GREEN))?.click()
                    ?: throw AssertionError("No se ve el verde de la paleta ($SWATCH_GREEN)")
                // Sin red hay que darle tiempo a que el PUT se rinda antes de cerrar, o se cierra
                // la pantalla con la escritura a medias.
                assertTrue("El color debería aplicarse aun sin red", waitForText("Green"))

                closeCardDetail()
                openCardDetail("Active Simple")

                assertTrue(
                    "Sin red, el color debería seguir puesto al reabrir la tarjeta",
                    waitForText("Green")
                )
            } finally {
                clearColor()
                closeCardDetail()
            }
        }
    }
}
