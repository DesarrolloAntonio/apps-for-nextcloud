package com.desarrollodroide.nextcloudapps.e2e.deck

import android.content.Intent
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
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
        AppLanguage.english()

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
        AppLanguage.restore()

        // Own columns are ALWAYS deleted, whether the test passed or not: their cards go with them and the next
        // suite finds the seeded board clean.
        ownColumns.forEach { col ->
            runCatching { DeckTestApi.deleteStack(col.boardId, col.id) }
        }
        ownColumns.clear()
        activeColumn = null
    }

    // ==================== OWN COLUMNS (isolation per test) ====================

    /** A column created through the API for this test. See [DeckTestApi]. */
    protected data class OwnColumn(val boardId: Int, val id: Int, val title: String)

    private val ownColumns = mutableListOf<OwnColumn>()

    /**
     * Title of the column the "column" helpers work on ([findInColumnScrolling],
     * [clickAddCardInColumn], …). [createOwnColumns] sets it to the first one it creates.
     */
    protected var activeColumn: String? = null

    /**
     * Creates [count] columns `QA_E2E_<Suite>_<n>[_A|_B…]` on the seeded board [boardName], **before
     * launching the app** (so the first sync already brings them), and records them to be deleted in
     * [tearDown]. First sweeps any `QA_E2E_*` left over by an aborted run.
     *
     * They get a negative `order`: the app sorts by ascending `order`, so they come first on the
     * board and A is the one on screen when it opens.
     *
     * With the orchestrator each test runs in its own process, so "per suite" would be "per test"
     * anyway: it is done in every test, explicitly, which is what really happens.
     */
    protected fun createOwnColumns(boardName: String, count: Int = 1): List<OwnColumn> {
        val boardId = DeckTestApi.boardId(boardName)
        DeckTestApi.deleteLeftoverStacks(boardId)
        val stamp = System.currentTimeMillis().toString().takeLast(6)
        val suite = javaClass.simpleName.removeSuffix("E2ETest")
        val created = (0 until count).map { i ->
            val title = "${DeckTestApi.PREFIX}${suite}_$stamp" + if (count > 1) "_${'A' + i}" else ""
            val id = DeckTestApi.createStack(boardId, title, order = -100 + i)
            OwnColumn(boardId, id, title).also { ownColumns += it }
        }
        activeColumn = created.first().title
        return created
    }

    private val density: Float
        get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density

    private fun requireColumn(column: String?): String =
        column ?: activeColumn ?: throw IllegalStateException("There is no own column: call createOwnColumns first")

    /**
     * Horizontal range (px) the column [column] occupies on screen, or null if its header is not
     * visible. It goes from the header (title on the left, ⋮ "Stack options: <title>" on the
     * right), which is fixed: it doesn't scroll with the cards.
     */
    protected fun columnRange(column: String? = activeColumn): IntRange? = runCatching {
        val title = requireColumn(column)
        val header = device.findObject(By.text(title)) ?: return null
        val left = header.visibleBounds.left - (24 * density).toInt()
        val right = device.findObject(By.desc("Stack options: $title"))?.visibleBounds?.right
            ?.plus((8 * density).toInt())
            ?: (left + device.displayWidth - (40 * density).toInt())
        left..right
    }.getOrNull()

    /**
     * Brings the column [column] into view, with its header on the left of the screen.
     *
     * Waits for it to arrive from the server: the app first draws what it has in Room and the newly
     * created column comes in with the sync. Also, if it comes in BEFORE the one being viewed, the
     * `LazyRow` stays anchored to that one (it keeps the position by key) and the new one ends up
     * off screen on the left. So if it isn't visible, it first goes back to the start of the board
     * and then advances column by column.
     */
    protected fun showColumn(column: String? = activeColumn, timeoutMs: Long = 30_000): Boolean {
        val title = requireColumn(column)
        val y = device.displayHeight / 2
        val w = device.displayWidth
        /** -1 = off to the left, 0 = in place, 1 = to the right, null = not in the tree. */
        fun whereIsColumn(): Int? = runCatching {
            // Fresh tree: after swiping, the UiAutomation cache may keep showing the previous columns, and this
            // would answer "not there" with the column already on screen.
            clearA11yCache()
            val left = device.findObject(By.text(title))?.visibleBounds?.left ?: return null
            when {
                left < 0 -> -1
                left <= w / 3 -> 0
                else -> 1
            }
        }.getOrNull()
        fun goBack() { device.swipe(w / 5, y, w * 4 / 5, y, 10); device.waitForIdle(600) }
        fun goForward() { device.swipe(w * 3 / 4, y, w / 4, y, 20); device.waitForIdle(800) }

        val deadline = System.currentTimeMillis() + timeoutMs
        device.wait(Until.hasObject(By.text(title)), 5_000)
        while (System.currentTimeMillis() < deadline) {
            when (whereIsColumn()) {
                0 -> return true
                -1 -> goBack()
                1 -> goForward()
                null -> {
                    // Full sweep: back to the start of the board looking at every step, then forward
                    // column by column.
                    for (i in 0 until 8) { goBack(); if (whereIsColumn() != null) break }
                    if (whereIsColumn() == null) {
                        for (i in 0 until 8) { goForward(); if (whereIsColumn() != null) break }
                    }
                    if (whereIsColumn() == null) device.waitForIdle(1_500)
                }
            }
        }
        return whereIsColumn() == 0
    }

    /** Like [showColumn] but fails with a clear message. */
    protected fun requireColumnShown(column: String? = activeColumn) {
        if (!showColumn(column)) {
            takeScreenshot("column_not_shown")
            clearA11yCache()
            // Evidence to tell a test failure from an app one: does the server have it?
            val onServer = ownColumns.firstOrNull { it.title == requireColumn(column) }
                ?.let { c -> runCatching { requireColumn(column) in DeckTestApi.stacks(c.boardId) }.getOrNull() }
            android.util.Log.e("E2E", "column ${requireColumn(column)} not visible; on server=$onServer; " +
                "headers on screen=" + device.findObjects(By.descStartsWith("Stack options: ")).map { it.contentDescription })
            throw AssertionError("The own column \"${requireColumn(column)}\" is not on the board")
        }
    }

    /** What matches [selector] INSIDE the column (by horizontal position), without scrolling. */
    protected fun findInColumnNow(
        selector: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn
    ): UiObject2? {
        // Fresh tree: after swiping or tapping, the UiAutomation cache may still hold the previous one
        // (see [waitFresh]).
        clearA11yCache()
        val r = columnRange(column) ?: return null
        return device.findObjects(selector).firstOrNull { o ->
            runCatching { o.visibleBounds.centerX() in r }.getOrDefault(false)
        }
    }

    /**
     * Like [findInColumnNow] but giving it [timeoutMs] to appear. Needed right after creating or
     * editing: when the server response comes back the local card is replaced by the real one and
     * the column recomposes, and for that instant the tree doesn't have it.
     */
    protected fun waitInColumn(
        selector: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn,
        timeoutMs: Long = 3_000
    ): UiObject2? {
        val deadline = System.currentTimeMillis() + timeoutMs
        do {
            findInColumnNow(selector, column)?.let { return it }
            device.waitForIdle(300)
        } while (System.currentTimeMillis() < deadline)
        return null
    }

    /**
     * Clears UiAutomation's accessibility node cache.
     *
     * On the board and on the card detail the test process cache keeps the tree from before a tap or a swipe:
     * the screenshot shows the new screen and `findObject` still sees the old one, so the test says "not found"
     * about something that is on screen.
     */
    protected fun clearA11yCache() {
        runCatching { InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache() }
    }

    /**
     * Waits for [selector], clearing UiAutomation's accessibility cache first on every loop.
     * Needed where the app changes the tree without the test being notified (card detail):
     * without clearing, `findObject` returns the tree from before the tap.
     */
    protected fun waitFresh(selector: androidx.test.uiautomator.BySelector, timeoutMs: Long = 8_000): UiObject2? {
        val deadline = System.currentTimeMillis() + timeoutMs
        do {
            clearA11yCache()
            device.findObject(selector)?.let { return it }
            Thread.sleep(400)
        } while (System.currentTimeMillis() < deadline)
        return null
    }

    /** Swipes vertically INSIDE the column. [down] = see what is further down. */
    protected fun swipeColumn(down: Boolean, column: String? = activeColumn, strong: Boolean = true) {
        val r = columnRange(column)
        val x = r?.let { (it.first.coerceAtLeast(0) + it.last.coerceAtMost(device.displayWidth)) / 2 }
            ?: (device.displayWidth / 3)
        val height = device.displayHeight
        val (fromY, toY) = if (strong) height * 75 / 100 to height * 40 / 100 else height * 70 / 100 to height * 55 / 100
        if (down) device.swipe(x, fromY, x, toY, 10) else device.swipe(x, toY, x, fromY, 10)
        device.waitForIdle(600)
    }

    /**
     * Searches inside the column scrolling by hand: first goes all the way up and then sweeps down
     * (if the column was already scrolled, what is above would never show up scrolling down).
     */
    protected fun findInColumnScrolling(
        selector: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn,
        maxScrolls: Int = 8
    ): UiObject2? {
        waitInColumn(selector, column)?.let { return it }
        repeat(maxScrolls) { swipeColumn(down = false, column = column) }
        findInColumnNow(selector, column)?.let { return it }
        repeat(maxScrolls) {
            swipeColumn(down = true, column = column)
            findInColumnNow(selector, column)?.let { return it }
        }
        return null
    }

    /**
     * Opens the "Add Card to <column>" dialog with the "Add card" button of THIS column.
     *
     * What counts as success is the dialog, with the column's name: the action bar floats and the list passes
     * underneath, so a button in the tree with correct bounds may not receive the tap. If it doesn't show, the
     * column is scrolled up a bit and it is repeated.
     */
    protected fun clickAddCardInColumn(column: String? = activeColumn) {
        val title = requireColumn(column)
        repeat(8) {
            val button = findInColumnNow(By.text("Add card"), title)
            if (button == null) {
                swipeColumn(down = true, column = title)
                return@repeat
            }
            try {
                button.click()
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                device.waitForIdle(500)
                return@repeat
            }
            if (device.wait(Until.hasObject(By.textContains("Add Card to")), 3_000)) {
                device.waitForIdle(500)
                return
            }
            swipeColumn(down = true, column = title, strong = false)
        }
        takeScreenshot("add_card_not_opened")
        throw AssertionError("Could not open \"Add card\" in the column \"$title\"")
    }

    /**
     * Creates a card in the column through the UI and **fails if it doesn't show up in THAT column**: going on
     * with the dialog open, the next thing would be typed into its title field.
     */
    protected fun createCardInColumn(cardName: String, column: String? = activeColumn) {
        val title = requireColumn(column)
        clickAddCardInColumn(title)
        val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5_000)
            ?: throw AssertionError("The \"Add card\" dialog has no title field")
        field.click()
        device.waitForIdle(300)
        field.text = cardName
        device.waitForIdle(500)
        val add = findStill(By.text("Add"))
            ?: throw AssertionError("The \"Add card\" dialog has no \"Add\" button")
        add.click()
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            if (findInColumnNow(By.text(cardName), title) != null) return
            device.waitForIdle(500)
        }
        if (findInColumnScrolling(By.text(cardName), title) != null) return
        takeScreenshot("create_card_failed_$cardName")
        throw AssertionError("The card \"$cardName\" does not show up in the column \"$title\" after \"Add\"")
    }

    /**
     * Waits until [selector] stops moving. The keyboard pushes the dialogs up while it opens: a tap at the
     * position of a moment ago lands outside and closes the dialog.
     */
    protected fun findStill(selector: androidx.test.uiautomator.BySelector, timeoutMs: Long = 5_000): UiObject2? {
        val deadline = System.currentTimeMillis() + timeoutMs
        var last: android.graphics.Rect? = null
        while (System.currentTimeMillis() < deadline) {
            clearA11yCache()
            val bounds = runCatching { device.findObject(selector)?.visibleBounds }.getOrNull()
            if (bounds != null && bounds == last) return device.findObject(selector)
            last = bounds
            Thread.sleep(300)
        }
        return device.findObject(selector)
    }

    /** A 401 shown on screen. As a whole word: the test names end in digits that can contain "401". */
    protected fun showsHttp401(): Boolean =
        device.hasObject(By.text(java.util.regex.Pattern.compile(".*\\b401\\b.*", java.util.regex.Pattern.DOTALL)))

    /**
     * Opens the ⋮ of a card in the column. Scrolls it up before tapping if it falls in the floating
     * bar's strip, and retries if the `UiObject2` goes stale when the column recomposes.
     */
    protected fun openCardMenuInColumn(cardName: String, column: String? = activeColumn, attempts: Int = 3) {
        val title = requireColumn(column)
        repeat(attempts) { attempt ->
            try {
                var card = findInColumnScrolling(By.text(cardName), title) ?: run {
                    takeScreenshot("card_not_in_column")
                    throw AssertionError("The card \"$cardName\" is not in the column \"$title\"")
                }
                if (card.visibleBounds.centerY() > device.displayHeight * 0.78) {
                    swipeColumn(down = true, column = title, strong = false)
                    card = findInColumnNow(By.text(cardName), title)
                        ?: throw AssertionError("The card \"$cardName\" is gone after scrolling it up")
                }
                val cy = card.visibleBounds.centerY()
                val r = columnRange(title) ?: throw AssertionError("The column \"$title\" is no longer visible")
                val menu = device.findObjects(By.desc("Card options")).firstOrNull { m ->
                    Math.abs(m.visibleBounds.centerY() - cy) < 80 && m.visibleBounds.centerX() in r
                } ?: throw AssertionError("No ⋮ found for \"$cardName\"")
                menu.click()
                // Check that the menu CAME UP: if the column recomposes right at the tap, the menu doesn't
                // open and the test would keep tapping "Edit title" on nothing.
                if (device.wait(Until.hasObject(By.text("Delete card")), 3_000)) {
                    Thread.sleep(300)
                    return
                }
                if (attempt == attempts - 1) {
                    takeScreenshot("card_menu_not_opened")
                    throw AssertionError("The ⋮ menu of \"$cardName\" did not open")
                }
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                if (attempt == attempts - 1) throw e
            }
            device.waitForIdle(1_000)
        }
    }

    /**
     * Opens the card's ⋮, taps [item] and waits for [expect] to appear; if it doesn't (the tap landed
     * while the menu was recomposing and it closed without doing anything), it repeats.
     */
    protected fun cardMenuAction(
        cardName: String,
        item: String,
        expect: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn,
        attempts: Int = 3
    ) {
        repeat(attempts) {
            openCardMenuInColumn(cardName, column)
            device.wait(Until.findObject(By.text(item)), 5_000)?.let { runCatching { it.click() } }
            if (device.wait(Until.hasObject(expect), 8_000)) return
            if (device.hasObject(By.text(item))) device.pressBack()
            device.waitForIdle(1_000)
        }
        takeScreenshot("menu_action_failed")
        throw AssertionError("\"$item\" of the card \"$cardName\" never opened what was expected")
    }

    /** Is the card in the column? (scrolling down if needed) */
    protected fun cardInColumn(cardName: String, column: String? = activeColumn): Boolean =
        findInColumnScrolling(By.text(cardName), column, maxScrolls = 4) != null

    /**
     * Launches the app with an authenticated session already injected.
     * Use this for tests that don't need to test the login flow.
     *
     * @param account which of the test accounts. The default is **A** (the owner). The shared-folder
     *   tests pass [E2ETestConfig.accountB] / [E2ETestConfig.accountC], but since the app only keeps
     *   one session, one device = one account.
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
     * Dismisses the system notice **"Android App Compatibility"** ("This app isn't 16 KB
     * compatible…"), which on 16 KB page-size emulators (`Resizable_Experimental`) shows ON TOP of
     * the app on the first launch after installing it.
     *
     * Without this, UiAutomator sees the dialog and not the app: the `click` on "Deck" goes nowhere
     * and **all** the tests of the class fail with "the board doesn't exist", which looks identical
     * to a real failure.
     */
    protected fun dismissCompatDialog() {
        val button = device.wait(Until.findObject(By.text("Don't Show Again")), 2_000)
            ?: device.findObject(By.text("OK").hasAncestor(By.textContains("16 KB"), 5))
            ?: return
        button.click()
        device.waitForIdle(1_000)
    }


    /**
     * Searches for a board by name **scrolling down the list**.
     *
     * The test account accumulates boards and the fixture ones (`card_tests`, `filter_tests`) end up below the
     * edge. A `LazyColumn` doesn't compose what isn't visible, so `By.textContains` doesn't find them and the
     * test would say the board **doesn't exist** when it is perfectly fine on the server.
     */
    /**
     * Does the seeded board already exist? With freshly deleted data the list arrives from the first sync a few
     * seconds after entering Deck: looking too early says "no", and every test would create another
     * `stack_tests` on the server. Waits for it to appear and only then searches for it scrolling down the
     * list.
     */
    protected fun seededBoardExists(boardName: String, timeoutMs: Long = 20_000L): Boolean {
        if (device.wait(Until.hasObject(By.textContains(boardName)), timeoutMs)) return true
        return findBoardScrolling(boardName) != null
    }

    /**
     * From the home screen: enters Deck and opens the board [boardName], **retrying**.
     *
     * In the first test after installing, the tap on "Deck" can get lost while the app is still drawing its
     * startup. If after 20 s the board isn't visible even scrolling, "Deck" is tapped again.
     */
    protected fun openDeckBoard(boardName: String, attempts: Int = 3) {
        repeat(attempts) {
            device.wait(Until.findObject(By.text("Deck")), 10_000)?.let { deck ->
                runCatching { deck.click() }
            }
            device.wait(Until.hasObject(By.textContains(boardName)), 20_000)
            // Let the list settle: when the sync arrives it is reordered, and a tap on the old position would
            // open ANOTHER board.
            device.waitForIdle(1_500)
            findBoardScrolling(boardName)?.let { board ->
                if (runCatching { board.click() }.isSuccess) {
                    Thread.sleep(3_000)
                    // Is it the requested board? Inside, the top bar carries its title and there is no
                    // board list any more (the list entries carry the text "member").
                    if (device.hasObject(By.text(boardName)) && !device.hasObject(By.textContains("member"))) return
                    takeScreenshot("wrong_board_$boardName")
                    device.pressBack()
                    device.waitForIdle(1_500)
                    return@repeat
                }
            }
            takeScreenshot("board_not_found_$boardName")
        }
        throw AssertionError("Could not find board: $boardName")
    }

    protected fun findBoardScrolling(boardName: String, maxScrolls: Int = 12): UiObject2? {
        waitUntilShown(By.textContains(boardName), 3_000)
        // A row under the top bar cannot be tapped: it does not count as found. Nor does one that the list has drawn
        // again since it was found: measuring it throws.
        device.findObjects(By.textContains(boardName)).firstOrNull {
            runCatching { it.visibleBounds.centerY() }.getOrDefault(0) > device.displayHeight * 0.14
        }?.let { return clearOfTheBottom(it, By.textContains(boardName)) }
        // An earlier search may have left the list at the end.
        repeat(maxScrolls) {
            if (device.hasObject(By.textContains("Search boards"))) return@repeat
            listOnScreen()?.scroll(Direction.UP, 0.8f)
            device.waitForIdle(500)
        }
        return findScrolling(By.textContains(boardName), maxScrolls)
    }

    /**
     * The general version of [findBoardScrolling]: works for cards, sections and anything inside a
     * lazy list, which doesn't compose what is off screen: before taking something as absent you
     * have to scroll down looking for it.
     */
    protected fun findScrolling(
        selector: androidx.test.uiautomator.BySelector,
        maxScrolls: Int = 12
    ): UiObject2? {
        findOnScreen(selector, 3_000)?.let { return clearOfTheBottom(it, selector) }
        val scrollable = listOnScreen()
        repeat(maxScrolls) {
            if (scrollable == null) {
                device.swipe(
                    device.displayWidth / 2, (device.displayHeight * 0.7).toInt(),
                    device.displayWidth / 2, (device.displayHeight * 0.3).toInt(), 8
                )
            } else {
                scrollable.scroll(Direction.DOWN, 0.8f)
            }
            // It waits a little: right after a scroll the accessibility tree is still the previous one.
            findOnScreen(selector, 700)?.let { return clearOfTheBottom(it, selector) }
        }
        return null
    }

    /**
     * Expand the Archived boards section.
     * Scrolls down if the section is not immediately visible.
     */
    protected fun expandArchivedSection(): Boolean {
        // The *Archived* section sits at the END of the board list and the test account accumulates quite a few
        // boards. `findScrolling` scrolls until it finds the section or the list runs out.
        repeat(3) {
            if (device.hasObject(By.desc("Collapse"))) return true
            val archivedSection = findScrolling(By.textContains("Archived")) ?: return false
            archivedSection.click()
            // The list may be still moving after a scroll, and then the tap falls beside the section.
            if (waitUntilShown(By.desc("Collapse"), 3_000)) return true
        }
        return false
    }

    /**
     * What scrolls on the screen. The list goes under the top bar, and a finger that starts on the bar does not move it:
     * the usual margin of a gesture, 10 %, falls right there, and the list could go down but never back up.
     */
    protected fun listOnScreen(): UiObject2? =
        device.findObject(By.scrollable(true))?.apply { setGestureMarginPercentage(0.15f) }

    /**
     * What ends up at the bottom is under the "+" button or the system's gesture bar, which take the tap: the list goes
     * up a bit.
     */
    private fun clearOfTheBottom(found: UiObject2, selector: androidx.test.uiautomator.BySelector): UiObject2 {
        if (found.visibleCenter.y < device.displayHeight * 0.85) return found
        listOnScreen()?.scroll(Direction.DOWN, 0.2f)
        waitFor(500)
        return findOnScreen(selector, 2_000) ?: found
    }

    /**
     * Taps the button that confirms an `AlertDialog` and returns whether it found it.
     *
     * Deletions that can't be undone ask first —"Delete card" on the board, "Delete permanently?" in the
     * Bookmarks trash—. Without confirming, the dialog stays open and the garbage stays on the server. The
     * search is by **exact** text: the dialog title also contains "Delete".
     */
    protected fun confirmDialog(button: String = "Delete", timeoutMs: Long = 5_000): Boolean {
        val button = device.wait(Until.findObject(By.text(button)), timeoutMs) ?: return false
        button.click()
        device.waitForIdle(1_000)
        return true
    }

    /**
     * Waits for a specified duration.
     * Use sparingly - prefer UI-based waiting when possible.
     */
    protected fun waitFor(millis: Long) {
        Thread.sleep(millis)
        readTheScreenAgain()
    }

    /**
     * UiAutomator keeps a copy of what is on screen, and sometimes nobody tells it of a change: the screen shows the new
     * name of a board and the copy still has the old one, however long the test waits.
     */
    private fun readTheScreenAgain() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        }
    }

    /** Like `device.wait(Until.findObject(what), timeout)`, but it looks at the screen each time and not at the copy. */
    private fun findOnScreen(what: BySelector, timeout: Long): UiObject2? {
        val limit = System.currentTimeMillis() + timeout
        do {
            readTheScreenAgain()
            device.findObject(what)?.let { return it }
            Thread.sleep(200)
        } while (System.currentTimeMillis() < limit)
        return null
    }

    /** Like `device.wait(Until.hasObject(what), timeout)`, but it looks at the screen each time and not at the copy. */
    protected fun waitUntilShown(what: BySelector, timeout: Long): Boolean {
        val limit = System.currentTimeMillis() + timeout
        while (!device.hasObject(what)) {
            if (System.currentTimeMillis() > limit) return false
            waitFor(500)
        }
        return true
    }

    /**
     * Closes the keyboard ONLY if it is visible. The create-list and create-board dialogs open without a
     * keyboard and the text is written with `setText`, which doesn't bring it up: a `pressBack()` "to hide the
     * keyboard" would close the dialog.
     */
    protected fun hideKeyboardIfShown() {
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("dumpsys input_method")
            .let { pfd -> android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() } }
        if (out.contains("mInputShown=true")) {
            device.pressBack()
        }
    }

    /** Takes a screenshot for debugging purposes, saved to /sdcard/Pictures/e2e_tests/ */
    protected fun takeScreenshot(name: String) {
        val file = File("/sdcard/Pictures/e2e_tests/${name}_${System.currentTimeMillis()}.png")
        file.parentFile?.mkdirs()
        device.takeScreenshot(file)
    }
}
