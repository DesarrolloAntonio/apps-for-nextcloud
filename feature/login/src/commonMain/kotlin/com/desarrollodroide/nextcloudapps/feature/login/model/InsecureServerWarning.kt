package com.desarrollodroide.nextcloudapps.feature.login.model

/**
 * AND-15: avisar cuando el servidor va **sin cifrar y por internet**.
 *
 * La app permite `http://` a propósito, porque mucha gente tiene su Nextcloud en el router de casa
 * sin certificado y bloquearlo la dejaría fuera. El riesgo real no es el `http` en sí, es el `http`
 * **hacia una dirección pública**: ahí cualquiera que comparta la red del camino puede leer la
 * contraseña y el contenido.
 *
 * Esto NO se puede resolver en el `network-security-config` de Android: solo admite dominios o IPs
 * concretas, no rangos, y la dirección la escribe el usuario al entrar. Por eso se decide aquí, que
 * es donde se conoce.
 *
 * Se **avisa**, no se bloquea: un homelab con DNS dinámico y sin TLS es mala idea pero es del
 * usuario, y dejarle fuera de la app no lo hace más seguro.
 */
fun isInsecurePublicServer(url: String): Boolean {
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true)) return false

    val host = trimmed.removePrefix("http://").removePrefix("HTTP://")
        .substringBefore('/')
        .substringBefore('?')
        .substringAfter('@')          // http://user@host
        .substringBeforeLast(':')     // quita el puerto… salvo que no hubiera
        .ifEmpty { trimmed.removePrefix("http://").substringBefore('/') }
        .trim('[', ']')               // IPv6 entre corchetes
        .lowercase()

    return host.isNotEmpty() && !isLocalHost(host)
}

/** ¿Es una dirección de red doméstica, del propio equipo o de una VPN privada? */
private fun isLocalHost(host: String): Boolean {
    if (host == "localhost" || host == "::1") return true
    // Nombres de red local: `nas.local`, `servidor.home.arpa`, o una sola etiqueta sin puntos
    // (`nas`), que solo resuelve dentro de la propia red.
    if (host.endsWith(".local") || host.endsWith(".home.arpa") || !host.contains('.')) return true
    // Tailscale y similares reparten nombres bajo `.ts.net`, que solo alcanzan los de tu red.
    if (host.endsWith(".ts.net")) return true

    val octets = host.split('.')
    if (octets.size != 4 || octets.any { o -> o.isEmpty() || o.any { !it.isDigit() } }) return false
    val (a, b) = octets[0].toIntOrNull() to octets[1].toIntOrNull()
    if (a == null || b == null) return false
    return when {
        a == 127 -> true                       // loopback
        a == 10 -> true                        // 10.0.0.0/8
        a == 192 && b == 168 -> true           // 192.168.0.0/16
        a == 172 && b in 16..31 -> true        // 172.16.0.0/12
        a == 169 && b == 254 -> true           // link-local
        a == 100 && b in 64..127 -> true       // 100.64.0.0/10 — el rango que usa Tailscale
        else -> false
    }
}
