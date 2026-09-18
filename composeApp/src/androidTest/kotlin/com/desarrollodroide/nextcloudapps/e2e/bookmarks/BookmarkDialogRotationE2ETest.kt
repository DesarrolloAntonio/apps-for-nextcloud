package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * QA17-05-02 — girar el teléfono con un diálogo de marcador abierto.
 *
 * Girar recrea la Activity (el manifest no declara `configChanges`). Medido el 2026-09-18: «Add
 * Bookmark» volvía **vacío** —URL y título escritos, perdidos— y «Edit Bookmark» se **cerraba** con lo
 * que se hubiera escrito dentro. QA-A3-04 ya había pasado los interruptores a `rememberSaveable`, pero
 * los campos de texto y los diálogos que llevan un `Bookmark` seguían en `remember` a secas.
 *
 * No guarda nada: los dos tests cancelan el diálogo. Sólo lee la cuenta de pruebas.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkDialogRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val ROTATION_SETTLE = 3_000L
        val ROW_MENU: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_menu_\\d+")
    }

    @After
    fun volverAVertical() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    private fun abrirTodos() {
        assertNotNull(
            "No se ve la baldosa de Bookmarks en Home",
            device.wait(Until.findObject(By.res("home_tile_bookmarks")), TIMEOUT)
        )
        device.findObject(By.res("home_tile_bookmarks"))?.click()
        assertNotNull(
            "No se ve el filtro 'All bookmarks'",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()
    }

    /**
     * El diálogo se recompone al escribir en el primer campo (sale «https:// will be added…» y el
     * resto baja), así que el nodo del segundo campo buscado antes puede quedar viejo: se reintenta
     * buscándolo otra vez.
     */
    private fun escribir(tag: String, texto: String) {
        repeat(3) {
            val campo = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            assertNotNull("No se ve el campo $tag", campo)
            campo!!.click()
            campo.text = texto
            if (device.wait(Until.hasObject(By.res(tag).text(texto)), 1_500)) return
        }
        assertTrue(
            "El campo $tag no aceptó el texto antes de girar: el test no probaría nada",
            device.wait(Until.hasObject(By.res(tag).text(texto)), 3_000)
        )
    }

    private fun girar() {
        device.setOrientationLeft()
        waitFor(ROTATION_SETTLE)
    }

    private fun textoTrasGirar(tag: String): String? =
        device.wait(Until.findObject(By.res(tag)), TIMEOUT)?.text

    @Test
    fun crearMarcador_alGirarConservaLoEscrito() {
        launchAppAuthenticated()
        abrirTodos()
        assertNotNull("No se ve el FAB", device.wait(Until.findObject(By.res("bm_fab_add")), TIMEOUT))
        device.findObject(By.res("bm_fab_add"))?.click()

        escribir("bm_dlg_create_bookmark_url", "qa.example.invalid/giro")
        escribir("bm_dlg_create_bookmark_title", "QA_Giro")
        girar()
        takeScreenshot("bm_crear_tras_girar")

        assertEquals(
            "La URL escrita se perdió al girar",
            "qa.example.invalid/giro",
            textoTrasGirar("bm_dlg_create_bookmark_url")
        )
        assertEquals("El título escrito se perdió al girar", "QA_Giro", textoTrasGirar("bm_dlg_create_bookmark_title"))

        device.findObject(By.res("bm_dlg_create_bookmark_cancel"))?.click()
    }

    // El título y no la descripción: en horizontal el diálogo tiene tope de alto y la descripción queda
    // fuera de la vista, donde UiAutomator no la encuentra aunque el diálogo siga abierto.
    @Test
    fun editarMarcador_alGirarSigueAbiertoConLoEscrito() {
        launchAppAuthenticated()
        abrirTodos()
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW_MENU)).isEmpty()) {
            waitFor(500)
        }
        device.findObject(By.res(ROW_MENU))?.click()
        assertNotNull("No se ve 'Edit' en el menú", device.wait(Until.findObject(By.res("bm_action_edit")), TIMEOUT))
        device.findObject(By.res("bm_action_edit"))?.click()

        escribir("bm_dlg_edit_bookmark_title", "QA_escrito_antes_de_girar")
        girar()
        takeScreenshot("bm_editar_tras_girar")

        assertEquals(
            "Al girar, el diálogo de editar se cerró o volvió sin lo escrito",
            "QA_escrito_antes_de_girar",
            textoTrasGirar("bm_dlg_edit_bookmark_title")
        )

        device.findObject(By.res("bm_dlg_edit_bookmark_cancel"))?.click()
    }
}
