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

        // Las columnas propias se borran SIEMPRE, haya pasado o no el test: se llevan sus tarjetas
        // y la siguiente suite encuentra el tablero sembrado como estaba.
        ownColumns.forEach { col ->
            runCatching { DeckTestApi.deleteStack(col.boardId, col.id) }
        }
        ownColumns.clear()
        activeColumn = null
    }

    // ==================== COLUMNAS PROPIAS (aislamiento por test) ====================

    /** Una columna creada por API para este test. Ver [DeckTestApi]. */
    protected data class OwnColumn(val boardId: Int, val id: Int, val title: String)

    private val ownColumns = mutableListOf<OwnColumn>()

    /**
     * Título de la columna en la que trabajan los ayudantes «de columna» ([findInColumnScrolling],
     * [clickAddCardInColumn], …). Lo fija [createOwnColumns] con la primera que crea.
     */
    protected var activeColumn: String? = null

    /**
     * Crea [count] columnas `QA_E2E_<Suite>_<n>[_A|_B…]` en el tablero sembrado [boardName], **antes
     * de lanzar la app** (así el primer sync ya las trae), y las apunta para borrarlas en
     * [tearDown]. Antes barre las `QA_E2E_*` que dejara una pasada abortada.
     *
     * Van con `order` negativo: la app ordena por `order` ascendente, así que salen las primeras
     * del tablero y la A es la que está en pantalla al abrirlo.
     *
     * Con el orquestador cada test corre en su propio proceso, así que «por suite» sería «por test»
     * de todos modos: se hace en cada test, explícito, que es lo que de verdad pasa.
     */
    protected fun createOwnColumns(boardName: String, count: Int = 1): List<OwnColumn> {
        val boardId = DeckTestApi.boardId(boardName)
        DeckTestApi.deleteLeftoverStacks(boardId)
        val stamp = System.currentTimeMillis().toString().takeLast(6)
        val suite = javaClass.simpleName.removeSuffix("E2ETest")
        val creadas = (0 until count).map { i ->
            val title = "${DeckTestApi.PREFIX}${suite}_$stamp" + if (count > 1) "_${'A' + i}" else ""
            val id = DeckTestApi.createStack(boardId, title, order = -100 + i)
            OwnColumn(boardId, id, title).also { ownColumns += it }
        }
        activeColumn = creadas.first().title
        return creadas
    }

    private val density: Float
        get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density

    private fun requireColumn(column: String?): String =
        column ?: activeColumn ?: throw IllegalStateException("No hay columna propia: llama antes a createOwnColumns")

    /**
     * Rango horizontal (px) que ocupa la columna [column] en pantalla, o null si su cabecera no se
     * ve. Va de la cabecera (título a la izquierda, ⋮ «Stack options: <título>» a la derecha), que
     * es fija: no se desplaza con las tarjetas.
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
     * Deja la columna [column] a la vista, con su cabecera a la izquierda de la pantalla.
     *
     * Espera a que llegue del servidor: la app pinta primero lo que tiene en Room y la columna
     * recién creada entra con el sync. Y ojo: si entra DELANTE de la que se estaba viendo, la
     * `LazyRow` se queda anclada a ésa (mantiene la posición por clave) y la nueva queda fuera de
     * pantalla por la izquierda. Por eso, si no se ve, primero se vuelve al principio del tablero
     * y después se avanza columna a columna.
     */
    protected fun showColumn(column: String? = activeColumn, timeoutMs: Long = 30_000): Boolean {
        val title = requireColumn(column)
        val y = device.displayHeight / 2
        val w = device.displayWidth
        /** -1 = queda a la izquierda, 0 = en su sitio, 1 = a la derecha, null = no está en el árbol. */
        fun donde(): Int? = runCatching {
            // Árbol fresco: tras deslizar, la caché de UiAutomation seguía enseñando las columnas
            // de antes y esto daba «no está» con la columna ya en pantalla (2026-10-09).
            clearA11yCache()
            val left = device.findObject(By.text(title))?.visibleBounds?.left ?: return null
            when {
                left < 0 -> -1
                left <= w / 3 -> 0
                else -> 1
            }
        }.getOrNull()
        fun atras() { device.swipe(w / 5, y, w * 4 / 5, y, 10); device.waitForIdle(600) }
        fun adelante() { device.swipe(w * 3 / 4, y, w / 4, y, 20); device.waitForIdle(800) }

        val limite = System.currentTimeMillis() + timeoutMs
        device.wait(Until.hasObject(By.text(title)), 5_000)
        while (System.currentTimeMillis() < limite) {
            when (donde()) {
                0 -> return true
                -1 -> atras()
                1 -> adelante()
                null -> {
                    // Barrido completo: al principio del tablero mirando en cada paso, y luego hacia
                    // delante columna a columna.
                    for (i in 0 until 8) { atras(); if (donde() != null) break }
                    if (donde() == null) {
                        for (i in 0 until 8) { adelante(); if (donde() != null) break }
                    }
                    if (donde() == null) device.waitForIdle(1_500)
                }
            }
        }
        return donde() == 0
    }

    /** Como [showColumn] pero falla con un mensaje claro. */
    protected fun requireColumnShown(column: String? = activeColumn) {
        if (!showColumn(column)) {
            takeScreenshot("column_not_shown")
            clearA11yCache()
            // Evidencia para distinguir un fallo del test de uno de la app: ¿la tiene el servidor?
            val enServidor = ownColumns.firstOrNull { it.title == requireColumn(column) }
                ?.let { c -> runCatching { requireColumn(column) in DeckTestApi.stacks(c.boardId) }.getOrNull() }
            android.util.Log.e("E2E", "columna ${requireColumn(column)} no visible; en servidor=$enServidor; " +
                "cabeceras en pantalla=" + device.findObjects(By.descStartsWith("Stack options: ")).map { it.contentDescription })
            throw AssertionError("La columna propia «${requireColumn(column)}» no aparece en el tablero")
        }
    }

    /** Lo que casa con [selector] DENTRO de la columna (por posición horizontal), sin desplazarse. */
    protected fun findInColumnNow(
        selector: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn
    ): UiObject2? {
        // Árbol fresco: tras deslizar o tocar, la caché de UiAutomation puede seguir con el de antes
        // (ver [waitFresh]).
        clearA11yCache()
        val r = columnRange(column) ?: return null
        return device.findObjects(selector).firstOrNull { o ->
            runCatching { o.visibleBounds.centerX() in r }.getOrDefault(false)
        }
    }

    /**
     * Como [findInColumnNow] pero dándole [timeoutMs] para aparecer. Hace falta justo después de
     * crear o editar: cuando vuelve la respuesta del servidor la tarjeta local se sustituye por la
     * real y la columna se recompone, y durante ese instante el árbol no la tiene.
     */
    protected fun waitInColumn(
        selector: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn,
        timeoutMs: Long = 3_000
    ): UiObject2? {
        val limite = System.currentTimeMillis() + timeoutMs
        do {
            findInColumnNow(selector, column)?.let { return it }
            device.waitForIdle(300)
        } while (System.currentTimeMillis() < limite)
        return null
    }

    /**
     * Vacía la caché de nodos de accesibilidad de UiAutomation.
     *
     * Medido el 2026-10-09: en el tablero y en el detalle de tarjeta la caché del proceso de test se
     * queda con el árbol de antes de un toque o un deslizamiento —la captura enseña la pantalla
     * nueva, `findObject` sigue viendo la vieja; un `uiautomator dump` desde la shell, sin caché, ve
     * la buena—. Es la causa de varios «no aparece» que parecían de la app.
     */
    protected fun clearA11yCache() {
        runCatching { InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache() }
    }

    /**
     * Espera [selector] limpiando antes la caché de accesibilidad de UiAutomation en cada vuelta.
     * Hace falta donde la app cambia el árbol sin que al test le llegue el aviso (detalle de
     * tarjeta, 2026-10-09): sin limpiar, `findObject` devuelve el árbol de antes del toque.
     */
    protected fun waitFresh(selector: androidx.test.uiautomator.BySelector, timeoutMs: Long = 8_000): UiObject2? {
        val limite = System.currentTimeMillis() + timeoutMs
        do {
            clearA11yCache()
            device.findObject(selector)?.let { return it }
            Thread.sleep(400)
        } while (System.currentTimeMillis() < limite)
        return null
    }

    /** Desliza en vertical DENTRO de la columna. [down] = ver lo de más abajo. */
    protected fun swipeColumn(down: Boolean, column: String? = activeColumn, fuerte: Boolean = true) {
        val r = columnRange(column)
        val x = r?.let { (it.first.coerceAtLeast(0) + it.last.coerceAtMost(device.displayWidth)) / 2 }
            ?: (device.displayWidth / 3)
        val alto = device.displayHeight
        val (desde, hasta) = if (fuerte) alto * 75 / 100 to alto * 40 / 100 else alto * 70 / 100 to alto * 55 / 100
        if (down) device.swipe(x, desde, x, hasta, 10) else device.swipe(x, hasta, x, desde, 10)
        device.waitForIdle(600)
    }

    /**
     * Busca dentro de la columna bajando a mano: primero sube del todo y luego barre hacia abajo
     * (si la columna venía desplazada, lo de arriba no aparecería nunca bajando).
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
     * Abre el diálogo «Add Card to <columna>» con el «Add card» de ESTA columna.
     *
     * El acierto se mide por el diálogo, con el nombre de la columna: la barra de acciones flota
     * y la lista pasa por debajo, así que un botón en el árbol con límites correctos puede no
     * recibir el toque. Si no sale, se sube un poco la columna y se repite.
     */
    protected fun clickAddCardInColumn(column: String? = activeColumn) {
        val title = requireColumn(column)
        repeat(8) {
            val boton = findInColumnNow(By.text("Add card"), title)
            if (boton == null) {
                swipeColumn(down = true, column = title)
                return@repeat
            }
            try {
                boton.click()
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                device.waitForIdle(500)
                return@repeat
            }
            if (device.wait(Until.hasObject(By.textContains("Add Card to")), 3_000)) {
                device.waitForIdle(500)
                return
            }
            swipeColumn(down = true, column = title, fuerte = false)
        }
        takeScreenshot("add_card_not_opened")
        throw AssertionError("No se pudo abrir «Add card» en la columna «$title»")
    }

    /**
     * Crea una tarjeta en la columna por la UI y **falla si no aparece en ESA columna**: seguir
     * con el diálogo abierto hacía que lo siguiente se escribiera en su campo de título.
     */
    protected fun createCardInColumn(cardName: String, column: String? = activeColumn) {
        val title = requireColumn(column)
        clickAddCardInColumn(title)
        val campo = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5_000)
            ?: throw AssertionError("El diálogo de «Add card» no tiene campo de título")
        campo.click()
        device.waitForIdle(300)
        campo.text = cardName
        device.waitForIdle(500)
        val add = device.wait(Until.findObject(By.text("Add")), 5_000)
            ?: throw AssertionError("El diálogo de «Add card» no ofrece el botón «Add»")
        add.click()
        val limite = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < limite) {
            if (findInColumnNow(By.text(cardName), title) != null) return
            device.waitForIdle(500)
        }
        if (findInColumnScrolling(By.text(cardName), title) != null) return
        takeScreenshot("create_card_failed_$cardName")
        throw AssertionError("La tarjeta «$cardName» no aparece en la columna «$title» tras darle a «Add»")
    }

    /**
     * Abre el ⋮ de una tarjeta de la columna. La sube antes de tocar si cae en la franja de la
     * barra flotante, y reintenta si el `UiObject2` caduca al recomponerse la columna.
     */
    protected fun openCardMenuInColumn(cardName: String, column: String? = activeColumn, intentos: Int = 3) {
        val title = requireColumn(column)
        repeat(intentos) { intento ->
            try {
                var card = findInColumnScrolling(By.text(cardName), title) ?: run {
                    takeScreenshot("card_not_in_column")
                    throw AssertionError("No está la tarjeta «$cardName» en la columna «$title»")
                }
                if (card.visibleBounds.centerY() > device.displayHeight * 0.78) {
                    swipeColumn(down = true, column = title, fuerte = false)
                    card = findInColumnNow(By.text(cardName), title)
                        ?: throw AssertionError("No está la tarjeta «$cardName» tras subirla")
                }
                val cy = card.visibleBounds.centerY()
                val r = columnRange(title) ?: throw AssertionError("La columna «$title» ya no se ve")
                val menu = device.findObjects(By.desc("Card options")).firstOrNull { m ->
                    Math.abs(m.visibleBounds.centerY() - cy) < 80 && m.visibleBounds.centerX() in r
                } ?: throw AssertionError("No hay ⋮ para «$cardName»")
                menu.click()
                // Comprobar que el menú SALIÓ: si la columna se recompone justo en el toque, el
                // menú no se abre y el test seguía pulsando «Edit title» en el vacío.
                if (device.wait(Until.hasObject(By.text("Delete card")), 3_000)) {
                    Thread.sleep(300)
                    return
                }
                if (intento == intentos - 1) {
                    takeScreenshot("card_menu_not_opened")
                    throw AssertionError("El menú ⋮ de «$cardName» no se abrió")
                }
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                if (intento == intentos - 1) throw e
            }
            device.waitForIdle(1_000)
        }
    }

    /**
     * Abre el ⋮ de la tarjeta, pulsa [item] y espera a que aparezca [expect]; si no aparece (el
     * toque cayó mientras el menú se recomponía y se cerró sin hacer nada), lo repite.
     */
    protected fun cardMenuAction(
        cardName: String,
        item: String,
        expect: androidx.test.uiautomator.BySelector,
        column: String? = activeColumn,
        intentos: Int = 3
    ) {
        repeat(intentos) {
            openCardMenuInColumn(cardName, column)
            device.wait(Until.findObject(By.text(item)), 5_000)?.let { runCatching { it.click() } }
            if (device.wait(Until.hasObject(expect), 8_000)) return
            if (device.hasObject(By.text(item))) device.pressBack()
            device.waitForIdle(1_000)
        }
        takeScreenshot("menu_action_failed")
        throw AssertionError("«$item» de la tarjeta «$cardName» no llegó a abrir lo esperado")
    }

    /** ¿Está la tarjeta en la columna? (bajando si hace falta) */
    protected fun cardInColumn(cardName: String, column: String? = activeColumn): Boolean =
        findInColumnScrolling(By.text(cardName), column, maxScrolls = 4) != null

    /**
     * Launches the app with an authenticated session already injected.
     * Use this for tests that don't need to test the login flow.
     *
     * @param account cuál de las cuentas de test. Por defecto la **A** (dueña). Los tests de
     *   carpetas compartidas pasan [E2ETestConfig.accountB] / [E2ETestConfig.accountC], pero como
     *   la app sólo guarda una sesión, un device = una cuenta.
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

    /**
     * Desde la pantalla de inicio: entra en Deck y abre el tablero [boardName], **reintentando**.
     *
     * En el primer test tras instalar, el toque en «Deck» a veces no hacía nada (la app aún pintaba
     * el arranque) y el test fallaba con «Could not find board», que parece un tablero que falta.
     * Si a los 20 s no se ve el tablero ni bajando, se vuelve a tocar «Deck».
     */
    protected fun openDeckBoard(boardName: String, intentos: Int = 3) {
        repeat(intentos) {
            device.wait(Until.findObject(By.text("Deck")), 10_000)?.let { deck ->
                runCatching { deck.click() }
            }
            device.wait(Until.hasObject(By.textContains(boardName)), 20_000)
            // Dejar que la lista se asiente: al llegar el sync se reordena, y un toque sobre la
            // posición vieja abría OTRO tablero (QA_REORDER en vez de filter_tests, 2026-10-09).
            device.waitForIdle(1_500)
            findBoardScrolling(boardName)?.let { board ->
                if (runCatching { board.click() }.isSuccess) {
                    Thread.sleep(3_000)
                    // ¿Es el tablero pedido? Dentro, la barra superior lleva su título y ya no hay
                    // lista de tableros (la entrada lleva el texto «member»).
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

    protected fun findBoardScrolling(boardName: String, maxScrolls: Int = 12): UiObject2? =
        findScrolling(By.textContains(boardName), maxScrolls)

    /**
     * La versión general de [findBoardScrolling]: vale para tarjetas, secciones y cualquier cosa
     * dentro de una lista perezosa, que no compone lo que queda fuera de pantalla: antes de dar algo
     * por ausente hay que bajar a buscarlo.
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
     * quedaba en el servidor (y empujaba los tableros de fixture por debajo del borde de la pantalla).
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
