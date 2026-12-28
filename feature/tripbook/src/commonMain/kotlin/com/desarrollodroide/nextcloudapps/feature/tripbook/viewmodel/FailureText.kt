package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText

/**
 * What the user reads about this failure: what could not be done, and why if the app has words for it or the server says
 * them. What an exception says is for the log: a sync that stopped halfway, or a web page where there should be data.
 */
internal fun Throwable.failureText(whatFailed: UiMessage): UiText {
    val text = uiText(whatFailed)
    return if (text is UiText.Raw && this !is HttpException) whatFailed.text() else text
}

/** The same for a sync, with what was saved on screen. Only what did not get to the server is about the connection. */
internal fun Throwable.withSavedText(): UiText =
    if (uiText() == UiMessage.SERVER_NOT_REACHED.text()) UiMessage.SHOWING_SAVED_TRIPBOOK.text()
    else failureText(UiMessage.TRIPBOOK_NOT_SYNCED)
