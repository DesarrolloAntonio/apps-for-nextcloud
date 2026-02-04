package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.platform.app.InstrumentationRegistry

/**
 * Configuration for E2E tests.
 * Reads credentials from instrumentation arguments passed via build.gradle.kts
 */
object E2ETestConfig {

    val serverUrl: String by lazy {
        getArgument("e2e_server_url")
    }

    val username: String by lazy {
        getArgument("e2e_username")
    }

    val appPassword: String by lazy {
        getArgument("e2e_app_password")
    }

    val isConfigured: Boolean by lazy {
        serverUrl.isNotBlank() && username.isNotBlank() && appPassword.isNotBlank()
    }

    private fun getArgument(key: String): String {
        return InstrumentationRegistry
            .getArguments()
            .getString(key, "") ?: ""
    }

    /**
     * Generates the JSON representation of a NextcloudAccount for injection
     */
    fun generateAccountJson(): String {
        val accountId = "$username@$serverUrl"
        return """
            {
                "id": "$accountId",
                "serverUrl": "$serverUrl",
                "username": "$username",
                "displayName": "$username",
                "appPassword": "$appPassword",
                "isActive": true
            }
        """.trimIndent()
    }
}
