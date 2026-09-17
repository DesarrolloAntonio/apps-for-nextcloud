package com.desarrollodroide.nextcloudapps.e2e.login

import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import android.view.KeyEvent
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * QA17-01-07 — arrastrar dentro de la página del login web no puede cerrar la hoja.
 *
 * ## Por qué existe
 *
 * La hoja del Login Flow v2 es un `ModalBottomSheet` con un `WebView` dentro. Con los gestos de la
 * hoja activos, el arrastre vertical se lo quedaba la hoja: la página del NAS casi no se desplazaba
 * (en horizontal «Log in» quedaba fuera de alcance) y **arrastrar hacia abajo cerraba la hoja y
 * cancelaba el login** a mitad. Medido en el emulador el 2026-09-17 (campaña `docs/qa/2026-09-17`).
 *
 * ## El oráculo
 *
 * El título «Login to Nextcloud» sigue en pantalla después de arrastrar hacia abajo por el centro
 * de la página. Antes se comprueba que la hoja llegó a abrirse: si no, el test pasaría sin haber
 * arrastrado nada.
 *
 * Se reproduce **el estado medido**: en horizontal y con la página ya desplazada hacia abajo (con el
 * teclado, que era lo único que la movía). En vertical y con la página arriba, la hoja rota NO se
 * cerraba y el test salía verde igual: comprobado rompiendo el arreglo.
 *
 * Necesita el servidor de `e2e.properties` alcanzable desde el device (es la página de login real).
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LoginWebSheetE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 15_000L
        const val SHEET_TITLE = "Login to Nextcloud"
    }

    @After
    fun restoreOrientation() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    @Test
    fun loginWeb_arrastrarHaciaAbajoEnLaPagina_noCierraLaHoja() {
        assumeTrue("Sin servidor en e2e.properties", E2ETestConfig.serverUrl.isNotBlank())
        launchAppLoggedOut()

        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), TIMEOUT)
        assertNotNull("No aparece el campo de servidor en el login", field)
        field!!.text = E2ETestConfig.serverUrl
        // La validación en línea tiene que dar el servidor por bueno antes de habilitar Connect.
        // «Nextcloud 34.0.4»; ojo, «Nextcloud Apps» (el título) también empieza por «Nextcloud ».
        // El aviso de 16 KB del sistema puede salir ENCIMA unos segundos después de instalar, y
        // entonces UiAutomator no ve la etiqueta aunque la app ya haya validado (medido: validado en
        // 1,5 s según el log y el test esperando en vano). Se quita en cada vuelta.
        val versionDelServidor = By.text(Pattern.compile("Nextcloud \\d+(\\.\\d+)*"))
        val validado = (1..12).any {
            dismissCompatDialog()
            device.wait(Until.hasObject(versionDelServidor), 3_000)
        }
        assertTrue("El login no llegó a validar el servidor ${E2ETestConfig.serverUrl}", validado)
        // Teclado fuera sin Back: si el teclado no estaba, Back sacaría de la app y el test fallaría
        // por otra cosa.
        scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime())
        }
        waitFor(1_000)
        device.wait(Until.findObject(By.text("Connect")), TIMEOUT)!!.click()

        assertTrue(
            "La hoja del login web no llegó a abrirse, así que no se ha arrastrado nada",
            device.wait(Until.hasObject(By.text(SHEET_TITLE)), TIMEOUT)
        )
        waitFor(4_000) // que cargue la página

        val anchoAntes = device.displayWidth
        device.setOrientationLeft()
        device.waitForIdle(TIMEOUT)
        assertNotEquals("La pantalla no llegó a girar", anchoAntes.toLong(), device.displayWidth.toLong())
        assertTrue("Al girar se cerró la hoja", device.wait(Until.hasObject(By.text(SHEET_TITLE)), TIMEOUT))
        waitFor(4_000) // el WebView recarga al recrearse la Activity
        dismissCompatDialog()

        // Página abajo con el teclado, como en la medición: así el arrastre hacia abajo es un
        // «volver arriba» de la página, y es la hoja la que no debe quedárselo.
        repeat(6) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_DOWN) }
        device.pressKeyCode(KeyEvent.KEYCODE_PAGE_DOWN)
        waitFor(1_500)

        // `input swipe` y no `UiDevice.swipe`: con el segundo la hoja rota no se cerraba (medido), con
        // el primero sí, igual que el dedo.
        val x = device.displayWidth / 2
        device.executeShellCommand(
            "input swipe $x ${device.displayHeight * 40 / 100} $x ${device.displayHeight * 95 / 100} 600"
        )
        waitFor(2_000)
        takeScreenshot("qa17_01_07_tras_arrastrar")

        assertTrue(
            "QA17-01-07: arrastrar hacia abajo dentro de la página cerró la hoja del login web " +
                "(¿vuelve a tener `sheetGesturesEnabled`?)",
            device.hasObject(By.text(SHEET_TITLE))
        )
    }
}
