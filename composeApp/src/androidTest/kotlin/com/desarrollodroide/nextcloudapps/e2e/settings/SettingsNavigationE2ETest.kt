package com.desarrollodroide.nextcloudapps.e2e.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `QA-A1-14` — dos toques rápidos en el ← de Settings dejaban la app **en blanco**.
 *
 * El segundo toque llegaba antes de que la pantalla se fuera, así que se ejecutaban dos
 * `popBackStack()`: el primero sacaba Settings y el segundo **a Home**, y el `NavHost` se quedaba
 * sin nada que pintar. No había forma de volver: sólo Back, que cierra la app. Medido en el
 * emulador el 2026-09-12 (el árbol quedaba en un `content` vacío).
 *
 * El test **nació en rojo**: con el código de antes, tras el doble toque no hay ninguna baldosa.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SettingsNavigationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 8_000L
    }

    @Test
    fun dobleToqueEnAtras_vuelveAHome_yNoDejaLaPantallaEnBlanco() {
        launchAppAuthenticated()

        val settings = device.wait(Until.findObject(By.res("home_settings")), TIMEOUT)
        assertNotNull("No se ve el botón de ajustes en Home", settings)
        settings.click()
        assertNotNull(
            "No se abrió Settings",
            device.wait(Until.findObject(By.text("Logout")), TIMEOUT)
        )

        val atras = device.wait(Until.findObject(By.desc("Back")), TIMEOUT)
        assertNotNull("No se ve el ← de Settings", atras)
        // Los dos toques, sin esperar entre medias: es justo la carrera que rompía la navegación.
        val (x, y) = atras.visibleCenter.let { it.x to it.y }
        device.click(x, y)
        device.click(x, y)
        device.waitForIdle(2_000)

        assertNotNull(
            "Tras el doble ← la app se quedó sin pantalla: no hay baldosas de Home",
            device.wait(Until.findObject(By.res("home_tile_deck")), TIMEOUT)
        )
    }
}
