package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `ABS-05` / `ABS-05c` — el menú ⋮ de las tarjetas de *Upcoming cards*.
 *
 * ## De dónde sale
 *
 * La app pintaba ahí un ⋮ con `onClick = { /* TODO: Card options */ }`: se veía, se pulsaba y no
 * pasaba nada. No lo cazó ningún test porque los catálogos se derivan del ViewModel, y un botón
 * cuyo handler es un `TODO` no tiene método que enumerar.
 *
 * Qué debía hacer lo dijo **la web**, no yo: en `/index.php/apps/deck/upcoming` cada tarjeta tiene
 * menú con 8 acciones activas. Es la regla del proyecto: ante la duda sobre qué debe hacer la app,
 * manda la web de Nextcloud.
 *
 * ## Qué comprueba
 *
 * Que el ⋮ **abre** y que trae las entradas que trae la web. Ojo con el oráculo: comprobar sólo
 * «el menú aparece» dejaría pasar exactamente el bug original si alguien volviera a dejar una
 * entrada sin cablear, así que se exige la lista completa.
 *
 * *Change card color* no se pide: no existe en la app en ningún sitio, ni en tableros. Es
 * `DECK-COLOR-01`, y va aparte.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class UpcomingCardsMenuE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L

        const val HOME_TILE_DECK = "home_tile_deck"
        const val UPCOMING_ENTRY = "deck_upcoming_entry"
        const val CARD_MENU = "deck_card_menu"

        /** Las entradas que la web ofrece y la app debe cablear. */
        val EXPECTED_ITEMS = listOf(
            "deck_card_menu_card_details",
            "deck_card_menu_edit_title",
            "deck_card_menu_assign_to_me",
            "deck_card_menu_mark_as_done",
            "deck_card_menu_move_copy_card",
            "deck_card_menu_archive_card",
            "deck_card_menu_delete_card"
        )
    }

    private fun openUpcoming() {
        assertNotNull(
            "No se ve la baldosa de Deck en Home ($HOME_TILE_DECK). Si tampoco aparece ningún " +
                "otro identificador, sospechar de testTagsAsResourceId en MainActivity.",
            device.wait(Until.findObject(By.res(HOME_TILE_DECK)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_DECK))?.click()

        assertNotNull(
            "No se ve la entrada de 'Upcoming cards' en la lista de tableros",
            device.wait(Until.findObject(By.res(UPCOMING_ENTRY)), LIST_TIMEOUT)
        )
        device.findObject(By.res(UPCOMING_ENTRY))?.click()
    }

    /** Espera a que aparezca al menos un ⋮, o sea a que la lista traiga tarjetas. */
    private fun waitForCards(): Boolean {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            if (device.findObjects(By.res(CARD_MENU)).isNotEmpty()) return true
            waitFor(500)
        }
        return false
    }

    @Test
    fun upcoming_elMenuDeTarjetaSeAbreYTraeLasAccionesDeLaWeb() {
        launchAppAuthenticated()
        openUpcoming()

        val hayTarjetas = waitForCards()
        // La captura va ANTES de la aserción: si no hay tarjetas, lo que interesa es ver qué
        // había en pantalla, y un assert que salta primero se la lleva por delante.
        takeScreenshot("upcoming_lista")
        assertTrue(
            "Upcoming cards no pintó ninguna tarjeta con menú. La cuenta de pruebas tiene " +
                "tarjetas con fecha (vistas en la web), así que esto es un fallo de carga.",
            hayTarjetas
        )

        // Se vuelve a buscar justo antes de pulsar: la lista se recompone al terminar de cargar y
        // la referencia anterior queda obsoleta (StaleObjectException).
        device.findObjects(By.res(CARD_MENU)).first()
        device.findObject(By.res(CARD_MENU))?.click()

        val faltan = EXPECTED_ITEMS.filter {
            device.wait(Until.findObject(By.res(it)), 2_000) == null
        }
        takeScreenshot("upcoming_menu")

        assertTrue(
            "El menú ⋮ de Upcoming cards no trae estas entradas, que la web sí tiene: $faltan",
            faltan.isEmpty()
        )
    }
}
