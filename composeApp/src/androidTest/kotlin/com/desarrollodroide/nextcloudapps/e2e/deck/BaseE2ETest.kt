package com.desarrollodroide.nextcloudapps.e2e.deck

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import java.io.File

/**
 * Base class for E2E tests.
 * Provides common setup/teardown and utility methods.
 */
@RunWith(AndroidJUnit4::class)
abstract class BaseE2ETest {

    protected lateinit var scenario: ActivityScenario<MainActivity>
    protected lateinit var device: UiDevice

    @Before
    open fun setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        // Ensure we start with a clean state
        if (!E2ETestConfig.isConfigured) {
            throw IllegalStateException(
                "E2E test credentials not configured. " +
                "Please create e2e.properties file with E2E_SERVER_URL, E2E_USERNAME, and E2E_APP_PASSWORD"
            )
        }
    }

    @After
    open fun tearDown() {
        // Ensure network is restored after each test
        NetworkHelper.goOnline()

        if (::scenario.isInitialized) {
            scenario.close()
        }
    }

    /**
     * Launches the app with an authenticated session already injected.
     * Use this for tests that don't need to test the login flow.
     *
     * @param account cuál de las cuentas de test. Por defecto la **A** (dueña). Los tests de
     *   carpetas compartidas pasan [E2ETestConfig.accountB] / [E2ETestConfig.accountC], pero como
     *   la app sólo guarda una sesión, un device = una cuenta: ver `docs/testplans/README.md` §6.
     */
    protected fun launchAppAuthenticated(
        account: E2ETestConfig.Account = E2ETestConfig.accountA
    ) {
        AuthHelper.injectAuthenticatedSession(account)
        launchApp()
    }

    /**
     * Launches the app without any session (logged out state).
     * Use this for tests that need to verify the login flow.
     */
    protected fun launchAppLoggedOut() {
        AuthHelper.clearSession()
        launchApp()
    }

    /**
     * Launches the MainActivity.
     */
    protected fun launchApp() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        scenario = ActivityScenario.launch(intent)

        // Wait for the app to fully load
        Thread.sleep(2000)

        dismissCompatDialog()
    }

    /**
     * Quita el aviso del sistema **«Android App Compatibility»** («This app isn't 16 KB
     * compatible…»), que en los emuladores de página de 16 KB —el `Resizable_Experimental`, que es
     * el nuestro— sale ENCIMA de la app en el primer arranque después de instalarla.
     *
     * Sin esto, UiAutomator ve el diálogo y no la app: el `click` sobre «Deck» no llega a ninguna
     * parte y **todos** los tests de la clase fallan con «no existe el tablero», que es idéntico a
     * un fallo de verdad. Nos costó una pasada entera el 2026-09-08.
     */
    protected fun dismissCompatDialog() {
        val boton = device.wait(Until.findObject(By.text("Don't Show Again")), 2_000)
            ?: device.findObject(By.text("OK").hasAncestor(By.textContains("16 KB"), 5))
            ?: return
        boton.click()
        device.waitForIdle(1_000)
    }


    /**
     * Busca un tablero por nombre **bajando la lista**.
     *
     * La cuenta de pruebas acumula tableros —las propias suites dejan `OFF_*`, `REN_*`, `TWO_*`,
     * `BADGE_*`…— y los de fixture (`card_tests`, `filter_tests`) acaban por debajo del borde. Un
     * `LazyColumn` no compone lo que no se ve, así que `By.textContains` no los encuentra y el test
     * falla diciendo que el tablero **no existe** cuando está perfectamente en el servidor.
     *
     * Es el fallo más caro que teníamos: **41 de los 51** de la pasada completa del 2026-08-20
     * eran esto, repartidos por seis clases.
     */
    /**
     * ¿Existe ya el tablero sembrado? Con los datos recién borrados la lista llega del primer sync
     * unos segundos después de entrar en Deck, y mirar a los 500 ms decía «no» siempre: cada test
     * creaba otro `stack_tests` y el servidor acumuló decenas (2026-10-08). Espera a que aparezca
     * y sólo después lo busca bajando por la lista.
     */
    protected fun seededBoardExists(boardName: String, timeoutMs: Long = 20_000L): Boolean {
        if (device.wait(Until.hasObject(By.textContains(boardName)), timeoutMs)) return true
        return findBoardScrolling(boardName) != null
    }

    protected fun findBoardScrolling(boardName: String, maxScrolls: Int = 12): UiObject2? =
        findScrolling(By.textContains(boardName), maxScrolls)

    /**
     * La versión general de [findBoardScrolling]: vale para tarjetas, secciones y cualquier cosa
     * dentro de una lista perezosa. Ver `docs/testplans/README.md` §1.4.
     */
    protected fun findScrolling(
        selector: androidx.test.uiautomator.BySelector,
        maxScrolls: Int = 12
    ): UiObject2? {
        device.wait(Until.findObject(selector), 3_000)?.let { return it }
        val scrollable = device.findObject(By.scrollable(true))
        repeat(maxScrolls) {
            if (scrollable == null) {
                device.swipe(
                    device.displayWidth / 2, (device.displayHeight * 0.7).toInt(),
                    device.displayWidth / 2, (device.displayHeight * 0.3).toInt(), 8
                )
            } else {
                scrollable.scroll(Direction.DOWN, 0.8f)
            }
            device.waitForIdle(1_000)
            device.findObject(selector)?.let { return it }
        }
        return null
    }



    /**
     * Pulsa el botón que confirma un `AlertDialog` y devuelve si lo encontró.
     *
     * Desde el rediseño (2026-09) los borrados que no se deshacen preguntan antes —«Delete card» en
     * el tablero, «Delete permanently?» en la papelera de Bookmarks—. Un test escrito antes pulsaba
     * la entrada del menú y seguía: el diálogo se quedaba abierto, la aserción fallaba y la basura se
     * quedaba en el servidor (y empujaba los tableros de fixture por debajo del borde, README §1.4).
     * Se busca por texto **exacto**: el título del diálogo también contiene «Delete».
     */
    protected fun confirmDialog(button: String = "Delete", timeoutMs: Long = 5_000): Boolean {
        val boton = device.wait(Until.findObject(By.text(button)), timeoutMs) ?: return false
        boton.click()
        device.waitForIdle(1_000)
        return true
    }

    /**
     * Waits for a specified duration.
     * Use sparingly - prefer UI-based waiting when possible.
     */
    protected fun waitFor(millis: Long) {
        Thread.sleep(millis)
    }

    /**
     * Takes a screenshot for debugging purposes.
     * Screenshots are saved to /sdcard/Pictures/e2e_tests/
     */
    /**
     * Cierra el teclado SÓLO si está a la vista. Los diálogos de crear lista o tablero se abren sin
     * teclado y el texto se escribe con `setText`, que no lo saca; un `pressBack()` «para esconder
     * el teclado» cerraba entonces el diálogo y la lista no llegaba a crearse. Era la causa de
     * «Stack B should exist locally» y de casi todos los rojos del antiguo `StackOfflineE2ETest`
     * (medido 2026-10-08: `mInputShown=false` con el diálogo abierto).
     */
    protected fun hideKeyboardIfShown() {
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("dumpsys input_method")
            .let { pfd -> android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() } }
        if (out.contains("mInputShown=true")) {
            device.pressBack()
        }
    }

    protected fun takeScreenshot(name: String) {
        val file = File("/sdcard/Pictures/e2e_tests/${name}_${System.currentTimeMillis()}.png")
        file.parentFile?.mkdirs()
        device.takeScreenshot(file)
    }
}
