package com.desarrollodroide.nextcloudapps.model

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.UserFacing
import com.desarrollodroide.nextcloudapps.model.text.text

/**
 * Exception thrown when an HTTP request fails
 */
open class HttpException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

/**
 * The server does not have the app that was asked, or has it turned off. It says nothing about the thing that was asked
 * for, so it counts as a 503: whatever is waiting to go up goes on waiting.
 */
class AppNotOnServerException(message: String) : HttpException(503, message), UserFacing {
    override val text: UiText = UiMessage.APP_NOT_ON_SERVER.text()
}
