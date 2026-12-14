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
 * What can be done with a folder **shared with you** is decided by the server, not by the owner's
 * name.
 *
 * ## Where it comes from
 *
 * On iOS, a folder inside another one only offered *Details*. It was not a broken button: the app
 * wrapped Select/Share/Rename/Move/Delete in an `if (isMine)`, comparing `folder.userId` with the
 * session's user name. But Nextcloud shares each folder with its own `canWrite`, and on the web a
 * folder shared **with write access** is handled like any other.
 *
 * ## Why both accounts are needed
 *
 * This cannot be tested with a single account: **A** has to share and **B** has to be the one
 * looking. With account A every folder is its own and the new path is never exercised. See
 * `E2ETestConfig`.
 *
 * The setup goes through the API on purpose: doing it through the UI would bring the sharing flow
 * (another path, other failures) into a test that is about permissions.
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

    /** Call made as account **A**, the owner: it creates and shares. */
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

    /** Creates the folder and shares it with **B**, with or without write permission. */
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
            "The Bookmarks tile is not visible on Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        // The section is drawn as "FOLDERS" (SectionLabel) and UiAutomator is case sensitive.
        device.wait(Until.findObject(By.text(Pattern.compile("(?i).*folders.*"))), LIST_TIMEOUT)
    }

    /**
     * Opens the ⋮ and returns the menu texts, **retrying** until [waitingFor] shows up.
     *
     * The permissions are not there when the screen opens: the app asks the server for each shared
     * folder and that takes a while (about 15 s in the test account, which carries eleven). Until
     * they arrive, someone else's folder is drawn as read-only. Without this retry the test read the
     * menu too early and failed even with the fix in place: the same folder shows Rename/Move/Delete
     * as soon as the permissions land.
     *
     * For the read-only case there is nothing to wait for (it is the final state), so
     * `waitingFor = null` is passed and it reads once.
     */
    private fun openFolderMenu(waitingFor: String? = null): List<String> {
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
        assertNotNull("The shared folder '$folderTitle' is not in the sidebar", found)

        val deadline = System.currentTimeMillis() + 40_000
        var seen: List<String>
        while (true) {
            // `Details` is in the menu no matter what (it is the only entry that survives on a
            // read-only folder), so it works as the signal "the menu is already open". Without
            // waiting for it the screen underneath was read and the failure showed up as a menu
            // containing only the clock time.
            device.findObject(By.res(menu))?.click()
            if (device.wait(Until.findObject(By.text("Details")), 5_000) == null) {
                device.findObject(By.res(menu))?.click()
                device.wait(Until.findObject(By.text("Details")), 5_000)
            }
            device.waitForIdle(1_000)
            seen = device.findObjects(By.clazz("android.widget.TextView")).mapNotNull { it.text }
            if (waitingFor == null || seen.contains(waitingFor)) return seen
            if (System.currentTimeMillis() > deadline) return seen
            device.pressBack() // close the menu and retry when the permissions arrive
            waitFor(3_000)
        }
    }

    @Test
    fun folderSharedWithWrite_offersTheManagementActions() {
        assumeTrue("Accounts A and B are required", E2ETestConfig.hasSharingAccounts)
        givenFolderSharedWithB(canWrite = true)
        openBookmarksAsB()

        val items = openFolderMenu(waitingFor = "Rename")
        takeScreenshot("fld11_shared_rw")

        val missing = listOf("Rename", "Move", "Delete").filterNot { items.contains(it) }
        assertTrue(
            "The server gives canWrite on '$folderTitle', but the menu does not offer $missing. " +
                "Menu seen: $items",
            missing.isEmpty()
        )
    }

    @Test
    fun folderSharedWithoutWrite_isReadOnlyAndExplainsIt() {
        assumeTrue("Accounts A and B are required", E2ETestConfig.hasSharingAccounts)
        givenFolderSharedWithB(canWrite = false)
        openBookmarksAsB()

        val items = openFolderMenu()
        takeScreenshot("fld11_shared_ro")

        val extra = listOf("Rename", "Move", "Delete").filter { items.contains(it) }
        assertTrue(
            "Without canWrite the server rejects these actions, but the menu offers them: $extra",
            extra.isEmpty()
        )
        // The other half of the fix: that it is UNDERSTOOD. Removing five entries without saying
        // anything leaves the user thinking there is no way to do it.
        assertTrue(
            "The menu does not explain why it is read-only. Menu seen: $items",
            items.any { it.contains("read-only", ignoreCase = true) }
        )
    }
}
