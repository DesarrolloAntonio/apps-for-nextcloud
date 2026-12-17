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
 * Create, rename and trash a folder.
 *
 * ## The oracle
 *
 * Double: what the screen shows **and** what the server returns. The screen alone would let a folder through
 * that is drawn but never gets created; the server alone would not tell a UI fix from a backend one. On delete
 * it also checks that the folder shows up in the **trash**, which is what the server really does and what the
 * dialog promises.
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

    private val created = mutableListOf<String>()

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

    /** All the titles of the live tree (or of the trash), flattened. */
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

    /** What is done shows on the screen at once, and the server can take a while to have it. */
    private fun waitForServer(timeoutMs: Long = 45_000, condition: (List<String>) -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition(serverFolderTitles())) return true
            Thread.sleep(1_000)
        }
        return false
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
    fun cleanUp() {
        created.forEach { title ->
            runCatching { folderIdByTitle(title)?.let { api("DELETE", "/folder/$it") } }
        }
        created.clear()
    }

    private fun openBookmarks() {
        launchAppAuthenticated()
        assertNotNull(
            "The Bookmarks tile is not visible on Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        // The section is drawn as "FOLDERS" (SectionLabel) and UiAutomator is case sensitive.
        device.wait(Until.findObject(By.text(Pattern.compile("(?i).*folders.*"))), LIST_TIMEOUT)
    }

    /** Scrolls the sidebar until something is found, because `LazyColumn` does not compose what is not visible. */
    private fun findScrolling(selector: androidx.test.uiautomator.BySelector): UiObject2? {
        device.wait(Until.findObject(selector), 3_000)?.let { return it }
        repeat(20) {
            // Slowly: thrown, the list goes past what is being looked for.
            device.swipe(
                device.displayWidth / 2, (device.displayHeight * 0.75).toInt(),
                device.displayWidth / 2, (device.displayHeight * 0.45).toInt(), 60
            )
            device.waitForIdle(1_000)
            device.findObject(selector)?.let { return it }
        }
        return null
    }

    private fun createFolder(name: String) {
        created += name
        // The "+" does not open the dialog: it opens a menu with *New bookmark* / *New folder*.
        val button = findScrolling(By.res(NEW_FOLDER))
        assertNotNull("The new folder button is not visible ($NEW_FOLDER)", button)
        device.findObject(By.res(NEW_FOLDER))?.click()

        val menuEntry = device.wait(Until.findObject(By.text("New folder")), TIMEOUT)
        assertNotNull("The \"+\" did not open the menu with *New folder*", menuEntry)
        device.findObject(By.text("New folder"))?.click()

        val field = device.wait(Until.findObject(By.res(NAME_FIELD)), TIMEOUT)
        assertNotNull("The new folder dialog does not show up", field)
        field!!.text = name
        device.findObject(By.res(CREATE_CONFIRM))?.click()
        device.waitForIdle(2_000)
    }

    @Test
    fun fld03_createFolder_showsOnScreenAndOnTheServer() {
        val name = "QA_FLD_${System.currentTimeMillis() % 100000}"
        openBookmarks()
        createFolder(name)
        takeScreenshot("fld03_created")

        assertNotNull(
            "The newly created folder is not in the sidebar",
            findScrolling(By.textContains(name))
        )
        assertTrue(
            "The folder is drawn but the server does not have it",
            waitForServer { name in it }
        )
    }

    @Test
    fun fld04_renameFolder_changesTheNameInBothPlaces() {
        val name = "QA_FLD_${System.currentTimeMillis() % 100000}"
        val renamed = "${name}_EDIT"
        openBookmarks()
        createFolder(name)
        created += renamed

        assertTrue("The folder was never created, the rename proves nothing", waitForServer { name in it })
        val id = folderIdByTitle(name)

        assertNotNull("The folder menu does not show up", findScrolling(By.res("bm_folder_menu_$id")))
        device.findObject(By.res("bm_folder_menu_$id"))?.click()
        device.wait(Until.findObject(By.text("Rename")), TIMEOUT)?.click()

        val field = device.wait(Until.findObject(By.res(RENAME_FIELD)), TIMEOUT)
        assertNotNull("The rename dialog does not show up", field)
        field!!.text = renamed
        device.findObject(By.res(RENAME_CONFIRM))?.click()
        device.waitForIdle(2_000)
        takeScreenshot("fld04_renamed")

        assertNotNull("The new name does not show up", findScrolling(By.textContains(renamed)))
        assertTrue("The server still has the old name", waitForServer { renamed in it && name !in it })
    }

    @Test
    fun fld05_deleteFolder_sendsItToTheTrash() {
        val name = "QA_FLD_${System.currentTimeMillis() % 100000}"
        openBookmarks()
        createFolder(name)
        assertTrue("The folder was never created", waitForServer { name in it })
        val id = folderIdByTitle(name)

        assertNotNull("The folder menu does not show up", findScrolling(By.res("bm_folder_menu_$id")))
        device.findObject(By.res("bm_folder_menu_$id"))?.click()
        device.wait(Until.findObject(By.text("Delete")), TIMEOUT)?.click()
        device.wait(Until.findObject(By.res(DELETE_CONFIRM)), TIMEOUT)?.click()
        device.waitForIdle(2_000)
        takeScreenshot("fld05_deleted")

        assertTrue("The server still returns the folder in the live tree", waitForServer { name !in it })
        // What the server really does: it does NOT destroy it, it sends it to the trash. The dialog
        // promises that and this checks it is true.
        assertEquals(
            "The folder is not in the trash: the dialog promises it can be restored",
            true,
            serverFolderTitles("/folder/deleted").contains(name)
        )
    }
}
