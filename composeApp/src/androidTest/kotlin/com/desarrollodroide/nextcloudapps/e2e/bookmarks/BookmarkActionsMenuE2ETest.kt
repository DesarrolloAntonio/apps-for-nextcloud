package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `BM-ACT` — el menú ⋮ de un marcador y el diálogo al que lleva.
 *
 * Estas filas del plan estaban **bloqueadas sin saberlo**: los identificadores de los diálogos se
 * pusieron en la fase 0 pero no eran alcanzables, porque un `Dialog` abre su propia raíz de
 * composición y no heredaba `testTagsAsResourceId` (ver `docs/testplans/README.md §1.3`). Con eso
 * arreglado, esto ya se puede probar — y el segundo test es la prueba de que el arreglo sirve en
 * una ruta real de producto, no sólo en el canario.
 *
 * Todo por identificador: ni una cadena en inglés, ni una coordenada.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkActionsMenuE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"

        val ROW_MENU: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_menu_\\d+")

        /** Lo que ofrece el menú de un marcador **normal** (fuera de la papelera). */
        val ACTIONS_NORMALES = listOf(
            "bm_action_details",
            "bm_action_open",
            "bm_action_edit",
            "bm_action_copy",
            "bm_action_share",
            "bm_action_move",
            "bm_action_delete"
        )

        /** Sólo tienen sentido dentro de la papelera. */
        val ACTIONS_DE_PAPELERA = listOf("bm_action_restore", "bm_action_delete_forever")
    }

    /** Entra en Bookmarks y abre «All bookmarks», que es donde hay marcadores normales. */
    private fun abrirTodos() {
        assertNotNull(
            "No se ve la baldosa de Bookmarks en Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()

        // En teléfono se entra por la barra lateral: hay que elegir filtro para ver la lista.
        assertNotNull(
            "No se ve el filtro 'All bookmarks'",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()
    }

    /** Espera a que la lista traiga filas y abre el ⋮ de la primera. */
    private fun abrirMenuDelPrimero() {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW_MENU)).isEmpty()) {
            waitFor(500)
        }
        assertTrue(
            "La lista no trajo ningún marcador con menú. La cuenta de pruebas tiene 9, así que " +
                "esto es un fallo de carga, no del test.",
            device.findObjects(By.res(ROW_MENU)).isNotEmpty()
        )
        // Se vuelve a buscar justo antes de pulsar: la lista se recompone al acabar de cargar.
        device.findObject(By.res(ROW_MENU))?.click()
    }

    @Test
    fun menuDeMarcador_traeSusAccionesYNoLasDePapelera() {
        launchAppAuthenticated()
        abrirTodos()
        abrirMenuDelPrimero()
        takeScreenshot("bm_menu_acciones")

        val faltan = ACTIONS_NORMALES.filter { device.wait(Until.findObject(By.res(it)), 2_000) == null }
        assertTrue("Al menú del marcador le faltan estas acciones: $faltan", faltan.isEmpty())

        // La pareja negativa: sin esto, un menú que lo enseñara TODO pasaría el test igual.
        val sobran = ACTIONS_DE_PAPELERA.filter { device.findObjects(By.res(it)).isNotEmpty() }
        assertTrue(
            "Fuera de la papelera no deberían ofrecerse $sobran: 'Restore' y 'Delete permanently' " +
                "sólo tienen sentido sobre algo ya borrado.",
            sobran.isEmpty()
        )
    }

    @Test
    fun editar_abreElDialogoYSusCamposSonAlcanzables() {
        launchAppAuthenticated()
        abrirTodos()
        abrirMenuDelPrimero()

        assertNotNull(
            "No se ve la acción 'Edit' en el menú",
            device.wait(Until.findObject(By.res("bm_action_edit")), TIMEOUT)
        )
        device.findObject(By.res("bm_action_edit"))?.click()

        val faltan = listOf(
            "bm_dlg_edit_bookmark_url",
            "bm_dlg_edit_bookmark_title",
            "bm_dlg_edit_bookmark_cancel"
        ).filter { device.wait(Until.findObject(By.res(it)), 3_000) == null }
        takeScreenshot("bm_dialogo_editar")

        assertTrue(
            "El diálogo de editar no expone $faltan. Si faltan TODOS y en la captura el diálogo " +
                "se ve bien, es la trampa del Popup (README §1.3).",
            faltan.isEmpty()
        )

        // Cancelar no debe dejar el diálogo abierto: el test siguiente empieza desde la lista.
        device.findObject(By.res("bm_dlg_edit_bookmark_cancel"))?.click()
        waitFor(800)
        assertFalse(
            "El diálogo sigue abierto tras pulsar Cancel",
            device.findObjects(By.res("bm_dlg_edit_bookmark_url")).isNotEmpty()
        )
    }
}
