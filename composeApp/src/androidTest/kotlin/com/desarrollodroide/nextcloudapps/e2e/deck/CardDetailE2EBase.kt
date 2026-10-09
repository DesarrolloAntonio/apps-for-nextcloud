package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until

/**
 * Lo que comparten las suites que abren el **detalle de una tarjeta**: llegar hasta ella, moverse
 * por las pestañas y bajar por la pantalla.
 *
 * Vive aquí y no copiado en cada clase porque estos ayudantes son justo lo que se rompe cuando la
 * pantalla se rediseña —y entonces hay que arreglarlo en UN sitio—. Pasó al rediseñar las
 * pestañas: la de adjuntos dejó de llamarse «Attachments» y todos los `By.desc` que la buscaban
 * empezaron a fallar diciendo que la pestaña no existía.
 */
abstract class CardDetailE2EBase : BaseE2ETest() {

    protected companion object {
        const val TIMEOUT = 5_000L
        const val LONG_TIMEOUT = 10_000L
    }

    // ==================== NAVEGACIÓN ====================

    protected fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    /**
     * Abre un tablero de la lista.
     *
     * Espera a que la lista tenga ALGO antes de buscar: recién arrancada la app intenta
     * sincronizar, y **sin red esa llamada tarda en rendirse**, así que el primer test de una
     * pasada se encontraba la lista todavía vacía y fallaba con «no existe el tablero» cuando
     * estaba perfectamente en la caché. Los siguientes pasaban. Medido el 2026-09-08.
     */
    protected fun openBoard(boardName: String) {
        device.wait(Until.hasObject(By.textContains("member")), LONG_TIMEOUT)
        val board = findBoardScrolling(boardName)
            ?: throw AssertionError("Could not find board: $boardName")
        board.click()
        waitFor(3000)
    }

    protected fun navigateToBoard(boardName: String) = openDeckBoard(boardName)

    /**
     * Abre el detalle por el menú ⋮ de la tarjeta → «Card details».
     *
     * Tocar la tarjeta directamente NO vale desde UiAutomator: el gesto
     * `dragAfterLongPress` de compose-reorderable se come los eventos de puntero.
     */
    protected fun openCardDetail(cardName: String, intentos: Int = 2) {
        repeat(intentos) { intento ->
            openCardMenu(cardName)
            clickMenuItem("Card details")
            // Comprobar que el detalle SE ABRIÓ, y no seguir como si nada.
            //
            // `clickMenuItem` toca con `?.click()`: si el menú no llegó a salir, no pasa nada y el
            // test sigue **en el tablero**. Ahí las comprobaciones fallan por lo que no es —
            // `cardDetail_showsDueDate` buscaba «2026» y en la fila del tablero la fecha se pinta
            // «11/02», sin año, así que el rojo decía «no se ve la fecha de vencimiento» cuando lo
            // que había pasado es que la tarjeta ni se abrió—. Medido el 2026-09-08.
            if (device.wait(Until.hasObject(By.res("card_tab_details")), TIMEOUT)) {
                waitFor(1000)
                return
            }
            if (intento < intentos - 1) device.waitForIdle(1_000)
        }
        throw AssertionError(
            "El detalle de «$cardName» no llegó a abrirse: tras «Card details» no aparece la " +
                "pestaña Details. Suele ser el menú ⋮, que se cierra si la columna se recompone."
        )
    }

