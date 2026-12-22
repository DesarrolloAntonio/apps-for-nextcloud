package com.desarrollodroide.nextcloudapps.model.text

import com.desarrollodroide.nextcloudapps.model.HttpException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

        assertEquals(UiText.Raw("Permission denied"), refused.uiText(UiMessage.CARD_NOT_CREATED))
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
    fun `a failure that says nothing gives the fallback`() {
        assertNull(Exception().uiText())
        assertNull(Exception(" ").uiText())
        assertEquals(UiMessage.CARD_NOT_CREATED.text(), Exception().uiText(UiMessage.CARD_NOT_CREATED))
        assertEquals(UiMessage.TAG_NOT_RENAMED.text(), UiMessage.TAG_NOT_RENAMED.because(Exception()))
    }
}
