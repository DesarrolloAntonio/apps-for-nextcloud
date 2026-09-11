package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import java.util.regex.Pattern
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * `FLD-11` — lo que se puede hacer con una carpeta **compartida contigo** lo decide el servidor,
 * no el nombre del dueño.
 *
 * ## De dónde sale
 *
 * El usuario, en iOS (2026-08-20): una carpeta dentro de otra sólo ofrecía *Details*. No era un
 * botón roto — la app envolvía Select/Share/Rename/Move/Delete en un `if (esMía)`, comparando
 * `folder.userId` con el nombre de la sesión. Pero Nextcloud comparte cada carpeta con su propio
 * `canWrite`, y en la web una carpeta compartida **con escritura** se toca como cualquier otra.
 *
 * ## Por qué hacen falta las dos cuentas
 *
 * Esto no se puede probar con una sola: hace falta que **A** comparta y que **B** sea quien mira.
 * Con la cuenta A todas las carpetas son propias y el camino nuevo no se ejercita nunca — que es
 * justo por qué el fallo llegó hasta el usuario. Ver `E2ETestConfig` y `README.md` §6.
 *
 * El montaje va por API a posta: hacerlo por UI metería el flujo de compartir (otro camino, otros
 * fallos) dentro de un test que va de permisos.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SharedFolderPermissionsE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"
    }

    private var folderId: Int? = null
    private lateinit var folderTitle: String

    private val apiBase: String
        get() = E2ETestConfig.serverUrl.trimEnd('/') + "/index.php/apps/bookmarks/public/rest/v2"

    /** Llamada como la cuenta **A**, la dueña: es quien crea y quien comparte. */
    private fun apiAsOwner(method: String, path: String, form: String? = null): JSONObject {
        val conn = (URL(apiBase + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            val raw = "${E2ETestConfig.accountA.username}:${E2ETestConfig.accountA.appPassword}"
            setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString(raw.toByteArray()))
            setRequestProperty("OCS-APIRequest", "true")
            connectTimeout = 20_000
            readTimeout = 20_000
            if (form != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                OutputStreamWriter(outputStream).use { it.write(form) }
            }
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        return JSONObject(body)
    }

    /** Crea la carpeta y la comparte con **B**, con o sin permiso de escritura. */
    private fun givenFolderSharedWithB(canWrite: Boolean) {
        folderTitle = "QA_SHARED_${if (canWrite) "RW" else "RO"}_${System.currentTimeMillis() % 100000}"
        folderId = apiAsOwner("POST", "/folder", "title=$folderTitle&parent_folder=-1")
            .getJSONObject("item").getInt("id")
        apiAsOwner(
            "POST",
            "/folder/${folderId}/shares",
            "participant=${E2ETestConfig.accountB.username}&type=0" +
                "&canWrite=$canWrite&canShare=false"
        )
    }

    @After
    fun cleanUp() {
        folderId?.let { runCatching { apiAsOwner("DELETE", "/folder/$it") } }
        folderId = null
    }

    private fun openBookmarksAsB() {
        launchAppAuthenticated(E2ETestConfig.accountB)
        assertNotNull(
            "No se ve la baldosa de Bookmarks en Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        // La sección se pinta «FOLDERS» (SectionLabel) y UiAutomator distingue mayúsculas.
        device.wait(Until.findObject(By.text(Pattern.compile("(?i).*folders.*"))), LIST_TIMEOUT)
    }

    /**
     * Abre el ⋮ y devuelve los textos del menú, **reintentando** hasta que aparezca [esperando].
     *
     * Los permisos no están al abrir la pantalla: la app pregunta al servidor por cada carpeta
     * compartida y eso tarda (medido: ~15 s en la cuenta de pruebas, que arrastra once). Hasta que
     * llegan, una carpeta ajena se pinta como de sólo lectura. Sin este reintento el test leía el
     * menú antes de tiempo y fallaba con el arreglo puesto — comprobado a mano en el emulador: la
     * misma carpeta enseña Rename/Move/Delete en cuanto los permisos aterrizan.
     *
     * Para el caso de sólo lectura no hay nada que esperar (es el estado final), así que se pasa
     * `esperando = null` y se lee una vez.
     */
    private fun openFolderMenu(esperando: String? = null): List<String> {
        val menu = "bm_folder_menu_${folderId}"
        var found = device.wait(Until.findObject(By.res(menu)), TIMEOUT)
        var scrolls = 0
        while (found == null && scrolls < 10) {
            device.swipe(
                device.displayWidth / 2, (device.displayHeight * 0.75).toInt(),
                device.displayWidth / 2, (device.displayHeight * 0.35).toInt(), 8
            )
            device.waitForIdle(1_000)
            found = device.findObject(By.res(menu))
            scrolls++
        }
        assertNotNull("La carpeta compartida '$folderTitle' no aparece en la barra lateral", found)

        val deadline = System.currentTimeMillis() + 40_000
        var visto: List<String>
        while (true) {
            // `Details` está en el menú pase lo que pase (es la única entrada que sobrevive a una
            // carpeta de sólo lectura), así que sirve de señal de «el menú ya está abierto». Sin
            // esperarla se leía la pantalla de debajo y el fallo era «menú visto: [4:57]» — la
            // hora del reloj.
            device.findObject(By.res(menu))?.click()
            if (device.wait(Until.findObject(By.text("Details")), 5_000) == null) {
                device.findObject(By.res(menu))?.click()
                device.wait(Until.findObject(By.text("Details")), 5_000)
            }
            device.waitForIdle(1_000)
            visto = device.findObjects(By.clazz("android.widget.TextView")).mapNotNull { it.text }
            if (esperando == null || visto.contains(esperando)) return visto
            if (System.currentTimeMillis() > deadline) return visto
            device.pressBack() // cerrar el menú y reintentar cuando lleguen los permisos
            waitFor(3_000)
        }
    }

    @Test
    fun carpetaCompartidaConEscritura_ofreceLasAccionesDeGestion() {
        assumeTrue("Hacen falta las cuentas A y B", E2ETestConfig.hasSharingAccounts)
        givenFolderSharedWithB(canWrite = true)
        openBookmarksAsB()

        val items = openFolderMenu(esperando = "Rename")
        takeScreenshot("fld11_compartida_rw")

        val faltan = listOf("Rename", "Move", "Delete").filterNot { items.contains(it) }
        assertTrue(
            "El servidor da canWrite sobre '$folderTitle', pero el menú no ofrece $faltan. " +
                "Menú visto: $items",
            faltan.isEmpty()
        )
    }

    @Test
    fun carpetaCompartidaSinEscritura_soloLecturaYLoExplica() {
        assumeTrue("Hacen falta las cuentas A y B", E2ETestConfig.hasSharingAccounts)
        givenFolderSharedWithB(canWrite = false)
        openBookmarksAsB()

        val items = openFolderMenu()
        takeScreenshot("fld11_compartida_ro")

        val sobran = listOf("Rename", "Move", "Delete").filter { items.contains(it) }
        assertTrue(
            "Sin canWrite el servidor rechaza estas acciones, pero el menú las ofrece: $sobran",
            sobran.isEmpty()
        )
        // La otra mitad del arreglo: que se ENTIENDA. Quitar cinco entradas sin decir nada es lo
        // que hizo que esto llegara al usuario como «no hay manera».
        assertTrue(
            "El menú no explica por qué es de sólo lectura. Menú visto: $items",
            items.any { it.contains("read-only", ignoreCase = true) }
        )
    }
}
