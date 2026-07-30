package com.desarrollodroide.nextcloudapps.feature.login.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Login por QR. Lo que importa aquí no es el camino feliz —ese es un `split`— sino que el parser
 * aguante las dos formas que Nextcloud produce de verdad y que no se trague basura.
 */
class NextcloudLoginLinkTest {

    @Test
    fun `lee el QR tal y como lo genera el servidor`() {
        // Formato exacto de `AuthTokenSetupDialog.vue → qrUrl()`: user, password, server.
        val link = parseNextcloudLoginLink(
            "nc://login/user:antonio&password:abcde-12345-fghij&server:https://cloud.example.com"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("antonio", valid.loginName)
        assertEquals("abcde-12345-fghij", valid.password)
        assertEquals("https://cloud.example.com", valid.serverUrl)
        // La pareja del test de abajo: aquí la contraseña ya es de aplicación y se usa tal cual.
        assertFalse(valid.isOneTimeCode)
    }

    @Test
    fun `lee el QR de inicio de sesion de un solo uso`() {
        // El QR real de un Nextcloud 34.0.2 sale con `onetime-login`, no con `login`. Aceptar solo
        // `nc://login/` lo mandaba a NotALoginLink: «ese código no es de Nextcloud» sobre un código
        // que era perfecto.
        val link = parseNextcloudLoginLink(
            "nc://onetime-login/user:Marta&password:AAAAA-BBBBB-CCCCC-DDDDD-EEEEE" +
                "&server:https://nube.example.ts.net:8086"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("Marta", valid.loginName)
        assertEquals("AAAAA-BBBBB-CCCCC-DDDDD-EEEEE", valid.password)
        assertEquals("https://nube.example.ts.net:8086", valid.serverUrl)
        // Y lo importante: esa contraseña NO es de aplicación, hay que canjearla antes de usarla.
        assertTrue(valid.isOneTimeCode)
    }

    @Test
    fun `lee tambien el orden del Login Flow v1`() {
        // El manual documenta el redirect al revés: server, user, password. Si parseáramos por
        // posición en vez de por clave, esto saldría con los campos cruzados.
        val link = parseNextcloudLoginLink(
            "nc://login/server:https://nube.midominio.es/nextcloud&user:pepe&password:secreto"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("pepe", valid.loginName)
        assertEquals("secreto", valid.password)
        assertEquals("https://nube.midominio.es/nextcloud", valid.serverUrl)
    }

    @Test
    fun `decodifica el urlencode de PHP con el mas como espacio`() {
        val link = parseNextcloudLoginLink(
            "nc://login/user:mi+usuario&password:con%20espacio%26y%26ampersands&server:https://a.b"
        )

        val valid = assertIs<NextcloudLoginLink.Valid>(link)
        assertEquals("mi usuario", valid.loginName)
        // El `%26` NO puede haber partido el campo: se separa por `&` antes de decodificar.
        assertEquals("con espacio&y&ampersands", valid.password)
    }

    @Test
    fun `un servidor sin protocolo se asume https`() {
        val link = parseNextcloudLoginLink("nc://login/user:a&password:b&server:cloud.example.com")

        assertEquals("https://cloud.example.com", assertIs<NextcloudLoginLink.Valid>(link).serverUrl)
    }

    @Test
    fun `lo que no es un enlace de Nextcloud se distingue de lo que viene roto`() {
        // La UI dice cosas distintas en cada caso, así que no pueden colapsar al mismo resultado.
        assertIs<NextcloudLoginLink.NotALoginLink>(parseNextcloudLoginLink("https://google.com"))
        assertIs<NextcloudLoginLink.NotALoginLink>(parseNextcloudLoginLink("WIFI:S:MiRed;T:WPA;P:1234;;"))
        assertIs<NextcloudLoginLink.NotALoginLink>(parseNextcloudLoginLink(""))

        assertIs<NextcloudLoginLink.Malformed>(parseNextcloudLoginLink("nc://login/user:a&password:b"))
        assertIs<NextcloudLoginLink.Malformed>(parseNextcloudLoginLink("nc://login/user:a&server:https://a.b"))
        assertIs<NextcloudLoginLink.Malformed>(parseNextcloudLoginLink("nc://login/password:b&server:https://a.b"))
    }

    @Test
    fun `un esquema que no sea http rebota`() {
        // Un `server:` con javascript: o file: no tiene por qué llegar a la capa de red.
        assertIs<NextcloudLoginLink.Malformed>(
            parseNextcloudLoginLink("nc://login/user:a&password:b&server:javascript:alert(1)")
        )
        assertIs<NextcloudLoginLink.Malformed>(
            parseNextcloudLoginLink("nc://login/user:a&password:b&server:file:///etc/passwd")
        )
    }

    @Test
    fun `la contraseña no aparece en el toString`() {
        // Basta con que alguien meta esto en un log para filtrar la cuenta entera: es el agujero
        // que arreglamos en DATA-43 e IOS-20, y un `data class` lo reintroduciría solo.
        val link = parseNextcloudLoginLink(
            "nc://login/user:antonio&password:NO-DEBE-SALIR&server:https://a.b"
        )

        val text = link.toString()
        assertFalse(text.contains("NO-DEBE-SALIR"), "la contraseña se ha filtrado en el toString: $text")
        assertTrue(text.contains("antonio"), "el usuario sí puede salir, ayuda a depurar")
    }

    @Test
    fun `una IP con puerto no se confunde con un esquema`() {
        // El caso de un NAS en la red de casa. Los dos puntos de `:8085` son un PUERTO, y si el
        // parser los tomara por un esquema desconocido rechazaría el servidor del usuario.
        val link = parseNextcloudLoginLink("nc://login/user:a&password:b&server:192.168.1.50:8085")

        assertEquals("https://192.168.1.50:8085", assertIs<NextcloudLoginLink.Valid>(link).serverUrl)
    }

    @Test
    fun `respeta http sin TLS en vez de forzar https`() {
        // Mucha gente tiene su Nextcloud en casa sin certificado. Reescribirlo a https lo dejaría
        // sin poder entrar; el aviso de inseguridad ya lo da `isInsecurePublicServer`.
        val link = parseNextcloudLoginLink("nc://login/user:a&password:b&server:http://192.168.1.50:8085")

        assertEquals("http://192.168.1.50:8085", assertIs<NextcloudLoginLink.Valid>(link).serverUrl)
    }

    @Test
    fun `un dominio con puerto y subruta se conserva entero`() {
        val link = parseNextcloudLoginLink(
            "nc://login/user:a&password:b&server:https://cloud.example.com:8443/nextcloud/"
        )

        // La barra final se quita para que la URL case con la que ya guarda la app.
        assertEquals(
            "https://cloud.example.com:8443/nextcloud",
            assertIs<NextcloudLoginLink.Valid>(link).serverUrl
        )
    }

    @Test
    fun `tolera espacios alrededor y mayusculas en el esquema`() {
        val link = parseNextcloudLoginLink("  NC://LOGIN/user:a&password:b&server:https://a.b  ")

        assertIs<NextcloudLoginLink.Valid>(link)
    }
}
