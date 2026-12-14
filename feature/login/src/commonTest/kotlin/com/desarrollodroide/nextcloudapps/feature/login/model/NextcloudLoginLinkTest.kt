package com.desarrollodroide.nextcloudapps.feature.login.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * QR login. What matters here is not the happy path — that is a `split` — but that the parser
 * handles the two forms Nextcloud really produces and does not swallow garbage.
 */
class NextcloudLoginLinkTest {

    @Test
    fun `reads the QR as the server generates it`() {
        // Exact format of `AuthTokenSetupDialog.vue → qrUrl()`: user, password, server.
        val link = parseNextcloudLoginLink(
            "nc://login/user:antonio&password:abcde-12345-fghij&server:https://cloud.example.com"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("antonio", valid.loginName)
        assertEquals("abcde-12345-fghij", valid.password)
        assertEquals("https://cloud.example.com", valid.serverUrl)
        // The counterpart of the test below: here the password is already an app password and is used as is.
        assertFalse(valid.isOneTimeCode)
    }

    @Test
    fun `reads the one-time login QR`() {
        // The real QR of a Nextcloud 34.0.2 comes with `onetime-login`, not `login`. Accepting only
        // `nc://login/` sent it to NotALoginLink: "that code is not from Nextcloud" on a code that
        // was perfectly fine.
        val link = parseNextcloudLoginLink(
            "nc://onetime-login/user:Marta&password:AAAAA-BBBBB-CCCCC-DDDDD-EEEEE" +
                "&server:https://cloud.example.ts.net:8086"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("Marta", valid.loginName)
        assertEquals("AAAAA-BBBBB-CCCCC-DDDDD-EEEEE", valid.password)
        assertEquals("https://cloud.example.ts.net:8086", valid.serverUrl)
        // And the important part: that password is NOT an app password, it must be exchanged before use.
        assertTrue(valid.isOneTimeCode)
    }

    @Test
    fun `also reads the Login Flow v1 order`() {
        // The manual documents the redirect the other way round: server, user, password. If we
        // parsed by position instead of by key, the fields would come out crossed.
        val link = parseNextcloudLoginLink(
            "nc://login/server:https://cloud.mydomain.com/nextcloud&user:joe&password:secret"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("joe", valid.loginName)
        assertEquals("secret", valid.password)
        assertEquals("https://cloud.mydomain.com/nextcloud", valid.serverUrl)
    }

    @Test
    fun `decodes PHP urlencode with plus as a space`() {
        val link = parseNextcloudLoginLink(
            "nc://login/user:my+user&password:with%20space%26and%26ampersands&server:https://a.b"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("my user", valid.loginName)
        // The `%26` must NOT have split the field: it is split on `&` before decoding.
        assertEquals("with space&and&ampersands", valid.password)
    }

    @Test
    fun `a server without a protocol is assumed to be https`() {
        val link = parseNextcloudLoginLink("nc://login/user:a&password:b&server:cloud.example.com")

        assertEquals("https://cloud.example.com", assertIs<NextcloudLoginLink.Valid>(link).serverUrl)
    }

    @Test
    fun `what is not a Nextcloud link is told apart from what arrives broken`() {
        // The UI says different things in each case, so they cannot collapse into the same result.
        assertIs<NextcloudLoginLink.NotALoginLink>(parseNextcloudLoginLink("https://google.com"))
        assertIs<NextcloudLoginLink.NotALoginLink>(parseNextcloudLoginLink("WIFI:S:MyNet;T:WPA;P:1234;;"))
        assertIs<NextcloudLoginLink.NotALoginLink>(parseNextcloudLoginLink(""))

        assertIs<NextcloudLoginLink.Malformed>(parseNextcloudLoginLink("nc://login/user:a&password:b"))
        assertIs<NextcloudLoginLink.Malformed>(parseNextcloudLoginLink("nc://login/user:a&server:https://a.b"))
        assertIs<NextcloudLoginLink.Malformed>(parseNextcloudLoginLink("nc://login/password:b&server:https://a.b"))
    }

    @Test
    fun `a scheme other than http is rejected`() {
        // A `server:` with javascript: or file: has no business reaching the network layer.
        assertIs<NextcloudLoginLink.Malformed>(
            parseNextcloudLoginLink("nc://login/user:a&password:b&server:javascript:alert(1)")
        )
        assertIs<NextcloudLoginLink.Malformed>(
            parseNextcloudLoginLink("nc://login/user:a&password:b&server:file:///etc/passwd")
        )
    }

    @Test
    fun `the password does not appear in toString`() {
        // It is enough for someone to put this in a log to leak the whole account, and a
        // `data class` would reintroduce that on its own.
        val link = parseNextcloudLoginLink(
            "nc://login/user:antonio&password:MUST-NOT-LEAK&server:https://a.b"
        )

        val text = link.toString()
        assertFalse(text.contains("MUST-NOT-LEAK"), "the password leaked into toString: $text")
        assertTrue(text.contains("antonio"), "the user may appear, it helps debugging")
    }

    @Test
    fun `an IP with a port is not mistaken for a scheme`() {
        // The case of a server on the home network. The colon in `:8085` marks a PORT, and if the
        // parser took it for an unknown scheme it would reject the user's server.
        val link = parseNextcloudLoginLink("nc://login/user:a&password:b&server:192.168.1.50:8085")

        assertEquals("https://192.168.1.50:8085", assertIs<NextcloudLoginLink.Valid>(link).serverUrl)
    }

    @Test
    fun `keeps http without TLS instead of forcing https`() {
        // Many people run their Nextcloud at home without a certificate. Rewriting it to https
        // would lock them out; the insecurity warning is already given by `isInsecurePublicServer`.
        val link = parseNextcloudLoginLink("nc://login/user:a&password:b&server:http://192.168.1.50:8085")

        assertEquals("http://192.168.1.50:8085", assertIs<NextcloudLoginLink.Valid>(link).serverUrl)
    }

    @Test
    fun `a domain with a port and a subpath is kept whole`() {
        val link = parseNextcloudLoginLink(
            "nc://login/user:a&password:b&server:https://cloud.example.com:8443/nextcloud/"
        )

        // The trailing slash is removed so the URL matches the one the app already stores.
        assertEquals(
            "https://cloud.example.com:8443/nextcloud",
            assertIs<NextcloudLoginLink.Valid>(link).serverUrl
        )
    }

    @Test
    fun `tolerates surrounding spaces and uppercase in the scheme`() {
        val link = parseNextcloudLoginLink("  NC://LOGIN/user:a&password:b&server:https://a.b  ")

        assertIs<NextcloudLoginLink.Valid>(link)
    }
}
