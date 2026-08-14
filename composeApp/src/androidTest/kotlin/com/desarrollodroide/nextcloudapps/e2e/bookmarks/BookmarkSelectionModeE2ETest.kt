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
 * `BM-BULK` — modo selección: entrar, seleccionar todo y salir.
 *
 * Es un **modo**, no una acción: la pantalla cambia de comportamiento y hay que poder volver. Los
 * fallos que esconde no son «el botón no hace nada» sino «entro y no sé salir» o «salgo y la
 * selección sigue puesta por dentro», así que cada test comprueba también el **regreso al estado
 * anterior**, no sólo la ida.
 *
 * No se ejecuta ninguna acción destructiva en lote (borrar, mover): eso toca datos reales de la
 * cuenta y va con fixture `QA_` propio, en su fila del plan. Aquí sólo el modo.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkSelectionModeE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"
        const val BULK_BAR = "bm_bulk_bar"

        val ROW: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_\\d+")
        val CHECKBOX: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_checkbox_\\d+")
    }

    private fun abrirTodos() {
        assertNotNull(
            "No se ve la baldosa de Bookmarks en Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        assertNotNull(
            "No se ve el filtro 'All bookmarks'",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()
    }

    private fun esperarFilas(): Int {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW)).isEmpty()) {
            waitFor(500)
        }
        return device.findObjects(By.res(ROW)).size
    }

    /** Entra en modo selección con pulsación larga sobre la primera fila. */
    private fun entrarEnSeleccion() {
        val filas = esperarFilas()
        assertTrue("La lista no trajo marcadores; la cuenta de pruebas tiene 9", filas > 0)

        // `longClick` sobre el objeto recién buscado: entre el wait y el gesto la lista se
        // recompone al terminar de cargar y la referencia queda obsoleta.
        device.findObject(By.res(ROW))?.longClick()

        assertNotNull(
            "La pulsación larga no abrió la barra de selección ($BULK_BAR)",
            device.wait(Until.findObject(By.res(BULK_BAR)), TIMEOUT)
        )
    }

    @Test
    fun pulsacionLarga_entraEnModoSeleccionYSePuedeSalir() {
        launchAppAuthenticated()
        abrirTodos()
        entrarEnSeleccion()
        takeScreenshot("bm_modo_seleccion")

        // Las casillas sólo existen dentro del modo: son el indicio de que el modo está activo, y
        // no basta con que aparezca la barra.
        assertTrue(
            "En modo selección cada fila debería tener casilla, y no hay ninguna",
            device.findObjects(By.res(CHECKBOX)).isNotEmpty()
        )

        assertNotNull(
            "La barra de selección no ofrece cancelar",
            device.wait(Until.findObject(By.res("bm_bulk_cancel")), TIMEOUT)
        )
        device.findObject(By.res("bm_bulk_cancel"))?.click()
        waitFor(800)

        // La vuelta, que es la mitad que de verdad se rompe.
        assertFalse(
            "Tras cancelar, la barra de selección sigue en pantalla",
            device.findObjects(By.res(BULK_BAR)).isNotEmpty()
        )
        assertFalse(
            "Tras cancelar siguen las casillas: se salió del modo sólo a medias",
            device.findObjects(By.res(CHECKBOX)).isNotEmpty()
        )
        assertTrue(
            "Tras cancelar la lista se quedó sin filas",
            device.findObjects(By.res(ROW)).isNotEmpty()
        )
    }

    @Test
    fun seleccionarTodo_marcaTodasLasFilasVisibles() {
        launchAppAuthenticated()
        abrirTodos()
        entrarEnSeleccion()

        assertNotNull(
            "La barra de selección no ofrece 'seleccionar todo'",
            device.wait(Until.findObject(By.res("bm_bulk_select_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_bulk_select_all"))?.click()
        waitFor(1_000)
        takeScreenshot("bm_seleccionar_todo")

        val casillas = device.findObjects(By.res(CHECKBOX))
        assertTrue("Tras 'seleccionar todo' no hay casillas en pantalla", casillas.isNotEmpty())
        // El oráculo es el estado de las casillas, no que el botón se haya podido pulsar: sin esto
        // el test pasaría aunque «seleccionar todo» no seleccionara nada.
        val sinMarcar = casillas.count { !it.isChecked }
        assertTrue(
            "Tras 'seleccionar todo' quedan $sinMarcar casillas visibles sin marcar",
            sinMarcar == 0
        )
    }
}
