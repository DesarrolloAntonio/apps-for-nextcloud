package com.desarrollodroide.nextcloudapps.model

import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.serialization.Serializable

@Serializable
data class NextcloudAccount(
    val id: String,
    val serverUrl: String,
    /** What the requests are signed with and what they typed: it can be an e-mail. For the server they are [uid]. */
    val username: String,
    val displayName: String? = null,
    val email: String? = null,
    val appPassword: String,
    val avatarUrl: String? = null,
    val isActive: Boolean = false,
    /**
     * [appPassword] was created for this app when signing in, so it is deleted from the server when signing out. Not if
     * it comes from a code of the user, who may be using it in more places. Nor in the sessions that do not say it.
     */
    val ownsAppPassword: Boolean = false,
    /** The id the server gives to the user. `null` in the sessions that do not say it, until the server is asked. */
    val userId: String? = null,
) {
    /** Who the user is in what the server sends and is sent: the owner of a board, the author of a comment. */
    val uid: String get() = userId ?: username
}

@Serializable
data class LoginFlowResponse(
    val poll: PollEndpoint,
    val login: String
)

@Serializable
data class PollEndpoint(
    val token: String,
    val endpoint: String
)

@Serializable
data class PollResponse(
    val server: String,
    val loginName: String,
    val appPassword: String
)

@Serializable
data class AppPasswordResponse(
    val apppassword: String
)

sealed class AuthResult {
    data class Success(val account: NextcloudAccount) : AuthResult()
    data class Requires2FA(val loginFlowUrl: String, val pollData: PollEndpoint) : AuthResult()
    data class Error(val message: UiText) : AuthResult()
}
