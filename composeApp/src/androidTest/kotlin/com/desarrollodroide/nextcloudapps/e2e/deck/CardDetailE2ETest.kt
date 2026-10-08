package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for the Card Detail screen in Deck.
 *
 * Tests 1-7, 10-12: Read-only tests using "filter_tests" board (known card configurations).
 * Tests 8-9, 13: Modification tests using "card_tests" board (create temporary card, test, cleanup).
 *
 * Board: "filter_tests" stacks:
 * - "main": 11 cards (Active Simple, Active Bug, Active Both Labels, Active Assigned, etc.)
 * - "view options": 3 cards (Card With Image [has attachment], Archived Simple, Archived With Image)
 *
 * Board: "card_tests" stacks:
 * - "stack1": empty (tests create/delete temporary cards)
 *
 * Board setup: see E2E_SERVER_SETUP.md
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardDetailE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardDetailE2ETest : CardDetailE2EBase() {

    companion object {
        private const val FILTER_BOARD = "filter_tests"
        private const val CARD_BOARD = "card_tests"
    }

    // ==================== TEXT INPUT HELPERS ====================

    /**
     * Types text into a focused Compose BasicTextField using ADB shell `input text`.
     * BasicTextField doesn't respond to UIAutomator's .text setter,
     * so we inject keystrokes at the system level.
     * Spaces are encoded as %s for the `input text` command.
     */
    private fun typeTextViaShell(text: String) {
        // `input text` doesn't support spaces directly — encode them as %s
        val escaped = text.replace(" ", "%s")
        device.executeShellCommand("input text $escaped")
        waitFor(500)
    }

    // ==================== CARD CRUD HELPERS (for card_tests board) ====================

    private fun generateCardName(): String = "DETAIL_${System.currentTimeMillis().toString().takeLast(6)}"

    /**
     * «Add card» es el ÚLTIMO ítem de la columna, así que en cuanto la columna crece deja de estar
     * en pantalla —y en una `LazyColumn` lo que no está en pantalla no está en el árbol—. Hay que
     * bajar a buscarlo: si no, el rojo dice «no existe el botón» cuando lo que pasa es que la
     * columna tiene más tarjetas que antes. Pasó al acumularse las `DETAIL_*` de pasadas fallidas.
     */
    private fun clickAddCardButton() {
        // Se baja a mano y NO con `findScrolling`: en el tablero hay DOS contenedores
        // desplazables —el carrusel horizontal de columnas y la columna en sí—, y
        // `By.scrollable(true)` devuelve el primero, que es el horizontal. Pedirle `Direction.DOWN`
        // no mueve nada, así que se daban las vueltas sin que la pantalla cambiara.
        //
        // Y el acierto se comprueba por el DIÁLOGO, no por la posición del botón. Desde que la
        // barra de acciones flota, la lista pasa por debajo: el botón puede estar en el árbol con
        // sus límites correctos y aun así el toque se lo lleva la barra. Medir «¿está lo bastante
        // arriba?» con un porcentaje no vale —el hueco que deja la columna es justo el alto de la
        // barra, así que al final del scroll el botón se queda pegado a ella—. Tocar y mirar si
        // salió el diálogo sí vale, y se arregla solo subiendo un poco y repitiendo.
        repeat(6) {
            val boton = device.findObject(By.text("Add card"))
            if (boton == null) {
                device.swipe(
                    device.displayWidth / 3, device.displayHeight * 75 / 100,
                    device.displayWidth / 3, device.displayHeight * 40 / 100,
                    10
                )
                device.waitForIdle(800)
                return@repeat
            }
            // El `UiObject2` caduca si la columna se recompone entre buscarlo y tocarlo
            // (`StaleObjectException`, medido en el autopass 2026-10-07): se vuelve a buscar.
            try {
                boton.click()
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                device.waitForIdle(500)
                return@repeat
            }
            if (device.wait(Until.hasObject(By.textContains("Add Card to")), 3_000)) {
                waitFor(500)
                return
            }
            // El toque cayó en la barra: subir la columna un poco y volver a intentarlo.
            device.swipe(
                device.displayWidth / 3, device.displayHeight * 70 / 100,
                device.displayWidth / 3, device.displayHeight * 55 / 100,
                10
            )
            device.waitForIdle(800)
        }
        throw AssertionError(
            "No se pudo abrir el diálogo de «Add card»: o no se encuentra el botón en la columna, " +
                "o el toque lo intercepta la barra flotante."
        )
    }

    private fun enterCardTitle(title: String) {
        val dialogAppeared = device.wait(Until.hasObject(By.textContains("Add Card to")), TIMEOUT)
        if (!dialogAppeared) throw AssertionError("Add Card dialog did not appear")
        waitFor(500)
        val textFields = device.findObjects(By.clazz("android.widget.EditText"))
        val titleField = textFields.firstOrNull()
            ?: throw AssertionError("Could not find card title text field")
        titleField.click()
        waitFor(300)
        titleField.text = title
        waitFor(500)
    }

    private fun clickAddInDialog() {
        // Con espera. Buscaba «Add» sin esperar y, si no estaba, **pulsaba atrás**: sobre un
        // diálogo abierto eso lo cierra, y a partir de ahí el test seguía tecleando en un campo
        // que ya no era el suyo.
        val addButton = device.wait(Until.findObject(By.text("Add")), TIMEOUT)
            ?: throw AssertionError("El diálogo de «Add card» no ofrece el botón «Add»")
        addButton.click()
        waitFor(3000)
    }

    /**
     * Crea una tarjeta y **falla si no aparece**.
     *
     * Antes sólo sacaba una captura y seguía. Eso es lo que llenó `card_tests` de basura: si el
     * diálogo se quedaba abierto, los pasos siguientes escribían en el campo de título que aún
     * tenía el foco y acababa habiendo tarjetas llamadas «DETAIL_67664E2Edesc6766509» o
     * «E2E test comment 1788891487277» —el título, la descripción y hasta un comentario, todo
     * concatenado en el nombre—. Fallar aquí señala el paso que se rompió y no deja restos.
     */
    private fun createCard(cardName: String) {
        clickAddCardButton()
        enterCardTitle(cardName)
        clickAddInDialog()
        if (!device.wait(Until.hasObject(By.text(cardName)), LONG_TIMEOUT)) {
            takeScreenshot("create_card_failed_$cardName")
            throw AssertionError(
                "La tarjeta «$cardName» no aparece en la columna tras darle a «Add». Mirar si el " +
                    "diálogo se quedó abierto: lo que venga después escribiría en su campo de título."
            )
        }
    }

    private fun deleteCard(cardName: String) {
        try {
            // If we're still inside card detail, go back to board view
            for (i in 0 until 3) {
                if (device.findObject(By.desc("Back")) != null &&
                    device.findObject(By.desc("Details")) != null
                ) {
                    device.pressBack()
                    waitFor(1000)
                } else break
            }
            waitFor(500)
            if (device.findObject(By.text(cardName)) != null) {
                openCardMenu(cardName)
                clickMenuItem("Delete card")
                confirmDialog()
                waitFor(3000)
            }
        } catch (e: Throwable) {
            // Cleanup best-effort
        }
    }

    // ==================== READ-ONLY TESTS (filter_tests board) ====================

    /**
     * QA17-03-05: cerrar la tarjeta con el **Atrás del sistema** y volver a abrir la misma.
     *
     * El Atrás lo resolvía el NavHost interno sin avisar a quien guarda la tarjeta abierta, así que
     * el segundo intento ponía el mismo id y no se abría nada. `openCardDetail` falla con su propio
     * mensaje si el detalle no aparece.
     */
    @Test
    fun cardDetail_closedWithSystemBack_opensAgain() {
        launchAppAuthenticated()
        // Tablero con una sola tarjeta (la que crea el test): en «filter_tests» la columna de 11
        // tarjetas no volvía arriba y el test no llegaba ni a la primera comprobación.
        navigateToBoard(CARD_BOARD)
        val cardName = generateCardName()
        createCard(cardName)

        try {
            openCardDetail(cardName)
            device.pressBack()
            assertTrue(
                "El Atrás del sistema debería volver al tablero",
                device.wait(Until.gone(By.res("card_tab_details")), TIMEOUT)
            )

            openCardDetail(cardName)
            closeCardDetail()
        } finally {
            deleteCard(cardName)
        }
    }

    /**
     * Test 1: Open card detail from board view.
     * Tap on card → detail opens with title, back button, tabs.
     */
    @Test
    fun cardDetail_opensFromBoard() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Verify back button
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible", backButton)

        // Verify tabs exist
        val detailsTab = device.findObject(By.res("card_tab_details"))
        assertNotNull("Details tab should be visible", detailsTab)

        val filesTab = device.findObject(By.res("card_tab_files"))
        assertNotNull("Files tab should be visible", filesTab)

        closeCardDetail()
    }

    /**
     * Test 2: Navigate between all 4 tabs and verify each tab's content.
     * Details → Labels visible, Attachments → "No attachments yet",
     * Comments → "No comments yet", Activity → "Recent activity".
     */
    @Test
    fun cardDetail_navigateTabs() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Details tab (default) — verify key sections
        val detailsTab = device.findObject(By.res("card_tab_details"))
        assertNotNull("Details tab should exist", detailsTab)
        // «Active Simple» no tiene nada, así que sus atributos son chips, no filas: el de
        // etiquetas es el que abre su diálogo.
        assertTrue(
            "Labels chip should be visible",
            findResScrollingUp("card_attr_add_labels")
        )

        // Files tab — verify empty state
        selectTab("Files")
        val noAttachments = device.wait(Until.findObject(By.text("No attachments yet")), TIMEOUT)
        assertNotNull("'No attachments yet' should be visible", noAttachments)

        // Comments tab — verify empty state
        selectTab("Comments")
        val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
        assertNotNull("'No comments yet' should be visible", noComments)
        val commentInput = device.findObject(By.res("card_comment_input"))
        assertNotNull("Comment input should be visible", commentInput)

        // Activity tab — verify activity section
        selectTab("Activity")
        val activityHeader = device.wait(Until.findObject(By.text("Recent activity")), TIMEOUT)
        assertNotNull("'Recent activity' should be visible", activityHeader)

        // Back to Details
        selectTab("Details")
        waitFor(500)
        assertTrue(
            "Labels chip should still be visible in Details tab",
            findResScrollingUp("card_attr_add_labels")
        )

        closeCardDetail()
    }

    /**
     * Test 3: Card with label shows label chip in Details tab.
     * Open "Active Bug" → Bug label chip visible.
     */
    @Test
    fun cardDetail_showsLabels() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Bug")

        // Verify Bug label is visible in the detail
        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))

        closeCardDetail()
    }

    /**
     * Test 4: Card with multiple labels shows all label chips.
     * Open "Active Both Labels" → Bug + Feature labels visible.
     */
    @Test
    fun cardDetail_showsMultipleLabels() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Both Labels")

        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))
        assertTrue("Feature label should be visible", findTextWithScroll("Feature"))

        closeCardDetail()
    }

    /**
     * Test 5: Card with assigned user shows user info.
     * Open "Active Assigned" → the configured test username should be visible.
     */
    @Test
    fun cardDetail_showsAssignedUser() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Assigned")

        assertTrue(
            "Assigned user should be visible",
            findTextContainsWithScroll(E2ETestConfig.username)
        )

        closeCardDetail()
    }

    /**
     * Test 6: Card with due date shows the date.
     * Open "Active With Due" → date text visible.
     */
    @Test
    fun cardDetail_showsDueDate() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active With Due")

        // Due date is 2026-02-11 — look for formatted date
        assertTrue(
            "Due date should be visible",
            findTextContainsWithScroll("2026")
        )

        closeCardDetail()
    }

    /**
     * Test 7: Done card shows "Completed" status.
     * Open "Done Simple" → "Completed" text visible.
     */
    @Test
    fun cardDetail_showsCompletedStatus() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetailWithScroll("Done Simple")

        assertTrue(
            "'Completed' status should be visible",
            findTextWithScroll("Completed")
        )

        closeCardDetail()
    }

    // ==================== MODIFICATION TESTS (card_tests board) ====================

    /**
     * Test 8: Mark as done and unmark.
     * Create temp card → open detail → mark as done → verify "Completed" → unmark → verify reverted.
     */
    @Test
    fun cardDetail_markDoneAndUnmark() {
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)

        val cardName = generateCardName()
        createCard(cardName)

        try {
            openCardDetail(cardName)

            // Verify "Mark as done" button exists
            assertTrue(
                "'Mark as done' button should be visible",
                findTextWithScroll("Mark as done")
            )

            // Click "Mark as done"
            val markDoneButton = device.findObject(By.text("Mark as done"))
                ?: throw AssertionError("Could not find 'Mark as done' button")
            markDoneButton.click()

            // Con plazo y SIN desplazarse. Marcar hecha es un round-trip contra el servidor: a
            // mano tarda unos ocho segundos, y los 3 000 fijos de antes se quedaban cortos. Y
            // `findTextWithScroll` encima bajaba la página, dejando el botón fuera de pantalla
            // justo cuando iba a cambiar de rótulo.
            assertTrue(
                "'Completed' should be visible after marking done",
                waitForText("Completed", timeoutMs = 20_000)
            )

            // Desmarcar es volver a pulsar el MISMO botón, que ahora pone «Completed». Ya no hay
            // una X aparte («Unmark as done»): la acción principal es un botón partido encima de
            // las pestañas y alterna, en vez de vivir dentro de la pestaña Details.
            val unmarkButton = device.wait(Until.findObject(By.text("Completed")), TIMEOUT)
                ?: throw AssertionError("Could not find 'Completed' button to unmark")
            unmarkButton.click()

            assertTrue(
                "'Mark as done' should be visible after unmarking",
                waitForText("Mark as done", timeoutMs = 20_000)
            )

            closeCardDetail()
        } finally {
            // Cleanup: delete the temporary card
            deleteCard(cardName)
        }
    }

    /**
     * Test 9: Edit description.
     * Create temp card → open detail → edit description → save → close → reopen → verify persisted.
     */
    @Test
    fun cardDetail_editDescription() {
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)

        val cardName = generateCardName()
        val testDescription = "E2Edesc${System.currentTimeMillis().toString().takeLast(6)}"
        createCard(cardName)

        try {
            openCardDetail(cardName)

            // Scroll to description section
            findTextWithScroll("Description")

            // Click the edit button (pencil icon, contentDescription "Edit")
            val editButton = device.wait(Until.findObject(By.desc("Edit")), TIMEOUT)
                ?: throw AssertionError("Could not find Edit button for description")
            editButton.click()
            waitFor(1000)

            // Find the description text field and enter text
            // BasicTextField in Compose doesn't respond to UIAutomator's .text setter,
            // so we click the field to focus it and then paste from clipboard.
            // Por tag: el «primer EditText» de la pantalla es el TÍTULO de la tarjeta (cabecera), y
            // así acababa la descripción escrita en el título (autopass 2026-10-07).
            val descField = device.wait(
                Until.findObject(By.res("card_description_input")),
                TIMEOUT
            ) ?: throw AssertionError("Could not find description text field (card_description_input)")
            descField.click()
            waitFor(500)
            typeTextViaShell(testDescription)
            waitFor(500)

            // Dismiss keyboard/autocomplete suggestions before looking for Save button
            device.pressBack()
            waitFor(500)

            // Click save button (checkmark icon, contentDescription "Save")
            val saveButton = device.wait(Until.findObject(By.desc("Save")), TIMEOUT)
                ?: throw AssertionError("Could not find Save button")
            saveButton.click()
            waitFor(5000) // Wait for async network save to complete

            // Close card detail
            closeCardDetail()
            waitFor(3000)

            // Reopen card and verify description persisted
            openCardDetail(cardName)
            waitFor(3000)

            assertTrue(
                "Description should persist after saving",
                findTextContainsWithScroll(testDescription)
            )

            closeCardDetail()
        } finally {
            // Cleanup: delete the temporary card
            deleteCard(cardName)
        }
    }

    // ==================== NAVIGATION TEST ====================

    /**
     * Test 10: Back navigation from card detail.
     * Open card detail → press back → board view restored.
     */
    @Test
    fun cardDetail_backNavigation() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Verify we're in card detail
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible in card detail", backButton)

        // Press back
        closeCardDetail()

        // Verify board view is restored — card should be visible in the list again
        val cardInList = device.wait(Until.findObject(By.text("Active Simple")), TIMEOUT)
        assertNotNull("Card should be visible in board view after back", cardInList)
    }

    // ==================== ATTACHMENTS & COMMENTS TESTS ====================

    /**
     * Test 11: Card with attachment shows it in Attachments tab.
     * Swipe to "view options" stack → open "Card With Image" → Attachments tab → file visible.
     */
    @Test
    fun cardDetail_showsAttachment() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        // Swipe to "view options" stack where "Card With Image" lives
        swipeToNextStack()

        val card = device.wait(Until.findObject(By.text("Card With Image")), TIMEOUT)
        assertNotNull("'Card With Image' should be visible in view options stack", card)
        openCardDetail("Card With Image")

        // Go to Attachments tab
        selectTab("Files")

        // Should NOT show empty state — file should be listed
        val noAttachments = device.findObject(By.text("No attachments yet"))
        assertTrue(
            "Should NOT show 'No attachments yet' for card with attachment",
            noAttachments == null
        )

        // "Add attachment" button should still be visible (for adding more)
        val addButton = device.wait(Until.findObject(By.text("Add attachment")), TIMEOUT)
        assertNotNull("'Add attachment' button should be visible", addButton)

        closeCardDetail()
    }

    /**
     * Test 12: Card without comments shows empty state in Comments tab.
     * Open "Active Simple" → Comments tab → "No comments yet" + input field visible.
     */
    @Test
    fun cardDetail_commentsEmptyState() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Go to Comments tab
        selectTab("Comments")

        // Verify empty state
        val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
        assertNotNull("'No comments yet' should be visible", noComments)

        // Verify comment input field is present
        val commentInput = device.findObject(By.res("card_comment_input"))
        assertNotNull("Comment input placeholder should be visible", commentInput)

        // Verify send button exists
        val sendButton = device.findObject(By.desc("Send"))
        assertNotNull("Send button should be visible", sendButton)

        closeCardDetail()
    }

    /**
     * Test 13: Add a comment, verify it appears, then delete it.
     * Create temp card → open detail → Comments tab → write comment → send →
     * verify comment appears → delete comment → verify empty state.
     */
    @Test
    fun cardDetail_addAndDeleteComment() {
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)

        val cardName = generateCardName()
        val commentText = "E2E test comment ${System.currentTimeMillis()}"
        createCard(cardName)

        try {
            openCardDetail(cardName)

            // Go to Comments tab
            selectTab("Comments")
            waitFor(1000)

            // El estado vacío no sale hasta que la pestaña termina de pedir los comentarios al
            // servidor, y eso son los mismos ~8 s que el resto de round-trips. Con los 5 s de
            // `TIMEOUT` se comprobaba mientras aún cargaba.
            assertTrue(
                "'No comments yet' should be visible initially",
                waitForText("No comments yet", timeoutMs = 20_000)
            )

            // Find comment input and type text
            // Por tag, NO por «el primer EditText»: en el detalle hay DOS campos de texto —el
            // título de la tarjeta, en la cabecera, es un `BasicTextField`—, y el primero es ése.
            // Así es como el comentario acababa escrito en el título y quedaban tarjetas llamadas
            // «E2E test comment 1788884070694» en `card_tests`.
            val commentField = device.wait(
                Until.findObject(By.res("card_comment_input")),
                TIMEOUT
            ) ?: throw AssertionError("Could not find comment input field (card_comment_input)")
            commentField.click()
            waitFor(300)
            commentField.text = commentText
            waitFor(500)

            // Click send
            val sendButton = device.wait(Until.findObject(By.desc("Send")), TIMEOUT)
                ?: throw AssertionError("Could not find Send button")
            sendButton.click()

            // Con plazo y SIN desplazarse: publicar el comentario va al servidor y tarda unos seis
            // segundos. `findTextContainsWithScroll` además bajaba la página hasta tres veces, y
            // con eso el icono de borrar del comentario se quedaba fuera de pantalla — de ahí el
            // «Could not find Delete button on comment», que no tenía nada que ver con borrar.
            assertTrue(
                "Comment text should be visible after sending",
                waitForTextContains(commentText)
            )

            // Verify "No comments yet" is gone. Con plazo: el texto del comentario lo encuentra
            // `waitForTextContains` ya en el CAMPO, antes de que el envío vuelva del servidor, y en
            // ese instante el estado vacío sigue ahí (rojo del autopass 2026-10-07; a mano, al
            // llegar la respuesta desaparece).
            assertTrue(
                "'No comments yet' should be hidden after adding a comment",
                device.wait(Until.gone(By.text("No comments yet")), 20_000)
            )

            // ¡Ojo! «Delete» es también la descripción de la tecla de borrar de Gboard, y el
            // teclado sigue abierto tras enviar: `By.desc("Delete")` tocaba la TECLA y el diálogo
            // no salía nunca (medido con grabación de pantalla, autopass 2026-10-07). Se acota al
            // paquete de la app.
            val borrarDelComentario = By.desc("Delete").pkg(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.packageName
            )
            // Delete the comment. Con plazo largo: la fila del comentario acaba de llegar del
            // servidor y sus acciones tardan un poco más en estar en el árbol que su texto.
            val limite = System.currentTimeMillis() + 20_000
            var deleteButton = device.findObject(borrarDelComentario)
            while (deleteButton == null && System.currentTimeMillis() < limite) {
                device.waitForIdle(500)
                deleteButton = device.findObject(borrarDelComentario)
            }
            if (deleteButton == null) {
                takeScreenshot("comment_delete_not_found")
                throw AssertionError("Could not find Delete button on comment")
            }
            // Wait for confirmation dialog to appear (title: "Delete comment"). Se reintenta: la
            // fila del comentario se vuelve a pintar cuando llega la respuesta del servidor (la
            // optimista se sustituye por la real) y un toque en ese momento cae en la fila vieja
            // — a mano el diálogo sale siempre (autopass 2026-10-07).
            var dialogTitle: androidx.test.uiautomator.UiObject2? = null
            repeat(3) {
                if (dialogTitle != null) return@repeat
                try {
                    (device.findObject(borrarDelComentario) ?: deleteButton).click()
                } catch (e: androidx.test.uiautomator.StaleObjectException) {
                    // se busca de nuevo en la siguiente vuelta
                }
                dialogTitle = device.wait(Until.findObject(By.text("Delete comment")), 5_000)
            }
            assertNotNull("Delete confirmation dialog should appear", dialogTitle)

            // Click the "Delete" confirmation button in the dialog
            val confirmDelete = device.wait(Until.findObject(By.text("Delete")), TIMEOUT)
                ?: throw AssertionError("Could not find Delete confirmation button")
            confirmDelete.click()
            waitFor(3000)

            // Verify empty state is back
            val noCommentsRestored = device.wait(
                Until.findObject(By.text("No comments yet")),
                TIMEOUT
            )
            assertNotNull("'No comments yet' should be back after deleting comment", noCommentsRestored)

            closeCardDetail()
        } finally {
            deleteCard(cardName)
        }
    }
}
