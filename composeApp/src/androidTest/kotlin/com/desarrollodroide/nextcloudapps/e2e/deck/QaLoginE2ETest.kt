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
 * ANDROID_SERIAL=<device> ./gradlew :composeApp:connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=…QaLoginE2ETest
 * ```
 */
@RunWith(AndroidJUnit4::class)
@SmallTest
class QaLoginE2ETest {

    @Test
    fun dejaLaSesionPuesta() {
        AuthHelper.injectAuthenticatedSession()
        assertTrue("La sesión debería quedar inyectada", AuthHelper.hasActiveSession())
    }
}
