package com.nextcloud.apps.model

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
    val addedAt: Long = System.currentTimeMillis()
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
    data class Error(val message: String) : AuthResult()
}
