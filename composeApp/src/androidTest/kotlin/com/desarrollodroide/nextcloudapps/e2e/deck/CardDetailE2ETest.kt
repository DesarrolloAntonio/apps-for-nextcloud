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
 * Tests 1-7, 10, 12: read-only tests. Each seeds its OWN column `QA_E2E_CardDetail_<n>` on
 * "filter_tests" through the Deck API with six cards of known configuration (see
 * `openSeededColumn`). Test 11 reads the seeded "Card With Image" of the "view options" column.
 * Tests 8-9, 13 and the system-back one: modification tests. Each creates its OWN column
 * `QA_E2E_CardDetail_<n>` on "card_tests" through the Deck API, works only inside it and deletes it
 * in tearDown (see [DeckTestApi]).
 *
 * Board: "filter_tests" — "view options": "Card With Image" [has attachment].
 *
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

        /** Tarjetas de la columna propia sembrada en `filter_tests` (ver [openSeededColumn]). */
        private const val SIMPLE = "Det Simple"
        private const val BUG = "Det Bug"
        private const val BOTH_LABELS = "Det Both Labels"
        private const val ASSIGNED = "Det Assigned"
        private const val WITH_DUE = "Det With Due"
        private const val DONE = "Det Done"
    }

    /**
     * Para los tests que sólo LEEN el detalle: columna propia `QA_E2E_CardDetail_<n>` en
     * `filter_tests` (que es donde están las etiquetas Bug/Feature), sembrada por API con seis
     * tarjetas de configuración conocida, y borrada en `tearDown`.
     *
     * Antes leían la columna «main», la de 11 tarjetas que también usan `FilterE2ETest` y
     * `CardAttributesE2ETest`: cualquier resto que dejara otra suite les cambiaba el contenido, y
     * en una columna tan larga el ⋮ de la tarjeta se buscaba bajando y caducaba (StaleObject).
     */
    private fun openSeededColumn() {
        val col = createOwnColumns(FILTER_BOARD).first()
        val b = col.boardId
        val s = col.id
        val bug = DeckTestApi.labelId(b, "Bug")
        DeckTestApi.createCard(b, s, SIMPLE, order = 0)
        DeckTestApi.createCard(b, s, BUG, order = 1).also { DeckTestApi.assignLabel(b, s, it, bug) }
        DeckTestApi.createCard(b, s, BOTH_LABELS, order = 2).also {
            DeckTestApi.assignLabel(b, s, it, bug)
            DeckTestApi.assignLabel(b, s, it, DeckTestApi.labelId(b, "Feature"))
        }
        DeckTestApi.createCard(b, s, ASSIGNED, order = 3).also {
            DeckTestApi.assignUser(b, s, it, E2ETestConfig.username)
        }
        DeckTestApi.createCard(b, s, WITH_DUE, order = 4, duedate = "2026-02-11T10:34:22+00:00")
        DeckTestApi.createCard(b, s, DONE, order = 5).also { DeckTestApi.markDone(b, s, it, DONE) }

        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        requireColumnShown()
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
     * Crea la columna propia del test en `card_tests` por API (antes de lanzar la app), abre el
     * tablero y la deja a la vista. Las tarjetas que cree el test van ahí y se borran con ella en
     * `tearDown`, pase lo que pase: ya no hay `DETAIL_*` sueltas en `stack1` (ver [DeckTestApi]).
     */
    private fun openOwnColumn() {
        createOwnColumns(CARD_BOARD)
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)
        requireColumnShown()
    }

    /** Crea una tarjeta en la columna propia y falla si no aparece en ella. */
    private fun createCard(cardName: String) = createCardInColumn(cardName)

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
        // Columna con una sola tarjeta (la que crea el test): en «filter_tests» la columna de 11
        // tarjetas no volvía arriba y el test no llegaba ni a la primera comprobación.
        openOwnColumn()
        val cardName = generateCardName()
        createCard(cardName)

        openCardDetail(cardName)
        device.pressBack()
        assertTrue(
            "El Atrás del sistema debería volver al tablero",
            device.wait(Until.gone(By.res("card_tab_details")), TIMEOUT)
        )

        openCardDetail(cardName)
        closeCardDetail()
    }

    /**
     * Test 1: Open card detail from board view.
     * Tap on card → detail opens with title, back button, tabs.
     */
    @Test
    fun cardDetail_opensFromBoard() {
        openSeededColumn()

        openCardDetail(SIMPLE)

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
        openSeededColumn()

        openCardDetail(SIMPLE)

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
        // Con plazo de red: la pestaña pide los adjuntos al servidor antes de pintar el vacío.
        assertTrue("'No attachments yet' should be visible", waitForText("No attachments yet", 20_000))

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
     * Open BUG → Bug label chip visible.
     */
    @Test
    fun cardDetail_showsLabels() {
        openSeededColumn()

        openCardDetail(BUG)

        // Verify Bug label is visible in the detail
        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))

        closeCardDetail()
    }

    /**
     * Test 4: Card with multiple labels shows all label chips.
     * Open BOTH_LABELS → Bug + Feature labels visible.
     */
    @Test
    fun cardDetail_showsMultipleLabels() {
        openSeededColumn()

        openCardDetail(BOTH_LABELS)

        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))
        assertTrue("Feature label should be visible", findTextWithScroll("Feature"))

        closeCardDetail()
    }

    /**
     * Test 5: Card with assigned user shows user info.
     * Open ASSIGNED → the configured test username should be visible.
     */
    @Test
    fun cardDetail_showsAssignedUser() {
        openSeededColumn()

        openCardDetail(ASSIGNED)

        assertTrue(
            "Assigned user should be visible",
            findTextContainsWithScroll(E2ETestConfig.username)
        )

        closeCardDetail()
    }

    /**
     * Test 6: Card with due date shows the date.
     * Open WITH_DUE → date text visible.
     */
    @Test
    fun cardDetail_showsDueDate() {
        openSeededColumn()

        openCardDetail(WITH_DUE)

        // Due date is 2026-02-11 — look for formatted date
        assertTrue(
            "Due date should be visible",
            findTextContainsWithScroll("2026")
        )

        closeCardDetail()
    }

    /**
     * Test 7: Done card shows "Completed" status.
     * Open DONE → "Completed" text visible.
     */
    @Test
    fun cardDetail_showsCompletedStatus() {
        openSeededColumn()

        openCardDetailWithScroll(DONE)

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
        openOwnColumn()

        val cardName = generateCardName()
        createCard(cardName)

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
    }

    /**
     * Test 9: Edit description.
     * Create temp card → open detail → edit description → save → close → reopen → verify persisted.
     */
    @Test
    fun cardDetail_editDescription() {
        openOwnColumn()

        val cardName = generateCardName()
        val testDescription = "E2Edesc${System.currentTimeMillis().toString().takeLast(6)}"
        createCard(cardName)

        openCardDetail(cardName)

        // Scroll to description section
        findTextWithScroll("Description")

        // El lápiz de la FILA «Description» (mismo alto que el rótulo), comprobando que entra en
        // edición —el lápiz pasa a ser «Save»— antes de seguir.
        //
        // ⚠️ En esta pantalla el árbol de accesibilidad que ve el test se queda VIEJO tras el toque:
        // la captura enseña el modo edición y `findObject` sigue viendo «Edit» y el texto de vacío
        // (medido 2026-10-09; un `uiautomator dump` desde la shell sí ve el cambio). Por eso se
        // limpia la caché de UiAutomation antes de cada búsqueda que depende del cambio. Sin esto,
        // el reintento volvía a «pulsar Edit» —que ya era ✓ Save— y salía del modo edición.
        val rotulo = device.wait(Until.findObject(By.text("Description")), TIMEOUT)
            ?: throw AssertionError("No se ve la sección Description")
        val y = rotulo.visibleBounds.centerY()
        val editButton = device.findObjects(By.desc("Edit")).firstOrNull {
            Math.abs(it.visibleBounds.centerY() - y) < 80
        } ?: throw AssertionError("Could not find Edit button for description")
        editButton.click()
        assertTrue(
            "La descripción debería entrar en edición al pulsar el lápiz",
            waitFresh(By.desc("Save")) != null
        )

        // Por tag: el «primer EditText» de la pantalla es el TÍTULO de la tarjeta (cabecera), y
        // así acababa la descripción escrita en el título (autopass 2026-10-07).
        val descField = waitFresh(By.res("card_description_input")) ?: run {
            takeScreenshot("desc_field_missing")
            throw AssertionError("Could not find description text field (card_description_input)")
        }
        descField.click()
        waitFor(500)
        typeTextViaShell(testDescription)
        waitFor(500)

        // SIN Atrás: con la descripción a medias el Atrás no esconde el teclado, abre «Discard
        // changes?» (medido 2026-10-09). El ✓ está en la cabecera de la sección, por encima del
        // teclado, así que se pulsa directamente.

        // Click save button (checkmark icon, contentDescription "Save")
        val saveButton = waitFresh(By.desc("Save")) ?: run {
            takeScreenshot("desc_save_missing")
            throw AssertionError("Could not find Save button")
        }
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
    }

    // ==================== NAVIGATION TEST ====================

    /**
     * Test 10: Back navigation from card detail.
     * Open card detail → press back → board view restored.
     */
    @Test
    fun cardDetail_backNavigation() {
        openSeededColumn()

        openCardDetail(SIMPLE)

        // Verify we're in card detail
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible in card detail", backButton)

        // Press back
        closeCardDetail()

        // Verify board view is restored — card should be visible in the list again
        val cardInList = device.wait(Until.findObject(By.text(SIMPLE)), TIMEOUT)
        assertNotNull("Card should be visible in board view after back", cardInList)
    }

    // ==================== ATTACHMENTS & COMMENTS TESTS ====================

    /**
     * Test 11: Card with attachment shows it in Attachments tab.
     * Swipe to "view options" stack → open "Card With Image" → Attachments tab → file visible.
     */
    @Test
    fun cardDetail_showsAttachment() {
        // Lee la tarjeta sembrada «Card With Image» de la columna «view options» (nadie escribe en
        // ella). Sin columna propia: subir un adjunto por API dejaría un fichero en Files.
        // Se busca DENTRO de esa columna; antes se deslizaba a ciegas «a la siguiente» y el ⋮ se
        // buscaba en toda la pantalla.
        val boardId = DeckTestApi.boardId(FILTER_BOARD)
        activeColumn = DeckTestApi.stacks(boardId).keys.first { it.trim() == "view options" }
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        requireColumnShown()

        val card = waitInColumn(By.text("Card With Image"), timeoutMs = TIMEOUT)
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
     * Open SIMPLE → Comments tab → "No comments yet" + input field visible.
     */
    @Test
    fun cardDetail_commentsEmptyState() {
        openSeededColumn()

        openCardDetail(SIMPLE)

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
        openOwnColumn()

        val cardName = generateCardName()
        val commentText = "E2E test comment ${System.currentTimeMillis()}"
        createCard(cardName)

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
    }
}
