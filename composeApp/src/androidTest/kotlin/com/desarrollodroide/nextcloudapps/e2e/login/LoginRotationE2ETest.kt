package com.desarrollodroide.nextcloudapps.e2e.login

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `ROT-01` — girar el teléfono en el **login** no puede borrar el formulario.
 *
 * ## Por qué existe
 *
 * Lo reportó el usuario («apunta el tema de las rotaciones, sobre todo la pantalla de login en
 * teléfono»). Reproducido en el emulador el 2026-08-19: se escribía el servidor, se giraba, y el
 * campo volvía al *placeholder*. El mecanismo eran tres piezas a la vez:
 *
 * 1. el manifest no declara `configChanges`, así que al girar **se recrea la Activity**;
 * 2. `LoginViewModel` estaba registrado como `factory`, o sea instancia nueva en cada petición;
 * 3. la pantalla lo pedía con `koinInject()` y no con `koinViewModel()`, así que **no colgaba del
 *    `ViewModelStore`** y moría con la Activity.
 *
 * Todo el formulario vive en el ViewModel (`loginFormState`, `manualLoginState`), de modo que se
 * perdían URL, usuario, contraseña y «remember me» — y con ellos el `pollingJob` de un login web a
 * medias. El arreglo es registrar el ViewModel con `viewModel { }` y pedirlo con `koinViewModel()`.
 *
 * ## El oráculo
 *
 * Se compara el texto del campo **antes y después** de girar, no contra una constante: lo que
 * importa es que sobreviva lo que el usuario escribió. Y la rotación se comprueba de verdad — un
 * `settings put system user_rotation` que no llega a rotar deja el test en verde sin haber probado
 * nada, que es exactamente como este fallo se había estado escapando.
 *
 * Filas `ROT-01` y `ROT-03` de `docs/testplans/SETTINGS_LOGIN_HOME.md §4.1.1`.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LoginRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 8_000L
        const val SERVER = "rot01.example.org"
        const val USER = "qa-rot-user"
        const val EDIT_TEXT = "android.widget.EditText"
    }

    @After
    fun restoreOrientation() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /** El primer `EditText` de la pantalla; en el login es siempre el de la URL del servidor. */
    private fun serverField(): UiObject2? =
        device.wait(Until.findObject(By.clazz(EDIT_TEXT)), TIMEOUT)

    private fun rotateToLandscape() {
        val before = device.displayWidth
        device.setOrientationLeft()
        device.waitForIdle(TIMEOUT)
        // Sin esta comprobación el test valdría poco: si el emulador ignora la rotación, todo
        // «sobrevive» porque no ha pasado nada. Se exige que el ancho cambie de verdad.
        assertNotEquals(
            "La pantalla no llegó a girar (ancho $before antes y después), así que el test no " +
                "ha probado nada",
            before.toLong(),
            device.displayWidth.toLong()
        )
    }

    @Test
    fun login_alGirar_conservaLaUrlDelServidor() {
        launchAppLoggedOut()

        val field = serverField()
        assertNotNull("No aparece el campo de servidor en el login", field)
        field!!.text = SERVER
        waitFor(1_000)
        assertEquals("El campo no llegó a aceptar el texto", SERVER, serverField()?.text)

        rotateToLandscape()
        takeScreenshot("rot01_login_landscape")

        assertEquals(
            "ROT-01: al girar se perdió la URL escrita. El LoginViewModel no está sobreviviendo " +
                "a que se recree la Activity (¿vuelve a ser `factory` + `koinInject()`?)",
            SERVER,
            serverField()?.text
        )
    }

    @Test
    fun login_alGirar_conservaLaHojaDeCredenciales() {
        launchAppLoggedOut()

        serverField()?.text = SERVER
        waitFor(500)

        val openSheet = device.wait(Until.findObject(By.text("Login with Credentials")), TIMEOUT)
        assertNotNull("No se ve la entrada a la hoja de credenciales", openSheet)
        openSheet!!.click()
        waitFor(1_500)

        // Dentro de la hoja el primer EditText es el usuario. La contraseña no se comprueba: el
        // campo la enmascara y su `text` son puntos, así que no distinguiría «se conservó» de
        // «se rellenó otra cosa del mismo largo».
        val username = device.wait(Until.findObject(By.clazz(EDIT_TEXT)), TIMEOUT)
        assertNotNull("No aparecen los campos de la hoja de credenciales", username)
        username!!.text = USER
        waitFor(500)

        rotateToLandscape()
        takeScreenshot("rot01_credenciales_landscape")

        assertNotNull(
            "ROT-01: al girar se cerró la hoja de credenciales (vive en `manualLoginState`, " +
                "dentro del ViewModel)",
            device.wait(Until.findObject(By.text("Remember username and server")), TIMEOUT)
        )
        assertEquals(
            "ROT-01: al girar se perdió el usuario escrito",
            USER,
            device.findObject(By.clazz(EDIT_TEXT))?.text
        )
    }
}
