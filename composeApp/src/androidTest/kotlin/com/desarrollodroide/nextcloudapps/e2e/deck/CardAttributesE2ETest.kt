package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.UiObject2
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E del **panel de atributos** del detalle de tarjeta (rediseño 2026-09-08).
 *
 * Cubre lo que sustituyó a las cuatro tarjetas apiladas: un panel donde **lo que tiene valor es
 * una fila** —asignados, vencimiento, inicio, color— y **lo que está vacío es un chip** que abre
 * su editor. Las etiquetas se ven en la cabecera, así que en el panel sólo tienen chip.
 *
 * Necesitan el servidor para sembrar su columna. El test `offline_*` comprueba además la rama
 * **offline** de la escritura: `CardRepository` avisa por log («Failed to update card on server,
 * updating locally») y guarda en local.
 *
 * Tablero: `filter_tests`, pero cada test trabaja en su PROPIA columna `QA_E2E_CardAttributes_<n>`,
 * sembrada por API (ver `openSeededColumn`) y borrada en `tearDown`. Ya no se tocan las tarjetas
 * de «main», que comparten `FilterE2ETest` y `CardDetailE2ETest`.
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardAttributesE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardAttributesE2ETest : CardDetailE2EBase() {

    companion object {
        private const val FILTER_BOARD = "filter_tests"

        /** Filas: sólo existen cuando el atributo TIENE valor. */
        private const val ROW_ASSIGNEES = "card_attr_assignees"
        private const val ROW_DUE = "card_attr_due"
        private const val ROW_START = "card_attr_start"
        private const val ROW_COLOR = "card_attr_color"

        /** Chips: el atributo vacío, o las etiquetas (que se ven arriba, en la cabecera). */
        private const val CHIP_LABELS = "card_attr_add_labels"
        private const val CHIP_ASSIGNEES = "card_attr_add_assignees"
        private const val CHIP_DUE = "card_attr_add_duedate"
        private const val CHIP_START = "card_attr_add_startdate"
        private const val CHIP_COLOR = "card_attr_add_color"

        private const val COLOR_DIALOG = "card_color_dialog"
        private const val LABELS_DIALOG = "card_labels_dialog"
        private const val ASSIGNEES_DIALOG = "card_assignees_dialog"

        /** Verde de la paleta de Deck. */
        private const val SWATCH_GREEN = "card_color_swatch_31CC7C"
        private const val SWATCH_NONE = "card_color_swatch_none"

        /** Tarjetas de la columna propia (sembradas por API en cada test). */
        private const val SIMPLE = "Attr Simple"
        private const val BUG = "Attr Bug"
        private const val ASSIGNED = "Attr Assigned"
        private const val WITH_DUE = "Attr With Due"
        private const val ARCHIVED = "Attr Archived"
    }

    /**
     * Crea la columna propia `QA_E2E_CardAttributes_<n>` en `filter_tests` y la siembra por API con
     * lo que necesitan los tests —una sin nada, una con «Bug», una asignada, una con vencimiento y
     * una archivada—; luego abre el tablero con esa columna a la vista.
     *
     * Antes se usaban las tarjetas de la columna «main», compartidas con `FilterE2ETest` y
     * `CardDetailE2ETest`: si el test del color caía antes de quitarlo, «Active Simple» se quedaba
     * verde y `panel_loVacioEsUnChipNoUnaFila` fallaba en la pasada siguiente. Ahora la columna se
     * borra en `tearDown` con todo lo que tenga.
     */
    private fun openSeededColumn() {
        val col = createOwnColumns(FILTER_BOARD).first()
        val b = col.boardId
        val s = col.id
        DeckTestApi.createCard(b, s, SIMPLE, order = 0)
        DeckTestApi.createCard(b, s, BUG, order = 1).also {
            DeckTestApi.assignLabel(b, s, it, DeckTestApi.labelId(b, "Bug"))
        }
        DeckTestApi.createCard(b, s, ASSIGNED, order = 2).also {
            DeckTestApi.assignUser(b, s, it, E2ETestConfig.username)
        }
        DeckTestApi.createCard(b, s, WITH_DUE, order = 3, duedate = "2026-02-11T10:34:22+00:00")
        DeckTestApi.createCard(b, s, ARCHIVED, order = 4).also { DeckTestApi.archive(b, s, it) }

        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        requireColumnShown()
    }

    /** Toca una fila o un chip del panel por su tag. */
    private fun openAttribute(tag: String) {
        val target = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            ?: throw AssertionError(
                "No se ve $tag en el panel. Si no aparece NINGÚN id, sospechar de " +
                    "testTagsAsResourceId en MainActivity."
            )
        target.click()
        waitFor(1200)
    }

    /** Quita el color de la tarjeta abierta, para dejarla como estaba. */
    private fun clearColor() {
        openAttribute(ROW_COLOR)
        device.wait(Until.findObject(By.res(SWATCH_NONE)), TIMEOUT)?.click()
        waitFor(2500)
    }

    // ==================== ESTRUCTURA ====================

    /**
     * Una tarjeta sin nada **no tiene ni una fila**: son cinco chips.
     *
     * Es el test de la forma. Antes había cinco filas —icono de 44dp, título en versalitas y un
     * «Nobody» / «No due date» / «None» en gris—: media pantalla para decir que la tarjeta está
     * vacía. Si alguien devuelve las filas vacías, esto se cae.
     */
    @Test
    fun panel_loVacioEsUnChipNoUnaFila() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        listOf(CHIP_LABELS, CHIP_ASSIGNEES, CHIP_DUE, CHIP_START, CHIP_COLOR).forEach { tag ->
            assertNotNull(
                "Debería verse el chip $tag en el panel de atributos",
                device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            )
        }

        listOf(ROW_ASSIGNEES, ROW_DUE, ROW_START, ROW_COLOR).forEach { tag ->
            assertNull(
                "Sin valor, $tag no debería ocupar una fila entera",
                device.findObject(By.res(tag))
            )
        }

        closeCardDetail()
    }

    /**
     * Y ya no hay textos de relleno explicando el vacío: el chip lo dice con su propio nombre.
     */
    @Test
    fun panel_noQuedanTextosDeVacio() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        listOf("Nobody", "No due date", "No start date").forEach { texto ->
            assertNull("Ya no debería pintarse «$texto»", device.findObject(By.text(texto)))
        }

        closeCardDetail()
    }

    /**
     * **La paleta NO está en la página.** Once círculos siempre visibles para algo que se toca una
     * vez en la vida de la tarjeta era la mitad del espacio que sobraba; si alguien los devuelve a
     * la pestaña, este test lo dice.
     */
    @Test
    fun panel_laPaletaDeColoresNoOcupaLaPagina() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        assertNull(
            "La paleta de colores no debe estar desplegada en la pestaña: va en su diálogo",
            device.findObject(By.res(SWATCH_GREEN))
        )

        closeCardDetail()
    }

    // ==================== EDITORES EN DIÁLOGO ====================

    /**
     * El color se elige en un diálogo, **pasa de chip a fila** y se puede quitar.
     *
     * Escribe, así que **deja la tarjeta como estaba**. Sin servidor la escritura cae en la rama
     * local de `CardRepository`, que es justo lo que se quiere comprobar aquí.
     */
    @Test
    fun color_seEligeEnDialogoSeVeEnLaFilaYSeQuita() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        try {
            openAttribute(CHIP_COLOR)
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
            assertNotNull(
                "Con color puesto, el color deja de ser un chip y pasa a ser una fila",
                device.findObject(By.res(ROW_COLOR))
            )
        } finally {
            clearColor()
        }

        // Con el plazo de un round-trip: con red, quitar el color espera la respuesta del PUT
        // (unos ocho segundos contra el NAS) y los 10 s de antes se quedaban justos.
        assertNotNull(
            "Al quitarlo vuelve a ser un chip",
            device.wait(Until.findObject(By.res(CHIP_COLOR)), 30_000)
        )
        closeCardDetail()
    }

    /**
     * El diálogo de etiquetas lista las del tablero. **No toca nada**: sólo mira.
     *
     * Las etiquetas se ven en la cabecera, así que en el panel son chip incluso cuando la tarjeta
     * tiene alguna —«Active Bug» la tiene—: el chip es el editor, no el hueco vacío.
     */
    @Test
    fun etiquetas_elDialogoListaLasDelTablero() {
        openSeededColumn()
        openCardDetail(BUG)

        openAttribute(CHIP_LABELS)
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

    /** El diálogo de asignados se abre desde su chip. No toca nada. */
    @Test
    fun asignados_elDialogoSeAbreDesdeElChip() {
        openSeededColumn()
        openCardDetail(SIMPLE)

        openAttribute(CHIP_ASSIGNEES)
        assertNotNull(
            "Debería abrirse el diálogo de asignados",
            device.wait(Until.findObject(By.res(ASSIGNEES_DIALOG)), TIMEOUT)
        )

        device.wait(Until.findObject(By.text("Done")), TIMEOUT)?.click()
        waitFor(800)
        closeCardDetail()
    }

    /**
     * Una tarjeta con asignado **sí** tiene fila, con su nombre dentro.
     */
    @Test
    fun asignados_conValorEsUnaFila() {
        openSeededColumn()
        openCardDetail(ASSIGNED)

        assertNotNull(
            "Con alguien asignado, «Assigned to» debería ser una fila del panel",
            device.wait(Until.findObject(By.res(ROW_ASSIGNEES)), TIMEOUT)
        )
        assertNull(
            "…y ya no un chip",
            device.findObject(By.res(CHIP_ASSIGNEES))
        )

        closeCardDetail()
    }

    /**
     * La fila de vencimiento enseña la fecha, y tocarla abre el calendario — con **Clear**, que es
     * donde fue a parar la X de quitar la fecha que tenía la sección vieja.
     */
    @Test
    fun vencimiento_muestraLaFechaYAbreElSelectorConClear() {
        openSeededColumn()
        openCardDetail(WITH_DUE)

        assertTrue(
            "La fila DUE debería mostrar la fecha (2026)",
            findTextContainsWithScroll("2026")
        )

        openAttribute(ROW_DUE)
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
     * Una tarjeta archivada se lee pero no se edita: sin lápices y **sin chips** —un chip es una
     * invitación a rellenar algo que aquí no se puede rellenar—.
     *
     * Las archivadas no se guardan en la caché de Room —se piden aparte con «Show archived cards»—,
     * así que éste necesita red además de la siembra.
     */
    @Test
    fun archivada_noTieneLapicesNiChips() {
        openSeededColumn()

        // Las archivadas sólo se piden con «Show archived cards» encendido (autopass 2026-10-07:
        // antes el test nunca lo encendía y se saltaba siempre). Se enciende aquí y se apaga al
        // final, porque la preferencia es global y cambiaría lo que ven los demás tests.
        var encendidoAqui = false
        var archivada: UiObject2? = findInColumnNow(By.text(ARCHIVED))
        if (archivada == null) {
            device.wait(Until.findObject(By.desc("View options")), TIMEOUT)?.click()
            device.wait(Until.findObject(By.text("Show archived cards")), TIMEOUT)?.click()
            encendidoAqui = true
            waitFor(1500)
            if (device.hasObject(By.text("Show archived cards"))) device.pressBack()
            archivada = device.wait(Until.findObject(By.text(ARCHIVED)), 20_000)
                ?: findInColumnScrolling(By.text(ARCHIVED))
        }

        try {
            // Ahora la tarjeta la siembra el propio test: si no sale con «Show archived cards» es un
            // fallo, no un «no hay datos».
            assertNotNull("«$ARCHIVED» no aparece con «Show archived cards» encendido", archivada)
            comprobarArchivadaSinLapicesNiChips()
        } finally {
            if (encendidoAqui) {
                // Se está en el tablero (`comprobar…` cierra el detalle): se vuelve a apagar.
                device.wait(Until.findObject(By.desc("View options")), TIMEOUT)?.click()
                device.wait(Until.findObject(By.text("Show archived cards")), TIMEOUT)?.click()
                waitFor(800)
                if (device.hasObject(By.text("Show archived cards"))) device.pressBack()
            }
        }
    }

    private fun comprobarArchivadaSinLapicesNiChips() {
        openCardDetail(ARCHIVED)

        assertNull(
            "Una tarjeta archivada no debería ofrecer editar el color",
            device.findObject(By.desc("Edit Color"))
        )
        listOf(CHIP_LABELS, CHIP_ASSIGNEES, CHIP_DUE, CHIP_START, CHIP_COLOR).forEach { tag ->
            assertNull("Una tarjeta archivada no debería ofrecer el chip $tag", device.findObject(By.res(tag)))
        }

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
        openSeededColumn()

        NetworkHelper.withOfflineMode {
            openCardDetail(SIMPLE)
            try {
                openAttribute(CHIP_COLOR)
                device.findObject(By.res(SWATCH_GREEN))?.click()
                    ?: throw AssertionError("No se ve el verde de la paleta ($SWATCH_GREEN)")
                // Sin red hay que darle tiempo a que el PUT se rinda antes de cerrar, o se cierra
                // la pantalla con la escritura a medias.
                assertTrue(
                    "El color debería aplicarse aun sin red",
                    waitForText("Green", timeoutMs = 60_000)
                )

                closeCardDetail()
                openCardDetail(SIMPLE)

                assertTrue(
                    "Sin red, el color debería seguir puesto al reabrir la tarjeta",
                    waitForText("Green", timeoutMs = 60_000)
                )
            } finally {
                clearColor()
                closeCardDetail()
            }
        }
    }
}
