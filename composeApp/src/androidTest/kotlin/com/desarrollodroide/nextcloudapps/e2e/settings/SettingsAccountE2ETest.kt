package com.desarrollodroide.nextcloudapps.e2e.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `ABS-01` — la pantalla de Settings dice a qué **servidor** y con qué **usuario** estás conectado.
 *
 * ## Por qué existe
 *
 * Lo encontró el usuario mirando su Pixel, no el catálogo de tests: la sección *Account* era
 * **sólo** el botón de cerrar sesión, y la app no decía por ningún lado con qué cuenta trabajaba —
 * ni en Android ni en iOS. Los 295 escenarios de los cuatro planes no lo cubrían porque estaban
 * derivados **del código**, y eso enumera lo que la app tiene: una funcionalidad ausente no deja
 * nada que enumerar. El eje que sí lo caza está en `docs/testplans/README.md §1.1`.
 *
 * Este test es la fila `ABS-01` de `docs/testplans/SETTINGS_LOGIN_HOME.md`, y por convención del
 * arnés **nació en rojo**: antes del arreglo no existía nada que aseverar.
 *
 * ## El oráculo
 *
 * No se compara contra un texto fijo, sino contra la **sesión inyectada** ([E2ETestConfig]): lo que
 * la pantalla enseña tiene que ser el servidor y el usuario con los que se entró de verdad. Un test
 * que sólo comprobara «hay algo escrito» pasaría igual enseñando la cuenta equivocada, que es
 * justo el fallo que más duele cuando alguien tiene varias.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SettingsAccountE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 8_000L
        const val HOME_SETTINGS = "home_settings"
        const val ACCOUNT_USER = "set_account_user"
        const val ACCOUNT_SERVER = "set_account_server"
    }

    private fun openSettings() {
        assertNotNull(
            "No se ve el botón de ajustes en Home ($HOME_SETTINGS). Si tampoco aparece ningún " +
                "otro identificador, sospechar de testTagsAsResourceId en MainActivity.",
            device.wait(Until.findObject(By.res(HOME_SETTINGS)), TIMEOUT)
        )
        // Se vuelve a buscar justo antes de pulsar: entre el `wait` y el `click` la barra superior
        // puede recomponerse y el UiObject2 queda obsoleto (StaleObjectException).
        device.findObject(By.res(HOME_SETTINGS))?.click()
        device.wait(Until.findObject(By.res(ACCOUNT_USER)), TIMEOUT)
    }

    @Test
    fun settings_muestraElUsuarioConectado() {
        launchAppAuthenticated()
        openSettings()
        takeScreenshot("settings_cuenta")

        val user = device.wait(Until.findObject(By.res(ACCOUNT_USER)), TIMEOUT)
        assertNotNull("Settings no enseña ningún usuario (ABS-01)", user)

        // `displayName` puede diferir del `username`; se acepta cualquiera de los dos, pero tiene
        // que ser el de la sesión que se inyectó, no un hueco ni otra cuenta.
        val shown = user!!.text.orEmpty()
        assertTrue(
            "Settings enseña '$shown', que no corresponde al usuario conectado " +
                "'${E2ETestConfig.accountA.username}'",
            shown.contains(E2ETestConfig.accountA.username, ignoreCase = true) ||
                shown.isNotBlank() && E2ETestConfig.accountA.username.contains(shown, true)
        )
    }

    @Test
    fun settings_muestraElServidorConectado() {
        launchAppAuthenticated()
        openSettings()

        val server = device.wait(Until.findObject(By.res(ACCOUNT_SERVER)), TIMEOUT)
        assertNotNull("Settings no enseña ningún servidor (ABS-01)", server)

        // La tarjeta quita el esquema a posta (lo que el usuario reconoce es el host), así que se
        // compara contra el host, no contra la URL entera.
        val host = E2ETestConfig.serverUrl
            .removePrefix("https://")
            .removePrefix("http://")
        val shown = server!!.text.orEmpty()
        assertTrue(
            "Settings enseña el servidor '$shown' y la sesión es contra '$host'",
            shown.contains(host, ignoreCase = true)
        )
    }
}
