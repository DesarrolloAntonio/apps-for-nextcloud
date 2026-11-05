package com.desarrollodroide.nextcloudapps.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLinksTest {

    @Test
    fun given_reportProblem_mailtoGoesToSupportWithEncodedSubjectAndBody() {
        val uri = AppLinks.reportProblemMailto("1.0.0 (7)", "Android 15 (API 35)", "Google Pixel 6a")

        assertTrue(uri.startsWith("mailto:${AppLinks.SUPPORT_EMAIL}?subject="))
        assertTrue(uri.contains("&body="))
        // Ni espacios ni saltos de línea sin codificar: algunos clientes de correo cortan ahí.
        assertFalse(uri.contains(' '))
        assertFalse(uri.contains('\n'))
        assertTrue(uri.contains(AppLinks.percentEncode("App: 1.0.0 (7)")))
        assertTrue(uri.contains(AppLinks.percentEncode("Device: Google Pixel 6a")))
    }

    @Test
    fun given_reservedAndNonAsciiChars_percentEncodeUsesUtf8() {
        assertEquals("a%20b%26c%3Dd", AppLinks.percentEncode("a b&c=d"))
        assertEquals("%E2%80%94", AppLinks.percentEncode("—"))
        assertEquals("Az09-._~", AppLinks.percentEncode("Az09-._~"))
    }
}
