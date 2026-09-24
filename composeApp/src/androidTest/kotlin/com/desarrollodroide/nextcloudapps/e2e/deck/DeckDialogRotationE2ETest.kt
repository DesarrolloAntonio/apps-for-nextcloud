package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * QA17-06b-01 — girar con un diálogo de Deck abierto.
 *
 * Girar recrea la Activity (el manifest no declara `configChanges`). Medido en tablet el 2026-09-24:
 * el diálogo de «Add card» se cerraba y el título escrito se perdía. Es el mismo agujero que
 * QA17-05-02 en Bookmarks: los interruptores y los campos de texto vivían en `remember` a secas.
 *
 * No guarda nada: el test cancela el diálogo. Sólo lee el tablero `stack_tests` de las suites.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DeckDialogRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val ROTATION_SETTLE = 3_000L
        const val TEST_BOARD = "stack_tests"
        const val ESCRITO = "E2E_RotaLista"
    }

    @Before
    fun abrirElTablero() {
        launchAppAuthenticated()
        dismissCompatDialog()
        device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)?.click()
        waitFor(3_000)
        val tablero = findBoardScrolling(TEST_BOARD)
            ?: throw AssertionError("No se encuentra el tablero $TEST_BOARD")
        tablero.click()
        waitFor(3_000)
    }

    @After
    fun volverAVertical() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    @Test
    fun girarConElDialogoDeListaAbiertoNoSeLlevaLoEscrito() {
        val boton = device.wait(Until.findObject(By.res("board_action_add_stack")), TIMEOUT)
            ?: device.findObject(By.desc("Add stack"))
            ?: throw AssertionError("No se encuentra el botón de añadir lista")
        boton.click()
        waitFor(1_000)

        val campo = device.wait(Until.findObject(By.clazz("android.widget.EditText")), TIMEOUT)
            ?: throw AssertionError("No se encuentra el campo de la lista")
        campo.text = ESCRITO
        waitFor(500)
        assertEquals("El campo no recogió lo escrito", ESCRITO, campo.text)

        // R9: comprobar que la pantalla GIRÓ de verdad. Sin esto, un `setOrientation*` que no
        // prende deja el test en verde con y sin el arreglo (me pasó: la primera versión de este
        // test pasaba igual con `remember` a secas).
        val antes = device.displayRotation
        device.setOrientationLeft()
        waitFor(ROTATION_SETTLE)
        assertNotEquals("La pantalla no llegó a girar", antes, device.displayRotation)

        val campoTrasGirar = device.findObject(By.clazz("android.widget.EditText"))
        assertNotNull("El diálogo se cerró al girar", campoTrasGirar)
        assertEquals("Lo escrito se perdió al girar", ESCRITO, campoTrasGirar.text)

        device.findObject(By.text("Cancel"))?.click()
        waitFor(500)
    }
}
