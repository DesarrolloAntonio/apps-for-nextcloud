package com.desarrollodroide.nextcloudapps.feature.login.model

/**
 * Reading of a Nextcloud login link: what is inside the **QR** of
 * *Settings → Security → Create app password*, and also what arrives through the `nc://login/…`
 * deep link.
 *
 * Format (checked in the server source, `AuthTokenSetupDialog.vue → qrUrl()`, and against a real
 * QR from Nextcloud 34.0.2):
 *
 * ```
 * nc://login/user:<loginName>&password:<appPassword>&server:<https://host/subpath>
 * nc://onetime-login/user:<loginName>&password:<appPassword>&server:<https://host/subpath>
 * ```
 *
 * Two things that **cannot** be taken for granted, which is why this parser exists instead of a
 * bare `split`:
 *
 * 1. **The order is not fixed.** The QR emits `user → password → server`, but the manual for
 *    *Login Flow v1* documents the redirect as `server → user → password`. Parsing is **by key**.
 * 2. **Neither is the encoding.** The QR generator interpolates raw; the v1 redirect goes through
 *    PHP's `urlencode`, which encodes a space as `+` and not as `%20`. Both are accepted.
 *
 * This is **not** the Login Flow v2 the app uses (POST to `/index.php/login/v2` + polling): here
 * the credentials come through the camera and the browser is skipped entirely.
 */
sealed interface NextcloudLoginLink {

    /**
     * Credentials ready to sign in.
     *
     * `toString` is overridden **on purpose**: the `toString` a `data class` generates would
     * include the password, and it is enough for someone to put this object in a log to leak the
     * whole account.
     */
    class Valid(
        val serverUrl: String,
        val loginName: String,
        val password: String,
        /**
         * `true` if it comes from an `nc://onetime-login/`: then [password] is a **one-time**
         * token that must be exchanged at `GET /ocs/v2.php/core/getapppassword-onetime` for a real
         * app password. It is good for no other request.
         *
         * `false` if it comes from an `nc://login/`: there [password] **already is** the app
         * password and is used as is.
         */
        val isOneTimeCode: Boolean
    ) : NextcloudLoginLink {
        override fun toString(): String =
            "NextcloudLoginLink.Valid(server=$serverUrl, user=$loginName, password=***, oneTime=$isOneTimeCode)"

        override fun equals(other: Any?): Boolean =
            other is Valid &&
                other.serverUrl == serverUrl &&
                other.loginName == loginName &&
                other.password == password &&
                other.isOneTimeCode == isOneTimeCode

        override fun hashCode(): Int =
            ((serverUrl.hashCode() * 31 + loginName.hashCode()) * 31 + password.hashCode()) * 31 +
                isOneTimeCode.hashCode()
    }

    /**
     * What was scanned is not a Nextcloud login link (a wifi QR, any URL…). It is told apart from
     * [Malformed] because the UI must say different things: here "that QR is not from Nextcloud",
     * there "it is from Nextcloud but it is broken".
     */
    data object NotALoginLink : NextcloudLoginLink

    /** It is an `nc://login/…` but something is missing or the server is not a usable URL. */
    data class Malformed(val reason: String) : NextcloudLoginLink
}

/**
 * The two prefixes Nextcloud emits, with the **same** content behind them:
 *
 * - `nc://login/` — the one from *Login Flow v1* and from *Create app password*.
 * - `nc://onetime-login/` — the *one-time login* QR, which is the one shown today under
 *   **Settings → Security** (seen on a 34.0.2 server).
 *
 * Accepting only the first made the user's real QR bounce with "that code is not from
 * Nextcloud", which is the most confusing message possible: the code was perfectly fine.
 *
 * **But the content is NOT used the same way**: the `password` of a `onetime-login` is a one-time
 * token that is only good for exchanging at `getapppassword-onetime`. See `Valid.isOneTimeCode`.
 */
private const val PREFIX_APP_PASSWORD = "nc://login/"
private const val PREFIX_ONE_TIME = "nc://onetime-login/"
private val PREFIXES = listOf(PREFIX_APP_PASSWORD, PREFIX_ONE_TIME)

/**
 * Reads a login QR or deep link. It never throws: any garbage ends in
 * [NextcloudLoginLink.NotALoginLink] or [NextcloudLoginLink.Malformed].
 */
