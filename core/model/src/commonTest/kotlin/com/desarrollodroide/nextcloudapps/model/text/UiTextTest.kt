package com.desarrollodroide.nextcloudapps.model.text

import com.desarrollodroide.nextcloudapps.model.AppNotOnServerException
import com.desarrollodroide.nextcloudapps.model.HttpException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UiTextTest {

    @Test
    fun `the message of the app wins over everything else`() {
        val refused = InvalidInputException(UiMessage.CARD_TITLE_EMPTY)

        assertEquals(UiMessage.CARD_TITLE_EMPTY.text(), refused.uiText())
        assertEquals(UiMessage.CARD_TITLE_EMPTY.text(), refused.uiText(UiMessage.CARD_NOT_CREATED))
    }

    @Test
    fun `what the server says is shown as it comes`() {
        val refused = HttpException(403, "Permission denied")
        val disabled = "Creating boards has been disabled for your account."

        assertEquals(UiText.Raw("Permission denied"), refused.uiText(UiMessage.CARD_NOT_CREATED))
        assertEquals(UiText.Raw(disabled), HttpException(403, disabled).uiText(UiMessage.BOARD_NOT_CREATED))
    }

    @Test
    fun `a bare HTTP status comes with what could not be done`() {
        val error = HttpException(404, "Failed to create bookmark: 404 Not Found. Error: {}")
        val status = UiMessage.SERVER_ANSWERED.text("404 Not Found")

        assertEquals(status, error.uiText())
        assertEquals(
            UiMessage.WITH_REASON.text(UiMessage.BOOKMARK_NOT_SAVED.text(), status),
            error.uiText(UiMessage.BOOKMARK_NOT_SAVED)
        )
        assertEquals(error.uiText(UiMessage.TAG_NOT_RENAMED), UiMessage.TAG_NOT_RENAMED.because(error))
    }

    @Test
    fun `an app that the server does not have is told with what could not be done`() {
        val error = AppNotOnServerException("Failed to find the app: 404 Not Found")
        val told = error.uiText(UiMessage.NOTES_NOT_LOADED)

        assertEquals(UiMessage.WITH_REASON.text(UiMessage.NOTES_NOT_LOADED.text(), error.text), told)
        assertTrue(told.says(UiMessage.APP_NOT_ON_SERVER))
        assertTrue(error.uiText().says(UiMessage.APP_NOT_ON_SERVER))
        assertFalse(HttpException(503, "").uiText(UiMessage.NOTES_NOT_LOADED).says(UiMessage.APP_NOT_ON_SERVER))
        assertFalse(null.says(UiMessage.APP_NOT_ON_SERVER))
    }

    /** Not every technical text is written like the ones of the network layer. */
    @Test
    fun `an HTTP error that only talks about its code is told with the code`() {
        assertEquals(
            UiMessage.SERVER_ANSWERED.text("413"), HttpException(413, "photo.jpg: HTTP 413 Payload Too Large").uiText()
        )
        assertEquals(UiMessage.SERVER_ANSWERED.text("500"), HttpException(500, "").uiText())
        assertEquals(
            UiMessage.WITH_REASON.text(UiMessage.CARD_NOT_CREATED.text(), UiMessage.SERVER_ANSWERED.text("500")),
            HttpException(500, "").uiText(UiMessage.CARD_NOT_CREATED)
        )
    }

    /** The engines tell it in English and with the address of the server. */
    @Test
    fun `when the server cannot be reached the technical text is not shown`() {
        val notReached = UiMessage.SERVER_NOT_REACHED.text()

        for (
            message in listOf(
                "Request timeout has expired [url=https://cloud.example.com/bookmark, request_timeout=30000 ms]",
                "Connect timeout has expired [url=https://cloud.example.com, connect_timeout=10000 ms]",
                "Socket timeout has expired [url=https://cloud.example.com, socket_timeout=20000] ms",
                "Unable to resolve host \"cloud.example.com\": No address associated with hostname",
                "Failed to connect to /192.168.1.50:443",
                "Connection reset",
                "Exception in http request: Error Domain=NSURLErrorDomain Code=-1003 \"No se ha encontrado…\""
            )
        ) assertEquals(notReached, Exception(message).uiText(), message)

        assertEquals(
            UiMessage.WITH_REASON.text(UiMessage.BOOKMARK_NOT_SAVED.text(), notReached),
            Exception("Connection reset").uiText(UiMessage.BOOKMARK_NOT_SAVED)
        )
    }

    /** The pair of the one above: a site that the server cannot reach, or a certificate, are other matters. */
    @Test
    fun `a failure of something else keeps its text`() {
        val feed = "cURL error 7: Failed to connect to feeds.example.com port 443"
        val certificate = "Exception in http request: Error Domain=NSURLErrorDomain Code=-1202 \"…\""

        assertEquals(UiText.Raw(feed), HttpException(422, feed).uiText())
        assertEquals(UiText.Raw(certificate), Exception(certificate).uiText())
    }

    @Test
    fun `a failure that says nothing gives the fallback`() {
        assertNull(Exception().uiText())
        assertNull(Exception(" ").uiText())
        assertEquals(UiMessage.CARD_NOT_CREATED.text(), Exception().uiText(UiMessage.CARD_NOT_CREATED))
        assertEquals(UiMessage.TAG_NOT_RENAMED.text(), UiMessage.TAG_NOT_RENAMED.because(Exception()))
    }
}
