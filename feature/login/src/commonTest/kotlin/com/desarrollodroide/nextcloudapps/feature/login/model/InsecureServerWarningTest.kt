package com.desarrollodroide.nextcloudapps.feature.login.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What matters in these tests is not the warning itself: it is that it does **NOT** fire on home
 * addresses. A false positive here scares someone who is doing it right.
 */
class InsecureServerWarningTest {

    @Test
    fun `does not warn with https`() {
        assertFalse(isInsecurePublicServer("https://cloud.example.com"))
        assertFalse(isInsecurePublicServer("https://192.168.1.50:8085"))
    }

    @Test
    fun `does not warn on local network addresses`() {
        listOf(
            "http://192.168.1.50:8085",
            "http://10.0.0.5",
            "http://172.16.4.4",
            "http://172.31.255.1",
            "http://127.0.0.1:8080",
            "http://localhost:8080",
            "http://169.254.1.1",
            "http://nas.local",
            "http://server.home.arpa",
            "http://nas",                      // a single label: it only resolves on your network
            "http://100.101.102.103",          // Tailscale range
            "http://cloud.example.ts.net",     // Tailscale name
            "http://[::1]:8080",
            "http://[fe80::1]",                // link-local
            "http://[fd12:3456::7]:8080",      // private IPv6 range
            "Http://nas.local"
        ).forEach { assertFalse(isInsecurePublicServer(it), "should not warn on $it") }
    }

    @Test
    fun `warns with http to the internet`() {
        listOf(
            "http://cloud.example.com",
            "http://cloud.example.com:8080",
            "http://cloud.mydomain.com/nextcloud",
            "http://8.8.8.8",
            "http://172.32.0.1",  // just outside 172.16-31
            "http://[2a01:db8:12::10]:8080",
            "http://[2a01:db8:12::10]",
            "HTTP://cloud.example.com"
        ).forEach { assertTrue(isInsecurePublicServer(it), "should warn on $it") }
    }

    @Test
    fun `does not choke on a user in the URL or on spaces`() {
        assertTrue(isInsecurePublicServer("  http://user@cloud.example.com  "))
        assertFalse(isInsecurePublicServer("http://user@192.168.1.50"))
    }

    @Test
    fun `an empty or half-typed URL does not warn`() {
        assertFalse(isInsecurePublicServer(""))
        assertFalse(isInsecurePublicServer("http://"))
        assertFalse(isInsecurePublicServer("cloud.example.com"))
    }
}
