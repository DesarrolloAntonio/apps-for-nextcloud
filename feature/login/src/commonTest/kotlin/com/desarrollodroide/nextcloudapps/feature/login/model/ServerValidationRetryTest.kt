package com.desarrollodroide.nextcloudapps.feature.login.model

import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Validating the URL without a network used to leave Connect disabled even after the network came
 * back. Failures that depend on the network or on a transient server state allow a retry; the
 * ones that will not change by insisting do not.
 */
class ServerValidationRetryTest {

    @Test
    fun `without network the user can retry`() {
        assertTrue(ServerValidationResult.UnknownHost.isRetryable())
        assertTrue(ServerValidationResult.ConnectionTimeout.isRetryable())
        assertTrue(ServerValidationResult.RequestTimeout.isRetryable())
    }

    @Test
    fun `a transient server state can be retried`() {
        assertTrue(ServerValidationResult.ServerError(502).isRetryable())
        assertTrue(ServerValidationResult.MaintenanceMode.isRetryable())
        assertTrue(ServerValidationResult.Unknown(cause = null).isRetryable())
    }

    @Test
    fun `an address that is not a Nextcloud does not get better by retrying`() {
        assertFalse(ServerValidationResult.NotNextcloud.isRetryable())
        assertFalse(ServerValidationResult.InvalidUrl.isRetryable())
        assertFalse(ServerValidationResult.NotInstalled.isRetryable())
        assertFalse(ServerValidationResult.TlsFailure("self-signed").isRetryable())
        assertFalse(ServerValidationResult.ClientError(403).isRetryable())
    }
}
