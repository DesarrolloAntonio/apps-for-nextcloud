package com.desarrollodroide.nextcloudapps.model

import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.serialization.Serializable

@Serializable
data class NextcloudAccount(
    val id: String,
    val serverUrl: String,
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
)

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
