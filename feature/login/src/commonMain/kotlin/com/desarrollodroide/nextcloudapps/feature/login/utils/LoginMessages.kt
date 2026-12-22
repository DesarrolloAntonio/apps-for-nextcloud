package com.desarrollodroide.nextcloudapps.feature.login.utils

import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text

/** A short text the user can act on for each way the check of the server can end. */
internal fun ServerValidationResult.toUserMessage(): UiText = when (this) {
    is ServerValidationResult.Valid -> UiMessage.SERVER_CONNECTED.text(versionString)
    ServerValidationResult.InvalidUrl -> UiMessage.SERVER_URL_NOT_VALID.text()
    ServerValidationResult.UnknownHost -> UiMessage.SERVER_NOT_FOUND.text()
    ServerValidationResult.ConnectionTimeout -> UiMessage.SERVER_NOT_RESPONDING.text()
    ServerValidationResult.RequestTimeout -> UiMessage.SERVER_TOO_SLOW.text()
    is ServerValidationResult.TlsFailure -> UiMessage.SERVER_NOT_SECURE.text()
    ServerValidationResult.NotNextcloud -> UiMessage.SERVER_NOT_NEXTCLOUD.text()
    ServerValidationResult.NotInstalled -> UiMessage.SERVER_NOT_INSTALLED.text()
    ServerValidationResult.MaintenanceMode -> UiMessage.SERVER_IN_MAINTENANCE.text()
    is ServerValidationResult.ServerError -> UiMessage.SERVER_ERROR.text(statusCode)
    is ServerValidationResult.ClientError -> UiMessage.SERVER_REJECTED.text(statusCode)
    is ServerValidationResult.Unknown ->
        cause?.let { UiMessage.SERVER_NOT_VERIFIED_BECAUSE.text(it) } ?: UiMessage.SERVER_NOT_VERIFIED.text()
}

/**
 * Tailored message for the post-`/login/v2` endpoint probe. The server
 * is reachable (we just got a 200 back from it) but it told us to poll a
 * URL we can't reach — almost always an `overwrite.cli.url` issue,
 * unless the connection has just dropped. The browser has not been opened yet.
 */
internal fun ServerValidationResult.toPollEndpointMessage(pollUrl: String): UiText {
    val reason = when (this) {
        ServerValidationResult.UnknownHost -> UiMessage.LOGIN_ADDRESS_NOT_RESOLVED
        ServerValidationResult.ConnectionTimeout -> UiMessage.LOGIN_ADDRESS_NOT_CONNECTED
        ServerValidationResult.RequestTimeout -> UiMessage.LOGIN_ADDRESS_TOO_SLOW
        is ServerValidationResult.TlsFailure -> UiMessage.LOGIN_ADDRESS_NOT_SECURE
        else -> UiMessage.LOGIN_ADDRESS_NOT_REACHABLE
    }
    return UiMessage.LOGIN_CONTINUES_ELSEWHERE.text(reason.text(pollUrl))
}
