package com.desarrollodroide.nextcloudapps.domain.usecase

import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

/** What the server would refuse for being too long is said while it is still on the screen. */
internal fun limit(text: String, max: Int) {
    if (text.length > max) throw InvalidInputException(UiMessage.TEXT_TOO_LONG.text(max))
}
