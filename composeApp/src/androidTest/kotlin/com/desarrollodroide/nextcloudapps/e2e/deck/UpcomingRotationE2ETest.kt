package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `ROT-07` — girar en *Upcoming cards* no puede deshacer lo que el usuario plegó.
 *
 * ## De dónde sale
 *
 * Al reproducir `ROT-01` (el login) salió que el fallo no era del login: `UpcomingCardsViewModel`
 * era el otro `factory { }` que se pedía con `koinInject()`, así que tampoco colgaba del
 * `ViewModelStore` y moría con la Activity. Aquí duele el doble, porque su `init` recorre
 * **todos** los tableros para llenar la pantalla en frío (`DECK-UPCOMING-01`): cada giro repetía
 * la ronda entera contra el servidor.
 *
 * ## El oráculo
 *
 * Las secciones plegadas (`_expandedSections`). Es el único estado de esta pantalla que el usuario
 * cambia a mano y que no se puede reconstruir del servidor: si tras girar vuelven a estar todas
 * abiertas, es que hay un ViewModel nuevo. Comprobar «siguen saliendo tarjetas» no valdría —
 * volverían igual, sólo que recargadas.
 *
 * El chevron de cada cabecera se describe como `Collapse` cuando la sección está abierta y
 * `Expand` cuando está plegada, así que la aserción se lee directa.
 *
 * ## Qué se midió de verdad
 *
 * En el emulador, con el arreglo puesto: la sección sigue plegada tras girar y el giro dispara
 * **0** peticiones a la API. Revirtiéndolo: la sección se vuelve a abrir y salen **6**.
 *
 * Con el arreglo revertido este test también cae, pero **antes** —en el `assert` de plegar, no en
 * el del giro—: sin `viewModel { }` el toggle ni siquiera pliega de forma fiable. Encaja con que
 * cada recomposición pueda acabar hablándole a una instancia distinta, pero eso no está probado;
 * lo probado es el párrafo de arriba.
 *
 * Fila `ROT-07` de `docs/testplans/SETTINGS_LOGIN_HOME.md §4.1.1`.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class UpcomingRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_DECK = "home_tile_deck"
        const val UPCOMING_ENTRY = "deck_upcoming_entry"
        const val CARD_MENU = "deck_card_menu"
        const val EXPANDED = "Collapse"
        const val COLLAPSED = "Expand"
    }

    @After
    fun restoreOrientation() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    private fun openUpcoming() {
        assertNotNull(
            "No se ve la baldosa de Deck en Home ($HOME_TILE_DECK)",
            device.wait(Until.findObject(By.res(HOME_TILE_DECK)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_DECK))?.click()

        assertNotNull(
            "No se ve la entrada de 'Upcoming cards' en la lista de tableros",
            device.wait(Until.findObject(By.res(UPCOMING_ENTRY)), LIST_TIMEOUT)
        )
        device.findObject(By.res(UPCOMING_ENTRY))?.click()
    }

    /**
     * Espera a que la lista **deje de crecer**. `loadCardsOfEveryBoard` la va llenando tablero a
     * tablero, así que salir en cuanto aparece la primera tarjeta deja el test interactuando con
     * una pantalla que todavía se está recomponiendo — de ahí venían los resultados distintos
     * entre ejecuciones.
     */
    private fun waitForCardsToSettle(): Int {
        var previo = -1
        var vecesIgual = 0
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT * 2
        while (System.currentTimeMillis() < deadline) {
            val n = device.findObjects(By.res(CARD_MENU)).size
            if (n > 0 && n == previo) {
                if (++vecesIgual >= 3) return n
            } else {
                vecesIgual = 0
            }
            previo = n
            waitFor(1_000)
        }
        return maxOf(previo, 0)
    }

    @Test
    fun upcoming_alGirar_mantieneLasSeccionesPlegadas() {
        launchAppAuthenticated()
        openUpcoming()

        val tarjetasAlEntrar = waitForCardsToSettle()
        takeScreenshot("rot02_upcoming_lista")
        assertTrue(
            "Upcoming cards no pintó ninguna tarjeta, así que no hay secciones que plegar",
            tarjetasAlEntrar > 0
        )

        // El oráculo es **cuántas cabeceras quedan plegadas**. Las tarjetas visibles no sirven:
        // la sección de al lado tiene 47 y llena la pantalla igual. Y el chevron sí publica
        // `Expand` al plegarse — lo que hacía falta era esperar a que la lista dejara de crecer,
        // porque hasta entonces las cabeceras se recomponen bajo los pies del test.
        assertEquals(
            "Al entrar ya había secciones plegadas; el test parte de todas abiertas",
            0,
            device.findObjects(By.desc(COLLAPSED)).size
        )
        device.findObject(By.desc(EXPANDED))?.click()
        waitFor(1_500)
        takeScreenshot("rot02_tras_plegar")
        assertEquals(
            "Al pulsar la cabecera no se plegó la sección",
            1,
            device.findObjects(By.desc(COLLAPSED)).size
        )

        val anchoAntes = device.displayWidth
        device.setOrientationLeft()
        device.waitForIdle(TIMEOUT)
        assertNotEquals(
            "La pantalla no llegó a girar, así que el test no ha probado nada",
            anchoAntes.toLong(),
            device.displayWidth.toLong()
        )
        // Margen generoso a posta: si el ViewModel se recreara, volvería a recorrer los
        // tableros y la lista tardaría en reaparecer. Sin esperar, el test pasaría sólo porque
        // la recarga aún no había llegado.
        waitFor(8_000)
        takeScreenshot("rot02_upcoming_landscape")

        assertEquals(
            "ROT-07: al girar se volvió a abrir la sección que estaba plegada. El " +
                "UpcomingCardsViewModel no sobrevive a que se recree la Activity " +
                "(¿vuelve a ser `factory` + `koinInject()`?). Medido en el emulador: sin el " +
                "arreglo el giro dispara además 6 peticiones a la API; con él, 0.",
            1,
            device.findObjects(By.desc(COLLAPSED)).size
        )
    }
}
