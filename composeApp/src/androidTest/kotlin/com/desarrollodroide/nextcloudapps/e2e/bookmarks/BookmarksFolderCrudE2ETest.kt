package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import java.util.regex.Pattern
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * `FLD-03` / `FLD-04` / `FLD-05` — crear, renombrar y mandar a la papelera una carpeta.
 *
 * ## Por qué existe
 *
 * Porque no había nada. De los 351 escenarios de los cinco planes, 348 estaban sin verificar el
 * 2026-08-20, y las carpetas de Bookmarks —crear, renombrar, mover, borrar— eran de ellos. El
 * usuario se topó con el borrado antes que ningún test.
 *
 * ## El oráculo
 *
 * Doble: lo que enseña la pantalla **y** lo que devuelve el servidor. Sólo la pantalla dejaría
 * pasar una carpeta que se pinta pero no llega a crearse; sólo el servidor no distinguiría un
 * arreglo de la UI de uno del backend. Al borrar, además, se comprueba que la carpeta aparece en
 * la **papelera** — que es lo que de verdad hace el servidor, medido el 2026-08-20, y lo que el
 * diálogo promete desde entonces.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarksFolderCrudE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"
        const val NEW_FOLDER = "bm_new_folder"
        const val NAME_FIELD = "bm_dlg_create_folder_name"
        const val CREATE_CONFIRM = "bm_dlg_create_folder_confirm"
        const val RENAME_FIELD = "bm_dlg_rename_folder_name"
        const val RENAME_CONFIRM = "bm_dlg_rename_folder_confirm"
        const val DELETE_CONFIRM = "bm_dlg_delete_folder_confirm"
    }

    private val creadas = mutableListOf<String>()

    private val apiBase: String
        get() = E2ETestConfig.serverUrl.trimEnd('/') + "/index.php/apps/bookmarks/public/rest/v2"

    private fun api(method: String, path: String): String {
        val conn = (URL(apiBase + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            val raw = "${E2ETestConfig.accountA.username}:${E2ETestConfig.accountA.appPassword}"
            setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString(raw.toByteArray()))
            setRequestProperty("OCS-APIRequest", "true")
            connectTimeout = 20_000
            readTimeout = 20_000
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    /** Todos los títulos del árbol vivo (o de la papelera), aplanados. */
    private fun serverFolderTitles(path: String = "/folder"): List<String> {
        val out = mutableListOf<String>()
        fun walk(arr: JSONArray) {
            for (i in 0 until arr.length()) {
                val f = arr.getJSONObject(i)
                out += f.getString("title")
                f.optJSONArray("children")?.let(::walk)
            }
        }
        walk(JSONObject(api("GET", path)).getJSONArray("data"))
        return out
    }

    private fun folderIdByTitle(title: String): Int? {
        var found: Int? = null
        fun walk(arr: JSONArray) {
            for (i in 0 until arr.length()) {
                val f = arr.getJSONObject(i)
                if (f.getString("title") == title) found = f.getInt("id")
                f.optJSONArray("children")?.let(::walk)
            }
        }
        walk(JSONObject(api("GET", "/folder")).getJSONArray("data"))
        return found
    }

    @After
    fun limpiar() {
        creadas.forEach { titulo ->
            runCatching { folderIdByTitle(titulo)?.let { api("DELETE", "/folder/$it") } }
        }
        creadas.clear()
    }

    private fun openBookmarks() {
        launchAppAuthenticated()
        assertNotNull(
            "No se ve la baldosa de Bookmarks en Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        // La sección se pinta «FOLDERS» (SectionLabel) y UiAutomator distingue mayúsculas.
        device.wait(Until.findObject(By.text(Pattern.compile("(?i).*folders.*"))), LIST_TIMEOUT)
    }

    /** Baja la barra lateral hasta encontrar algo, porque `LazyColumn` no compone lo que no se ve. */
    private fun findScrolling(selector: androidx.test.uiautomator.BySelector): UiObject2? {
        device.wait(Until.findObject(selector), 3_000)?.let { return it }
        repeat(10) {
            device.swipe(
                device.displayWidth / 2, (device.displayHeight * 0.75).toInt(),
                device.displayWidth / 2, (device.displayHeight * 0.35).toInt(), 8
            )
            device.waitForIdle(1_000)
            device.findObject(selector)?.let { return it }
        }
        return null
    }

    private fun crearCarpeta(nombre: String) {
        creadas += nombre
        // El «+» no abre el diálogo: abre un menú con *New bookmark* / *New folder*. Buscarlo por
        // su tag y esperar el diálogo directamente fallaba con «no sale el diálogo», que suena a
        // bug de la app y era del test.
        val boton = findScrolling(By.res(NEW_FOLDER))
        assertNotNull("No se ve el botón de nueva carpeta ($NEW_FOLDER)", boton)
        device.findObject(By.res(NEW_FOLDER))?.click()

        val entradaMenu = device.wait(Until.findObject(By.text("New folder")), TIMEOUT)
        assertNotNull("El «+» no abrió el menú con *New folder*", entradaMenu)
        device.findObject(By.text("New folder"))?.click()

        val campo = device.wait(Until.findObject(By.res(NAME_FIELD)), TIMEOUT)
        assertNotNull("No sale el diálogo de nueva carpeta", campo)
        campo!!.text = nombre
        device.findObject(By.res(CREATE_CONFIRM))?.click()
        device.waitForIdle(2_000)
    }

    @Test
    fun fld03_crearCarpeta_apareceEnPantallaYEnElServidor() {
        val nombre = "QA_FLD_${System.currentTimeMillis() % 100000}"
        openBookmarks()
        crearCarpeta(nombre)
        takeScreenshot("fld03_creada")

        assertNotNull(
            "La carpeta recién creada no aparece en la barra lateral",
            findScrolling(By.textContains(nombre))
        )
        assertTrue(
            "La carpeta se pinta pero el servidor no la tiene",
            serverFolderTitles().contains(nombre)
        )
    }

    @Test
    fun fld04_renombrarCarpeta_cambiaElNombreEnLasDosPartes() {
        val nombre = "QA_FLD_${System.currentTimeMillis() % 100000}"
        val nuevo = "${nombre}_EDIT"
        openBookmarks()
        crearCarpeta(nombre)
        creadas += nuevo

        val id = folderIdByTitle(nombre)
        assertNotNull("La carpeta no llegó a crearse, el renombrado no prueba nada", id)

        assertNotNull("No aparece el menú de la carpeta", findScrolling(By.res("bm_folder_menu_$id")))
        device.findObject(By.res("bm_folder_menu_$id"))?.click()
        device.wait(Until.findObject(By.text("Rename")), TIMEOUT)?.click()

        val campo = device.wait(Until.findObject(By.res(RENAME_FIELD)), TIMEOUT)
        assertNotNull("No sale el diálogo de renombrar", campo)
        campo!!.text = nuevo
        device.findObject(By.res(RENAME_CONFIRM))?.click()
        device.waitForIdle(2_000)
        takeScreenshot("fld04_renombrada")

        assertNotNull("El nombre nuevo no aparece", findScrolling(By.textContains(nuevo)))
        val titulos = serverFolderTitles()
        assertTrue("El servidor sigue con el nombre viejo", titulos.contains(nuevo))
        assertTrue("El nombre viejo sigue en el servidor", !titulos.contains(nombre))
    }

    @Test
    fun fld05_borrarCarpeta_laMandaALaPapelera() {
        val nombre = "QA_FLD_${System.currentTimeMillis() % 100000}"
        openBookmarks()
        crearCarpeta(nombre)
        val id = folderIdByTitle(nombre)
        assertNotNull("La carpeta no llegó a crearse", id)

        assertNotNull("No aparece el menú de la carpeta", findScrolling(By.res("bm_folder_menu_$id")))
        device.findObject(By.res("bm_folder_menu_$id"))?.click()
        device.wait(Until.findObject(By.text("Delete")), TIMEOUT)?.click()
        device.wait(Until.findObject(By.res(DELETE_CONFIRM)), TIMEOUT)?.click()
        device.waitForIdle(2_000)
        takeScreenshot("fld05_borrada")

        assertTrue(
            "El servidor sigue devolviendo la carpeta en el árbol vivo",
            !serverFolderTitles().contains(nombre)
        )
        // Lo que de verdad hace el servidor: NO la destruye, la manda a la papelera. El diálogo lo
        // promete desde el 2026-08-20 y aquí se comprueba que es verdad.
        assertEquals(
            "La carpeta no está en la papelera: el diálogo promete que se puede restaurar",
            true,
            serverFolderTitles("/folder/deleted").contains(nombre)
        )
    }
}
