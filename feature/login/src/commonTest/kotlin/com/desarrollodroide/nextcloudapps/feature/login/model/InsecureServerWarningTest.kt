package com.desarrollodroide.nextcloudapps.feature.login.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * AND-15. Lo importante de estos tests no es el aviso: es que **NO** salte en las direcciones de
 * casa. Un falso positivo aquí asusta a quien lo está haciendo bien.
 */
class InsecureServerWarningTest {

    @Test
    fun `no avisa con https`() {
        assertFalse(isInsecurePublicServer("https://cloud.example.com"))
        assertFalse(isInsecurePublicServer("https://192.168.1.50:8085"))
    }

    @Test
    fun `no avisa en direcciones de red local`() {
        listOf(
            "http://192.168.1.50:8085",
            "http://10.0.0.5",
            "http://172.16.4.4",
            "http://172.31.255.1",
            "http://127.0.0.1:8080",
            "http://localhost:8080",
            "http://169.254.1.1",
            "http://nas.local",
            "http://servidor.home.arpa",
            "http://nas",                      // una sola etiqueta: solo resuelve en tu red
            "http://100.101.102.103",          // rango de Tailscale
            "http://nube.example.ts.net"      // nombre de Tailscale
        ).forEach { assertFalse(isInsecurePublicServer(it), "no debería avisar en $it") }
    }

    @Test
    fun `avisa con http hacia internet`() {
        listOf(
            "http://cloud.example.com",
            "http://cloud.example.com:8080",
            "http://nube.midominio.es/nextcloud",
            "http://8.8.8.8",
            "http://172.32.0.1"   // justo fuera de 172.16-31
        ).forEach { assertTrue(isInsecurePublicServer(it), "debería avisar en $it") }
    }

    @Test
    fun `no se traga el usuario en la URL ni los espacios`() {
        assertTrue(isInsecurePublicServer("  http://user@cloud.example.com  "))
        assertFalse(isInsecurePublicServer("http://user@192.168.1.50"))
    }

    @Test
    fun `una URL vacía o a medio escribir no avisa`() {
        assertFalse(isInsecurePublicServer(""))
        assertFalse(isInsecurePublicServer("http://"))
        assertFalse(isInsecurePublicServer("cloud.example.com"))
    }
}
