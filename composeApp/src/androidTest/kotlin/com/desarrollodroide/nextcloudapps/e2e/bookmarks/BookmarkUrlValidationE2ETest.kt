package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * QA17-05-03 — la URL que se guarda desde la hoja «Bookmark Details» y desde «Add Bookmark».
 *
 * QA-A3-06 arregló el diálogo de editar, pero la hoja tiene su propio «Save Changes» y seguía mandando
 * lo escrito tal cual. Medido el 2026-09-18: con «qa example» la hoja salía del modo edición —lo
 * escrito, perdido— y la lista de detrás se cambiaba por «Something went wrong / Failed to update
 * bookmark: Invalid URL format».
 *
 * «Add Bookmark» tenía su propio validador (bastaba un punto): «qa example dos» salía como «https://qa
 * example dos», la app decía «Bookmark created» y el servidor lo rechazaba («Invalid URL»), así que se
 * quedaba pendiente para siempre sin llegar nunca.
 *
 * La hoja es un `ModalBottomSheet` (raíz propia, sin `testTag` alcanzables): se busca por texto.
 * Ninguno de los dos tests cambia el servidor: el primero no llega a guardar y el segundo guarda la
 * misma URL sin el esquema, que tras completarse es la que ya tenía.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkUrlValidationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        val ROW_MENU: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_menu_\\d+")
        const val ERROR = "Failed to update bookmark"
    }

    /** Abre la hoja del primer marcador en modo edición y devuelve el campo URL. */
    private fun abrirHojaEditando(): UiObject2 {
        launchAppAuthenticated()
        assertNotNull(device.wait(Until.findObject(By.res("home_tile_bookmarks")), TIMEOUT))
        device.findObject(By.res("home_tile_bookmarks"))?.click()
        assertNotNull(device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT))
        device.findObject(By.res("bm_filter_all"))?.click()
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW_MENU)).isEmpty()) {
            waitFor(500)
        }
        // En una instalación recién hecha la lista se recompone varias veces mientras llega la
        // primera sincronización y el toque en el ⋮ puede caer en una fila que ya no está.
        for (intento in 1..3) {
            device.findObject(By.res(ROW_MENU))?.click()
            if (device.wait(Until.hasObject(By.res("bm_action_details")), 4_000)) break
        }
        assertNotNull("No se abrió el menú del marcador", device.wait(Until.findObject(By.res("bm_action_details")), TIMEOUT))
        device.findObject(By.res("bm_action_details"))?.click()
        assertNotNull("No se abrió la hoja", device.wait(Until.findObject(By.desc("Edit")), TIMEOUT))
        device.findObject(By.desc("Edit"))?.click()
        val campo = device.wait(
            Until.findObject(By.clazz("android.widget.EditText").textStartsWith("http")),
            TIMEOUT
        )
        assertNotNull("No se ve el campo URL de la hoja en modo edición", campo)
        return campo!!
    }

    /**
     * `UiObject2.setText` no cuaja en los campos de la hoja (al tocar sube el teclado y la hoja se
     * recompone): se borra y se escribe con el teclado, como haría una persona.
     */
    private fun reemplazar(campo: UiObject2, texto: String) {
        val largo = campo.text.length
        campo.click()
        waitFor(500)
        device.executeShellCommand("input keyevent KEYCODE_MOVE_END")
        device.executeShellCommand("input keyevent " + List(largo + 5) { "KEYCODE_DEL" }.joinToString(" "))
        device.executeShellCommand("input text " + texto.replace(" ", "%s"))
        assertTrue(
            "El campo no aceptó '$texto': el test no probaría nada",
            device.wait(Until.hasObject(By.clazz("android.widget.EditText").text(texto)), 3_000)
        )
    }

    private fun pulsarGuardar() {
        repeat(3) {
            device.findObject(By.text("Save Changes"))?.let { it.click(); return }
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 20)
            waitFor(500)
        }
        throw AssertionError("No se encuentra «Save Changes» en la hoja")
    }

    @Test
    fun hoja_urlInvalida_seQuedaEditandoConLoEscrito() {
        reemplazar(abrirHojaEditando(), "qa example")
        pulsarGuardar()
        waitFor(2_000)
        takeScreenshot("bm_hoja_url_invalida")

        assertTrue(
            "La hoja salió del modo edición y lo escrito se perdió",
            device.hasObject(By.clazz("android.widget.EditText").text("qa example"))
        )
    }

    @Test
    fun hoja_urlSinEsquema_seCompletaYGuarda() {
        // La pareja: sin ella, una hoja que no guardara NUNCA pasaría el test de arriba.
        val campo = abrirHojaEditando()
        val original = campo.text
        val sinEsquema = original.substringAfter("://")
        reemplazar(campo, sinEsquema)
        pulsarGuardar()
        waitFor(2_000)
        takeScreenshot("bm_hoja_url_sin_esquema")

        assertFalse("La hoja sigue en modo edición tras guardar una URL válida", device.hasObject(By.text("Save Changes")))
        // El error no sale en la hoja sino en la lista de detrás, que la hoja tapa: hay que cerrarla.
        device.pressBack()
        waitFor(1_500)
        takeScreenshot("bm_hoja_url_sin_esquema_lista")
        assertFalse("'$sinEsquema' no se completó con el esquema: '$ERROR'", device.hasObject(By.textContains(ERROR)))
    }

    @Test
    fun crear_urlConEspacios_elDialogoSeQuedaAbiertoConLoEscrito() {
        // Sin pareja que cree de verdad: crearía un marcador en la cuenta de pruebas. Que una URL buena
        // se acepte lo cubre `EditBookmarkUrlTest` sobre la misma función, `normalizarUrl`.
        launchAppAuthenticated()
        assertNotNull(device.wait(Until.findObject(By.res("home_tile_bookmarks")), TIMEOUT))
        device.findObject(By.res("home_tile_bookmarks"))?.click()
        assertNotNull(device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT))
        device.findObject(By.res("bm_filter_all"))?.click()
        assertNotNull("No se ve el FAB", device.wait(Until.findObject(By.res("bm_fab_add")), TIMEOUT))
        device.findObject(By.res("bm_fab_add"))?.click()

        val campo = device.wait(Until.findObject(By.res("bm_dlg_create_bookmark_url")), TIMEOUT)
        assertNotNull("No se abrió «Add Bookmark»", campo)
        reemplazar(campo!!, "qa example dos")
        device.findObject(By.text("Add"))?.click()
        waitFor(2_000)
        takeScreenshot("bm_crear_url_con_espacios")

        assertTrue(
            "«Add Bookmark» aceptó una URL con espacios: el servidor la rechaza y se queda pendiente",
            device.hasObject(By.res("bm_dlg_create_bookmark_url").text("qa example dos"))
        )
        device.findObject(By.res("bm_dlg_create_bookmark_cancel"))?.click()
    }
}
