package com.desarrollodroide.nextcloudapps.feature.login.utils

/**
 * Warns when the server is **unencrypted and over the internet**.
 *
 * The app allows `http://` on purpose, because many people run their Nextcloud on a home router
 * without a certificate and blocking it would lock them out. The real risk is not `http` itself,
 * it is `http` **to a public address**: anyone sharing the network along the way can read the
 * password and the content.
 *
 * This CANNOT be solved in Android's `network-security-config`: it only accepts specific domains
 * or IPs, not ranges, and the address is typed by the user at sign-in. So it is decided here,
 * where it is known.
 *
 * It **warns**, it does not block: a homelab with dynamic DNS and no TLS is a bad idea but it is
 * the user's call, and locking them out of the app does not make it any safer.
 */
fun isInsecurePublicServer(url: String): Boolean {
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true)) return false

    val host = trimmed.drop("http://".length)
        .substringBefore('/')
        .substringBefore('?')
        .substringAfter('@')          // http://user@host
        .let { if (it.startsWith('[')) it.drop(1).substringBefore(']') else it.substringBefore(':') }
        .lowercase()

    return host.isNotEmpty() && !isLocalHost(host)
}

/** Is it a home network address, the device itself, or a private VPN? */
private fun isLocalHost(host: String): Boolean {
    if (host == "localhost") return true
    if (':' in host) return isLocalIpv6(host)
    // Local network names: `nas.local`, `server.home.arpa`, or a single label without dots
    // (`nas`), which only resolves inside the network itself.
    if (host.endsWith(".local") || host.endsWith(".home.arpa") || !host.contains('.')) return true
    // Tailscale and similar hand out names under `.ts.net`, reachable only from your own network.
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
        a == 100 && b in 64..127 -> true       // 100.64.0.0/10 — the range Tailscale uses
        else -> false
    }
}

/** Loopback, link-local (`fe80::/10`) and the private range, `fc00::/7`. */
private fun isLocalIpv6(host: String): Boolean {
    if (host == "::1") return true
    val first = host.substringBefore(':').toIntOrNull(radix = 16) ?: return false
    return first in 0xfe80..0xfebf || first in 0xfc00..0xfdff
}