    /** Como [openCardDetail], pero bajando la columna si la tarjeta está por debajo del borde. */
    protected fun openCardDetailWithScroll(cardName: String, maxScrolls: Int = 5) {
        if (device.findObject(By.text(cardName)) != null) {
            openCardDetail(cardName)
            return
        }
        repeat(maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.text(cardName)) != null) {
                openCardDetail(cardName)
                return
            }
        }
        throw AssertionError("Could not find card: $cardName after scrolling")
    }

    /** Pasa a la siguiente pila del tablero. */
    protected fun swipeToNextStack() {
        device.swipe(
            device.displayWidth * 3 / 4, device.displayHeight / 2,
            device.displayWidth / 4, device.displayHeight / 2,
            10
        )
        waitFor(1500)
    }

    /**
     * Abre el menú ⋮ de una tarjeta.
     *
     * Se reintenta porque el `UiObject2` **caduca**: entre localizar el título y leer sus límites
     * la columna se recompone y salta `StaleObjectException`, que no dice nada de lo que va mal.
     * Es el mismo cuidado que ya se tenía en `SettingsAccountE2ETest` al pulsar.
     */
    protected fun openCardMenu(cardName: String, intentos: Int = 3) {
        // Con columna propia (o una columna sembrada fijada en `activeColumn`), el ⋮ se busca
        // DENTRO de ella y se comprueba que el menú se abrió: ver BaseE2ETest.openCardMenuInColumn.
        if (activeColumn != null) {
            openCardMenuInColumn(cardName, intentos = intentos)
            return
        }
        waitFor(500)
        repeat(intentos) { intento ->
            try {
                // Baja la lista antes de rendirse: la columna de la pila es perezosa y una tarjeta
                // por debajo del borde no existe en el árbol. Ver README §1.4.
                var cardTitle = findInColumn(By.text(cardName))
                    ?: throw AssertionError("Could not find card: $cardName ni bajando la columna")

                // Si la tarjeta cae en la franja de abajo, **subirla antes de tocar**.
                //
                // Desde que la barra de acciones flota, la lista pasa POR DEBAJO de ella: una
                // tarjeta ahí sigue existiendo en el árbol y sus límites son correctos, pero el
                // toque se lo lleva la barra, que está encima. Pasó con «Active With Due» en el
                // Pixel: el ⋮ estaba en y=2213 y el toque abrió el diálogo «Add List» del FAB.
                if (cardTitle.visibleBounds.centerY() > device.displayHeight * 0.78) {
                    device.swipe(
                        device.displayWidth / 3, device.displayHeight * 70 / 100,
                        device.displayWidth / 3, device.displayHeight * 45 / 100,
                        10
                    )
                    waitFor(800)
                    cardTitle = findInColumn(By.text(cardName))
                        ?: throw AssertionError("Could not find card: $cardName tras subirla")
                }

                val cardBounds = cardTitle.visibleBounds
                val menuButton = device.findObjects(By.desc("Card options")).firstOrNull { menuBtn ->
                    Math.abs(menuBtn.visibleBounds.centerY() - cardBounds.centerY()) < 80
                } ?: throw AssertionError("Could not find 'Card options' button for card: $cardName")
                menuButton.click()
                waitFor(1000)
                return
            } catch (e: StaleObjectException) {
                if (intento == intentos - 1) throw e
                device.waitForIdle(1_000)
            }
        }
    }

    /**
     * Busca dentro de una **columna** del tablero, bajando a mano.
     *
     * No usa `findScrolling`: ése va con `By.scrollable(true)`, que devuelve el PRIMER contenedor
     * desplazable, y en el tablero ése es el **carrusel horizontal** de columnas. Pedirle
     * `Direction.DOWN` no mueve nada, así que una tarjeta recién creada —que nace al final de la
     * columna— no aparecía nunca por mucho que se insistiera.
     */
    protected fun findInColumn(
        selector: androidx.test.uiautomator.BySelector,
        maxScrolls: Int = 8,
    ): androidx.test.uiautomator.UiObject2? {
        device.findObject(selector)?.let { return it }
        // Primero SUBIR del todo y luego barrer hacia abajo. Bajando sin más sólo se encuentra lo
        // que está por debajo: si la columna venía desplazada de un test anterior, una tarjeta de
        // arriba —«Active Assigned»— no aparecía nunca.
        repeat(maxScrolls) {
            device.swipe(
                device.displayWidth / 3, device.displayHeight * 40 / 100,
                device.displayWidth / 3, device.displayHeight * 75 / 100,
                10
            )
            device.waitForIdle(400)
        }
        device.findObject(selector)?.let { return it }
        repeat(maxScrolls) {
            device.swipe(
                device.displayWidth / 3, device.displayHeight * 75 / 100,
                device.displayWidth / 3, device.displayHeight * 40 / 100,
                10
            )
            device.waitForIdle(800)
            device.findObject(selector)?.let { return it }
        }
        return null
    }

    protected fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    protected fun closeCardDetail() {
        val backButton = device.wait(Until.findObject(By.desc("Back")), TIMEOUT)
            ?: throw AssertionError("Could not find Back button")
        backButton.click()
        waitFor(1500)
    }

    // ==================== DENTRO DEL DETALLE ====================

    /**
     * Selecciona una pestaña **por su `testTag`**, no por el `contentDescription`.
     *
     * El tag (`card_tab_files`) no cambia cuando cambia la etiqueta que ve el usuario, que es lo
     * que rompió estos tests la última vez.
     */
    protected fun selectTab(tabName: String) {
        val tag = "card_tab_${tabName.lowercase()}"
        val tab = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            ?: throw AssertionError("Could not find tab: $tabName ($tag)")
        tab.click()
        waitFor(1500)
    }

    protected fun scrollDownInDetail() {
        device.swipe(
            device.displayWidth / 2, device.displayHeight * 3 / 4,
            device.displayWidth / 2, device.displayHeight / 4,
            10
        )
        waitFor(500)
    }

    protected fun scrollUpInDetail() {
        device.swipe(
            device.displayWidth / 2, device.displayHeight / 4,
            device.displayWidth / 2, device.displayHeight * 3 / 4,
            10
        )
        waitFor(500)
    }

    /**
     * Espera hasta [timeoutMs] a que aparezca un texto exacto, bajando por la pantalla.
     *
     * Hace falta un plazo, y no un `sleep` fijo, para las escrituras **sin red**: el repositorio
     * intenta el PUT primero y sólo escribe en local cuando la llamada se rinde, así que el valor
     * nuevo tarda unos seis segundos en salir en pantalla (medido: 6,03 s). Ver TESTING_PENDING.
     *
     * Mira SIN desplazarse, a propósito: una versión anterior bajaba en cada vuelta y en veinte
     * segundos se iba al final de la descripción, dejando fuera de pantalla justo la fila que
     * esperaba. Para eso está [findTextWithScroll]; esto es para un valor que cambia donde está.
     */
    protected fun waitForText(text: String, timeoutMs: Long = 20_000): Boolean {
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            clearA11yCache()
            if (device.findObject(By.text(text)) != null) return true
            device.waitForIdle(500)
        }
        return false
    }

    /**
     * ¿Se ve este `testTag`, subiendo primero por si la pestaña se quedó desplazada?
     *
     * Cada pestaña guarda su propio scroll, así que al volver a *Details* desde otra la página
     * puede seguir donde se la dejó y el panel de atributos quedarse arriba, fuera de pantalla.
     * Buscar sin moverse daba un rojo que decía «no está» cuando lo que pasaba es que no se veía.
     */
    protected fun findResScrollingUp(tag: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.res(tag)) != null) return true
        repeat(maxScrolls) {
            scrollUpInDetail()
            if (device.findObject(By.res(tag)) != null) return true
        }
        return false
    }

    /** Como [waitForText] pero por subcadena: espera en el sitio, sin desplazarse. */
    protected fun waitForTextContains(text: String, timeoutMs: Long = 20_000): Boolean {
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            clearA11yCache()
            if (device.findObject(By.textContains(text)) != null) return true
            device.waitForIdle(500)
        }
        return false
    }

    /** ¿Se ve este texto exacto, bajando si hace falta? */
    protected fun findTextWithScroll(text: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.text(text)) != null) return true
        repeat(maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.text(text)) != null) return true
        }
        return false
    }

    /** ¿Se ve algún texto que contenga esto, bajando si hace falta? */
    protected fun findTextContainsWithScroll(text: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.textContains(text)) != null) return true
        repeat(maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.textContains(text)) != null) return true
        }
        return false
    }
}
