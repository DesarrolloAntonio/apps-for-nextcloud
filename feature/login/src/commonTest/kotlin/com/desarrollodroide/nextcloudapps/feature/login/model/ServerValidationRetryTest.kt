package com.desarrollodroide.nextcloudapps.feature.login.model

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * QA-A1-02 (2026-09-11): validar la URL sin red dejaba Connect apagado aunque volviera la red. Los
 * fallos que dependen de la red o de un estado pasajero del servidor dejan reintentar; los que no
 * van a cambiar por insistir, no.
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
