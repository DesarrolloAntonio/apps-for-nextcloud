package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UrlUtilsTest {

    @Test
    fun `every way of writing a server is accepted`() {
        listOf(
            "cloud.example.com", "https://cloud.example.com", "http://nas", "https://nas.local:8443/nextcloud",
            "http://192.168.1.10:8080", "localhost", "  https://cloud.example.com/  ",
            "https://[2a01:db8:12::10]:8080", "http://[::1]", "https://mi_nas.example.com", "https://miñambre.es",
            "HTTP://cloud.example.com", "Https://Cloud.Example.com"
        ).forEach { assertTrue(it.isValidServerUrl(), it) }
    }

    @Test
    fun `what cannot be a server is refused`() {
        listOf(
            "", "   ", "not a url", "http:// cloud.example.com", "https://", "ftp://cloud.example.com", "https://.com",
            "cloud..example.com", "-cloud.example.com", "cloud.example.com:99999", "cloud.example.com:", "cloud,example.com",
            "https://[2a01:db8", "user@cloud.example.com"
        ).forEach { assertFalse(it.isValidServerUrl(), it) }
    }

    @Test
    fun `the address is written always in the same way`() {
        mapOf(
            "cloud.example.com" to "https://cloud.example.com",
            "  https://cloud.example.com/ " to "https://cloud.example.com",
            "HTTP://nas:8080/nextcloud/" to "http://nas:8080/nextcloud",
            "Https://cloud.example.com" to "https://cloud.example.com",
            "[::1]:8080" to "https://[::1]:8080"
        ).forEach { (typed, expected) -> assertEquals(expected, typed.normalizeServerUrl()) }
    }
}