fun parseNextcloudLoginLink(raw: String): NextcloudLoginLink {
    val trimmed = raw.trim()
    val prefix = PREFIXES.firstOrNull { trimmed.startsWith(it, ignoreCase = true) }
        ?: return NextcloudLoginLink.NotALoginLink

    val payload = trimmed.substring(prefix.length)
    if (payload.isBlank()) return NextcloudLoginLink.Malformed("empty payload")

    // Mind the order: split on `&` BEFORE decoding. The other way round, a `%26` inside a
    // password would become `&` and split the field in two.
    val fields = mutableMapOf<String, String>()
    for (segment in payload.split('&')) {
        val separator = segment.indexOf(':')
        if (separator <= 0) continue
        val key = segment.substring(0, separator).lowercase()
        val value = segment.substring(separator + 1)
        // The first one wins: if a key is repeated, the second must not overwrite the first.
        if (key !in fields) fields[key] = urlDecode(value)
    }

    val loginName = fields["user"].orEmpty()
    val appPassword = fields["password"].orEmpty()
    val rawServer = fields["server"].orEmpty()

    if (loginName.isEmpty()) return NextcloudLoginLink.Malformed("missing user")
    if (appPassword.isEmpty()) return NextcloudLoginLink.Malformed("missing password")
    if (rawServer.isEmpty()) return NextcloudLoginLink.Malformed("missing server")

    val serverUrl = normalizeServer(rawServer)
        ?: return NextcloudLoginLink.Malformed("server is not an http(s) URL")

    return NextcloudLoginLink.Valid(
        serverUrl = serverUrl,
        loginName = loginName,
        password = appPassword,
        isOneTimeCode = prefix.equals(PREFIX_ONE_TIME, ignoreCase = true)
    )
}

/**
 * The QR always carries the protocol (taken from `window.location`), but Login Flow v1 treats it
 * as optional and assumes `https`. Both are accepted, and any other scheme is rejected: a
 * `server:` with `javascript:` or `file:` has no business reaching the network layer.
 */
private fun normalizeServer(value: String): String? {
    val candidate = when {
        value.startsWith("http://", ignoreCase = true) -> value
        value.startsWith("https://", ignoreCase = true) -> value
        hasForeignScheme(value) -> return null
        else -> "https://$value"
    }
    val host = candidate.substringAfter("://").substringBefore('/')
    if (host.isBlank() || host.contains(' ')) return null
    return candidate.trimEnd('/')
}

/**
 * Does the value start with a scheme other than http(s)?
 *
 * "It has a colon" is not enough: `192.168.1.50:8085` and `cloud.example.com:8080/nc` are
 * perfectly valid servers without a protocol, and there the colon marks the **port**. The
 * difference is what follows: a port is digits and then the string ends or the path starts;
 * `javascript:alert(1)` or `file:///etc/passwd` is not.
 */
private fun hasForeignScheme(value: String): Boolean {
    val colon = value.indexOf(':')
    if (colon <= 0) return false
    val scheme = value.substring(0, colon)
    if (!scheme[0].isLetter()) return false // starts with a digit: it is an IP with a port
    if (!scheme.all { it.isLetterOrDigit() || it == '+' || it == '.' || it == '-' }) return false
    val rest = value.substring(colon + 1)
    val digits = rest.takeWhile { it.isDigit() }
    val looksLikePort = digits.isNotEmpty() && (rest.length == digits.length || rest[digits.length] == '/')
    return !looksLikePort
}

/** Decodes `%XX` and `+` as a space, which is what PHP's `urlencode` produces. */
private fun urlDecode(value: String): String {
    if (!value.contains('%') && !value.contains('+')) return value
    val out = StringBuilder(value.length)
    var i = 0
    while (i < value.length) {
        val c = value[i]
        when {
            c == '+' -> { out.append(' '); i++ }
            c == '%' && i + 2 < value.length -> {
                val hex = value.substring(i + 1, i + 3)
                val decoded = hex.toIntOrNull(16)
                if (decoded != null) {
                    out.append(decoded.toChar()); i += 3
                } else {
                    out.append(c); i++
                }
            }
            else -> { out.append(c); i++ }
        }
    }
    return out.toString()
}
