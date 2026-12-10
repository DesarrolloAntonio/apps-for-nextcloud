package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * No prueba nada: **deja el device logueado** con la cuenta A de `e2e.properties`.
 *
 * Existe porque una pasada manual de QA necesita la app ya dentro, y el único camino a la caja
 * fuerte (`EncryptedSharedPreferences`) es desde dentro del proceso. `SmokeE2ETest` inyecta pero
 * **limpia al final**, así que no sirve para esto.
 *
 * ```
 * ANDROID_SERIAL=<device> ./gradlew :composeApp:connectedPlayDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=…QaLoginE2ETest
 * ```
 *
 * Con `#dejaLaSesionDeB` / `#dejaLaSesionDeC` al final del `class=` se deja el device con la cuenta
 * **B** o **C** en vez de la A, que es lo que hace falta para probar el lado DESTINATARIO de los
 * shares (A11).
 */
@RunWith(AndroidJUnit4::class)
@SmallTest
class QaLoginE2ETest {

    @Test
    fun dejaLaSesionPuesta() {
        AuthHelper.injectAuthenticatedSession()
        assertTrue("La sesión debería quedar inyectada", AuthHelper.hasActiveSession())
    }

    /**
     * La cuenta **B**, destinataria de los shares (A11). La app guarda UNA sesión, así que esto
     * **sustituye** a la A en este device: se usa en el segundo device, no en el de la campaña.
     */
    @Test
    fun dejaLaSesionDeB() {
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountB)
        assertTrue("La sesión de B debería quedar inyectada", AuthHelper.hasActiveSession())
    }

    /**
     * La cuenta **A** con una app-password que el servidor no conoce: una sesión **revocada** sin
     * tocar la de verdad, que usan todas las suites (QA17-01-11). Lo que la app tenga en Room se
     * queda; al abrir un módulo el servidor contesta 401.
     */
    @Test
    fun dejaLaSesionDeARevocada() {
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountA.copy(appPassword = "QA_revocada_inventada"))
        assertTrue("La sesión revocada debería quedar inyectada", AuthHelper.hasActiveSession())
    }

    /**
     * Una cuenta **inventada** contra el servidor falso de la campaña (`fake_server.py` en el puerto
     * 18099, alcanzado con `adb reverse`). Es para los caminos de error que no se deben provocar en
     * el NAS —p. ej. una sesión que caduca con cosas en cola (N7)—: ni el usuario ni la contraseña
     * existen en ningún sitio.
     */
    @Test
    fun dejaLaSesionFalsa() {
        AuthHelper.injectAuthenticatedSession(
            E2ETestConfig.Account(username = "qa-falso", appPassword = "QA_falsa_inventada"),
            serverUrl = "http://127.0.0.1:18099"
        )
        assertTrue("La sesión falsa debería quedar inyectada", AuthHelper.hasActiveSession())
    }

    /** La cuenta **C**, el control negativo: no se le comparte nada. */
    @Test
    fun dejaLaSesionDeC() {
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountC)
        assertTrue("La sesión de C debería quedar inyectada", AuthHelper.hasActiveSession())
    }
}
