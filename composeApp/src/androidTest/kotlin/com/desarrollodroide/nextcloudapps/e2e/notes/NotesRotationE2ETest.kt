package com.desarrollodroide.nextcloudapps.e2e.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * QA17-06-03 — girar con Notes abierto.
 *
 * En vertical el teléfono tiene un panel y el estilo Compact pone el EDITOR en el panel de detalle;
 * en horizontal hay dos y ese mismo panel es la LISTA. Al girar a vertical, el destino de la lista
 * seguía puesto y el panel pintaba el editor sin nota: «Select a note» a pantalla completa, sin barra
 * (medido el 2026-09-20 en tablet y en teléfono).
 *
 * El segundo test es la pareja: cerrar una nota y girar tiene que dejarte en la lista, no fuera de
 * Notes. Pasa con y sin el arreglo, y cae si el arreglo saca un destino de más.
 *
 * Notes no tiene `testTag`: se selecciona por texto y descripción.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NotesRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val CARGA_TIMEOUT = 60_000L
        val LISTA = By.text("Search notes...")
        val PLACEHOLDER = By.text("Select a note")
        val HOME = By.text("Welcome back!")
    }

    @After
    fun volverAVertical() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /** Entra en Notes en vertical y espera a que la lista esté cargada. */
    private fun abrirNotes() {
        device.setOrientationNatural()
        launchAppAuthenticated()
        assertNotNull("No se ve la baldosa de Notes", device.wait(Until.findObject(By.text("Notes")), TIMEOUT))
        device.findObject(By.text("Notes"))?.click()
        assertTrue("No cargó la lista de notas", device.wait(Until.hasObject(LISTA), CARGA_TIMEOUT))
    }

    @Test
    fun girarIdaYVuelta_dejaLaListaDeNotas() {
        abrirNotes()
        device.setOrientationLeft()
        waitFor(2_500)
        device.setOrientationNatural()
        waitFor(2_500)
        takeScreenshot("notes_giro_ida_y_vuelta")

        assertFalse("Tras girar, Notes se queda en «Select a note» a pantalla completa", device.hasObject(PLACEHOLDER))
        assertTrue("Tras girar no se ve la lista de notas", device.hasObject(LISTA))
    }

    @Test
    fun girarTrasCerrarUnaNota_noSacaDeNotes() {
        abrirNotes()
        device.setOrientationLeft()
        waitFor(2_500)

        // Abrir la primera nota y cerrarla con la flecha del editor (que guarda).
        // `QA_Note`, no `QA_`: la barra lateral tiene la categoría «QA_Cat» y tocarla no abre nada.
        val fila = device.wait(Until.findObject(By.textStartsWith("QA_Note")), CARGA_TIMEOUT)
        assertNotNull("No hay ninguna nota QA_Note en la lista (fixtures de la campaña)", fila)
        fila!!.click()
        assertTrue("No se abrió el editor", device.wait(Until.hasObject(By.desc("Save note")), TIMEOUT))
        // Con el Atrás del sistema, no con la flecha: en horizontal hay DOS desc="Back" —la de la
        // pantalla de Notes y la del editor— y `findObject` coge la primera, que sale de Notes.
        // El editor captura el Atrás y guarda igual que su flecha.
        device.pressBack()
        assertTrue("El editor no se cerró", device.wait(Until.gone(By.desc("Save note")), TIMEOUT))

        device.setOrientationNatural()
        waitFor(2_500)
        takeScreenshot("notes_giro_tras_cerrar_nota")

        assertFalse("Girar tras cerrar una nota saca de Notes a la pantalla de inicio", device.hasObject(HOME))
        assertTrue("Tras girar no se ve la lista de notas", device.hasObject(LISTA))
    }
}
