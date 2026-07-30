package com.desarrollodroide.nextcloudapps.feature.login.model

/**
 * Lectura de un enlace de login de Nextcloud: lo que hay dentro del **QR** de
 * *Ajustes → Seguridad → Crear contraseña de aplicación*, y también lo que llega por el deep link
 * `nc://login/…`.
 *
 * Formato (verificado en el fuente del servidor, `AuthTokenSetupDialog.vue → qrUrl()`, y contra un
 * QR real de un Nextcloud 34.0.2):
 *
 * ```
 * nc://login/user:<loginName>&password:<appPassword>&server:<https://host/subruta>
 * nc://onetime-login/user:<loginName>&password:<appPassword>&server:<https://host/subruta>
 * ```
 *
 * Dos cosas que **no** se pueden dar por supuestas, y por eso este parser existe en vez de un
 * `split` a pelo:
 *
 * 1. **El orden no es fijo.** El QR emite `user → password → server`, pero el *Login Flow v1* del
 *    manual documenta el redirect como `server → user → password`. Se parsea **por clave**.
 * 2. **La codificación tampoco.** El generador del QR interpola en crudo; el redirect de v1 pasa por
 *    el `urlencode` de PHP, que codifica el espacio como `+` y no como `%20`. Se aceptan las dos.
 *
 * Esto **no** es el Login Flow v2 que usa la app (POST a `/index.php/login/v2` + polling): aquí las
 * credenciales vienen por la cámara y se salta el navegador entero.
 */
sealed interface NextcloudLoginLink {

    /**
     * Credenciales listas para abrir sesión.
     *
     * `toString` está sobrescrito **a propósito**: el `toString` que genera un `data class` incluiría
     * la contraseña, y basta con que alguien meta este objeto en un log para filtrar la cuenta
     * entera. Es el mismo agujero que arreglamos en `DATA-43` e `IOS-20`.
     */
    class Valid(
        val serverUrl: String,
        val loginName: String,
        val password: String,
        /**
         * `true` si viene de un `nc://onetime-login/`: entonces [password] es un token **de un solo
         * uso** que hay que canjear en `GET /ocs/v2.php/core/getapppassword-onetime` por una
         * contraseña de aplicación de verdad. No sirve para ninguna otra petición.
         *
         * `false` si viene de un `nc://login/`: ahí [password] **ya es** la contraseña de
         * aplicación y se usa tal cual.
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
     * Lo escaneado no es un enlace de login de Nextcloud (un QR de una wifi, una URL cualquiera…).
     * Se distingue de [Malformed] porque la UI debe decir cosas distintas: aquí «ese QR no es de
     * Nextcloud», allí «es de Nextcloud pero viene roto».
     */
    data object NotALoginLink : NextcloudLoginLink

    /** Es un `nc://login/…` pero le falta algo o el servidor no es una URL usable. */
    data class Malformed(val reason: String) : NextcloudLoginLink
}

/**
 * Los dos prefijos que emite Nextcloud, con el **mismo** contenido detrás:
 *
 * - `nc://login/` — el del *Login Flow v1* y el de *Crear contraseña de aplicación*.
 * - `nc://onetime-login/` — el QR de *inicio de sesión de un solo uso*, que es el que sale hoy en
 *   **Ajustes → Seguridad** (visto en un servidor 34.0.2).
 *
 * Aceptar sólo el primero hacía que el QR real del usuario rebotara con «ese código no es de
 * Nextcloud», que es justo el mensaje que más despista: el código era perfecto.
 *
 * **Pero el contenido NO se usa igual**, y esa es la parte que costó una segunda vuelta: el
 * `password` de un `onetime-login` es un token de un solo uso que sólo vale para canjearlo en
 * `getapppassword-onetime`. Ver `Valid.isOneTimeCode`.
 */
private const val PREFIX_APP_PASSWORD = "nc://login/"
private const val PREFIX_ONE_TIME = "nc://onetime-login/"
private val PREFIXES = listOf(PREFIX_APP_PASSWORD, PREFIX_ONE_TIME)

/**
 * Lee un QR o deep link de login. Nunca lanza: cualquier basura acaba en [NextcloudLoginLink.NotALoginLink]
 * o [NextcloudLoginLink.Malformed].
 */
fun parseNextcloudLoginLink(raw: String): NextcloudLoginLink {
    val trimmed = raw.trim()
    val prefix = PREFIXES.firstOrNull { trimmed.startsWith(it, ignoreCase = true) }
        ?: return NextcloudLoginLink.NotALoginLink

    val payload = trimmed.substring(prefix.length)
    if (payload.isBlank()) return NextcloudLoginLink.Malformed("empty payload")

    // Ojo al orden: se parte por `&` ANTES de decodificar. Al revés, un `%26` dentro de una
    // contraseña se convertiría en `&` y partiría el campo en dos.
    val fields = mutableMapOf<String, String>()
    for (segment in payload.split('&')) {
        val separator = segment.indexOf(':')
        if (separator <= 0) continue
        val key = segment.substring(0, separator).lowercase()
        val value = segment.substring(separator + 1)
        // El primero gana: si viniera repetido, no dejamos que el segundo pise al primero.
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
 * El QR siempre trae el protocolo (lo saca de `window.location`), pero el Login Flow v1 lo da por
 * opcional y asume `https`. Se acepta lo uno y lo otro, y se rechaza cualquier otro esquema: un
 * `server:` con `javascript:` o `file:` no tiene por qué llegar a la capa de red.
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
 * ¿El valor empieza por un esquema que no sea http(s)?
 *
 * No basta con «tiene dos puntos»: `192.168.1.50:8085` y `cloud.example.com:8080/nc` son servidores
 * perfectamente válidos sin protocolo, y ahí los dos puntos son el **puerto**. La diferencia es lo
 * que viene detrás: un puerto son dígitos y luego se acaba o empieza la ruta; `javascript:alert(1)`
 * o `file:///etc/passwd` no.
 */
private fun hasForeignScheme(value: String): Boolean {
    val colon = value.indexOf(':')
    if (colon <= 0) return false
    val scheme = value.substring(0, colon)
    if (!scheme[0].isLetter()) return false // empieza por dígito: es una IP con puerto
    if (!scheme.all { it.isLetterOrDigit() || it == '+' || it == '.' || it == '-' }) return false
    val rest = value.substring(colon + 1)
    val digits = rest.takeWhile { it.isDigit() }
    val looksLikePort = digits.isNotEmpty() && (rest.length == digits.length || rest[digits.length] == '/')
    return !looksLikePort
}

/** Decodifica `%XX` y el `+` como espacio, que es lo que produce el `urlencode` de PHP. */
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
