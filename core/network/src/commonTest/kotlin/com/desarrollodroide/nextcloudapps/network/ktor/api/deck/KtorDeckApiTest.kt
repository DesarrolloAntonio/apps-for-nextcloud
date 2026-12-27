package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorDeckApiTest {

    private val server = RecordingServer()
    private val api = KtorDeckApi(server.client, server.sessionProvider, server.json)

    private suspend fun assertSends(request: String, isOcs: Boolean = false, call: suspend KtorDeckApi.() -> Any?) =
        server.assertSends(request, base = "/index.php/apps/deck/api/v1.1", isOcs = isOcs) { api.call() }

    // ── What goes out ────────────────────────────────────────────────────────

    @Test
    fun `boards are read and changed`() = runTest {
        assertSends("GET /boards", isOcs = true) { getBoards() }
        assertSends("GET /boards?details=true", isOcs = true) { getBoards(details = true) }
        assertSends("GET /boards/7") { getBoard(7) }
        assertSends("""POST /boards {"title":"Plans","color":"0082c9"}""") { createBoard("Plans", "0082c9") }
        assertSends("PUT /boards/7 {}") { updateBoard(7) }
        assertSends("""PUT /boards/7 {"title":"Plans","color":"0082c9","archived":true}""") {
            updateBoard(7, title = "Plans", color = "0082c9", archived = true)
        }
        assertSends("DELETE /boards/7") { deleteBoard(7) }
    }

    /** They are not in the API, but in the web, which without the OCS header takes them for a forged request. */
    @Test
    fun `cloning and transferring a board go to the web`() = runTest {
        val web = "/index.php/apps/deck"

        server.assertSends(
            """POST /boards/7/clone {"withCards":false,"withAssignments":false,"withLabels":false,""" +
                """"withDueDate":false,"moveCardsToLeftStack":false,"restoreArchivedCards":false}""",
            base = web,
            isOcs = true
        ) { api.cloneBoard(7) }
        server.assertSends(
            """POST /boards/7/clone {"withCards":true,"withAssignments":true,"withLabels":true,""" +
                """"withDueDate":true,"moveCardsToLeftStack":true,"restoreArchivedCards":true}""",
            base = web,
            isOcs = true
        ) {
            api.cloneBoard(
                7,
                withCards = true,
                withAssignments = true,
                withLabels = true,
                withDueDate = true,
                moveCardsToLeftStack = true,
                restoreArchivedCards = true
            )
        }
        server.assertSends("""PUT /boards/7/transferOwner {"newOwner":"bea"}""", base = web, isOcs = true) {
            api.transferBoardOwner(7, "bea")
        }
    }

    @Test
    fun `the people of a board are added and changed and removed`() = runTest {
        assertSends(
            """POST /boards/7/acl {"type":0,"participant":"bea",""" +
                """"permissionEdit":false,"permissionShare":false,"permissionManage":false}"""
        ) { addAcl(7, type = 0, participant = "bea") }
        assertSends(
            """POST /boards/7/acl {"type":1,"participant":"team",""" +
                """"permissionEdit":true,"permissionShare":true,"permissionManage":true}"""
        ) {
            addAcl(7, 1, "team", permissionEdit = true, permissionShare = true, permissionManage = true)
        }
        assertSends("""PUT /boards/7/acl/5 {"permissionEdit":true}""") { updateAcl(7, 5, permissionEdit = true) }
        assertSends("""PUT /boards/7/acl/5 {"permissionEdit":false,"permissionShare":true,"permissionManage":true}""") {
            updateAcl(7, 5, permissionEdit = false, permissionShare = true, permissionManage = true)
        }
        assertSends("DELETE /boards/7/acl/5") { deleteAcl(7, 5) }
    }

    @Test
    fun `lists are read and changed`() = runTest {
        assertSends("GET /boards/7/stacks") { getStacks(7) }
        assertSends("GET /boards/7/stacks/archived") { getArchivedStacks(7) }
        assertSends("""POST /boards/7/stacks {"title":"To do","order":999}""") { createStack(7, "To do") }
        assertSends("""POST /boards/7/stacks {"title":"To do","order":1}""") { createStack(7, "To do", order = 1) }
        assertSends("""PUT /boards/7/stacks/2 {"title":"Doing"}""") { updateStack(7, 2, title = "Doing") }
        assertSends("""PUT /boards/7/stacks/2 {"title":"Doing","order":3}""") { updateStack(7, 2, "Doing", 3) }
        assertSends("DELETE /boards/7/stacks/2") { deleteStack(7, 2) }
    }

    @Test
    fun `cards are read and changed`() = runTest {
        assertSends("GET /boards/7/stacks/2/cards/3") { getCard(7, 2, 3) }
        assertSends("""POST /boards/7/stacks/2/cards {"title":"Buy milk","type":"plain","order":999}""") {
            createCard(7, 2, "Buy milk")
        }
        assertSends(
            """POST /boards/7/stacks/2/cards {"title":"Buy milk","type":"plain","order":1,""" +
                """"description":"Two","duedate":"2030-01-02T10:00:00+00:00"}"""
        ) { createCard(7, 2, "Buy milk", description = "Two", order = 1, duedate = "2030-01-02T10:00:00+00:00") }
        assertSends(
            """PUT /boards/7/stacks/2/cards/3 {"title":"Buy milk","description":"Two","type":"plain","owner":"qa",""" +
                """"order":1,"duedate":"2030-01-02","archived":true,"done":"2030-01-01","color":"ff0000",""" +
                """"startdate":"2029-12-31"}"""
        ) {
            updateCard(
                7, 2, 3,
                title = "Buy milk",
                description = "Two",
                type = "plain",
                owner = "qa",
                order = 1,
                duedate = "2030-01-02",
                archived = true,
                done = "2030-01-01",
                color = "ff0000",
                startdate = "2029-12-31"
            )
        }
        assertSends("DELETE /boards/7/stacks/2/cards/3") { deleteCard(7, 2, 3) }
        server.assertSends(
            """POST /cards/3/clone {"targetStackId":4}""", base = "/ocs/v2.php/apps/deck/api/v1.1", isOcs = true
        ) { api.cloneCard(3, targetStackId = 4) }
    }

    /** The server keeps the color it has if it is not told anything about it. */
    @Test
    fun `a card without a color says so`() = runTest {
        assertSends("""PUT /boards/7/stacks/2/cards/3 {"title":"Buy milk","color":null}""") {
            updateCard(7, 2, 3, title = "Buy milk")
        }
    }

    @Test
    fun `a card is moved in the list where it ends up`() = runTest {
        assertSends("""PUT /boards/7/stacks/2/cards/3/reorder {"order":1,"stackId":2}""") { reorderCard(7, 2, 3, 1) }
        assertSends("""PUT /boards/7/stacks/4/cards/3/reorder {"order":1,"stackId":4}""") {
            reorderCard(7, 2, 3, order = 1, newStackId = 4)
        }
    }

    @Test
    fun `people and labels are put on a card and taken off`() = runTest {
        assertSends("""PUT /boards/7/stacks/2/cards/3/assignUser {"userId":"bea"}""") { assignUser(7, 2, 3, "bea") }
        assertSends("""PUT /boards/7/stacks/2/cards/3/unassignUser {"userId":"bea"}""") {
            unassignUser(7, 2, 3, "bea")
        }
        assertSends("""PUT /boards/7/stacks/2/cards/3/assignLabel {"labelId":4}""") { assignLabel(7, 2, 3, 4) }
        assertSends("""PUT /boards/7/stacks/2/cards/3/removeLabel {"labelId":4}""") { removeLabel(7, 2, 3, 4) }
    }

    @Test
    fun `the labels of a board are changed`() = runTest {
        assertSends("""POST /boards/7/labels {"title":"Urgent","color":"ff0000"}""") {
            createLabel(7, "Urgent", "ff0000")
        }
        assertSends("""PUT /boards/7/labels/4 {"title":"Later"}""") { updateLabel(7, 4, title = "Later") }
        assertSends("""PUT /boards/7/labels/4 {"title":"Later","color":"00ff00"}""") {
            updateLabel(7, 4, "Later", "00ff00")
        }
        assertSends("DELETE /boards/7/labels/4") { deleteLabel(7, 4) }
    }

    // ── Asking only for what has changed ─────────────────────────────────────

    private fun sentHeader(name: String) = server.requests.last().headers[name]

    @Test
    fun `the boards go with the ETag and the date as they were given`() = runTest {
        server.answer = "[]"

        api.getBoards(modifiedSince = "Tue, 01 Jan 2030 10:00:00 GMT", ifNoneMatch = "abc")
        assertEquals("abc", sentHeader(HttpHeaders.IfNoneMatch))
        assertEquals("Tue, 01 Jan 2030 10:00:00 GMT", sentHeader(HttpHeaders.IfModifiedSince))

        api.getBoards()
        assertNull(sentHeader(HttpHeaders.IfNoneMatch))
        assertNull(sentHeader(HttpHeaders.IfModifiedSince))
    }

    /** It is kept without the quotes, and the server only recognises it with them. */
    @Test
    fun `the ETag of a board and of its lists goes with quotes`() = runTest {
        for ((kept, sent) in listOf("abc" to "\"abc\"", " \"abc\" " to "\"abc\"", "W/abc" to "W/\"abc\"")) {
            server.answer = BOARD
            api.getBoard(7, ifNoneMatch = kept)
            assertEquals(sent, sentHeader(HttpHeaders.IfNoneMatch))

            server.answer = "[]"
            api.getStacks(7, ifNoneMatch = kept)
            assertEquals(sent, sentHeader(HttpHeaders.IfNoneMatch))
        }

        api.getStacks(7)
        assertNull(sentHeader(HttpHeaders.IfNoneMatch))
    }

    @Test
    fun `what has not changed is not an error`() = runTest {
        server.status = HttpStatusCode.NotModified

        assertFailsWith<NotModifiedException> { api.getBoards(ifNoneMatch = "abc") }
        assertFailsWith<NotModifiedException> { api.getBoard(7, ifNoneMatch = "abc") }
        assertFailsWith<NotModifiedException> { api.getStacks(7, ifNoneMatch = "abc") }
    }

    // ── What comes back ──────────────────────────────────────────────────────

    @Test
    fun `boards and lists come with their ETag`() = runTest {
        server.etag = "\"abc\""

        server.answer = "[$BOARD]"
        val boards = api.getBoards()
        assertEquals(listOf(7) to "\"abc\"", boards.boards.map { it.id } to boards.etag)

        server.answer = "[$LIST]"
        val lists = api.getStacks(7)
        assertEquals(listOf(2) to "\"abc\"", lists.stacks.map { it.id } to lists.etag)

        server.etag = null
        assertNull(api.getStacks(7).etag)
    }

    @Test
    fun `what the server answers is read`() = runTest {
        server.answer = BOARD
        val boards = listOf(api.getBoard(7), api.createBoard("Plans", "0082c9"), api.updateBoard(7), api.cloneBoard(7))
        assertEquals(listOf(7, 7, 7, 7), boards.map { it.id })

        server.answer = LIST
        val lists = listOf(api.createStack(7, "To do"), api.updateStack(7, 2))
        assertEquals(listOf(2, 2), lists.map { it.id })
        server.answer = "[$LIST]"
        assertEquals(listOf(2), api.getArchivedStacks(7).map { it.id })

        server.answer = CARD
        val cards = listOf(
            api.getCard(7, 2, 3), api.createCard(7, 2, "Buy milk"), api.updateCard(7, 2, 3), api.cloneCard(3, 4)
        )
        assertEquals(listOf(3, 3, 3, 3), cards.map { it.id })

        server.answer = """{"id":4,"title":"Urgent","color":"ff0000"}"""
        val labels = listOf(api.createLabel(7, "Urgent", "ff0000"), api.updateLabel(7, 4))
        assertEquals(listOf(4, 4), labels.map { it.id })

        server.answer = """{"id":5,"participant":$PERSON,"type":0,"boardId":7}"""
        val people = listOf(api.addAcl(7, 0, "bea"), api.updateAcl(7, 5))
        assertEquals(listOf(5, 5), people.map { it.id })

        server.answer = """{"id":6,"participant":$PERSON,"cardId":3}"""
        assertEquals(6, api.assignUser(7, 2, 3, "bea").id)
    }

    /** Moving a card answers with the whole list, and in it the owner of each card is only the name. */
    @Test
    fun `the cards of a list that has been reordered keep all they have`() = runTest {
        server.answer = """[${CARD.replace(PERSON, "\"bea\"").replace("}", ""","color":"ff0000"}""")}]"""

        val card = api.reorderCard(7, 2, 3, order = 1).single()

        assertEquals(listOf<Any?>(3, "bea", "ff0000"), listOf(card.id, card.owner.uid, card.color))
    }

    @Test
    fun `nothing is expected in the answer of what only does something`() = runTest {
        server.answer = ""

        api.deleteBoard(7)
        api.deleteAcl(7, 5)
        api.deleteStack(7, 2)
        api.deleteCard(7, 2, 3)
        api.unassignUser(7, 2, 3, "bea")
        api.assignLabel(7, 2, 3, 4)
        api.removeLabel(7, 2, 3, 4)
        api.deleteLabel(7, 4)
        api.transferBoardOwner(7, "bea")

        assertEquals(9, server.asked.size)
    }

    /** It does not mean that the session has expired: it is what anybody who is not the owner gets. */
    @Test
    fun `only the owner transfers a board`() = runTest {
        server.status = HttpStatusCode.Unauthorized

        val refusal = assertFailsWith<NotPossibleException> { api.transferBoardOwner(7, "bea") }

        assertEquals(UiMessage.TRANSFER_NEEDS_OWNER.text(), refusal.text)
        assertEquals(401, assertFailsWith<HttpException> { api.cloneBoard(7) }.statusCode)
    }

    private companion object {
        const val PERSON = """{"primaryKey":"bea","uid":"bea","displayname":"Bea"}"""
        const val BOARD = """{"id":7,"title":"Plans","owner":$PERSON,"color":"0082c9","lastModified":1}"""
        const val LIST = """{"id":2,"title":"To do","boardId":7,"lastModified":1,"order":0}"""
        const val CARD = """{"owner":$PERSON,"id":3,"title":"Buy milk","stackId":2,"lastModified":1,"createdAt":1}"""
    }
}
