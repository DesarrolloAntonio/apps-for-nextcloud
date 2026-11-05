package com.desarrollodroide.nextcloudapps.model

/**
 * Enlaces externos de la app (política de privacidad, ayuda).
 *
 * **Por qué existe y por qué están vacíos.** Los botones *Privacy Policy* y *Help* de la pantalla
 * de login llevaban un `onClick = { /* TODO */ }`: se pintaban, se pulsaban y no hacían **nada**,
 * en las dos plataformas (`ABS-04` en `docs/testplans/README.md §1.1`; verificado a mano en un
 * Pixel 6a el 2026-08-14 — la pantalla ni se inmutaba). Es la primera pantalla que ve un usuario
 * nuevo, y Play Store **exige** una política de privacidad accesible
 * (`GOOGLE_PLAY_READINESS.md`, item 4).
 *
 * La regla: **una cadena vacía significa "no hay enlace", y entonces el botón no se pinta**. Mejor
 * que no esté a que esté y engañe. Android y iOS leen de este mismo sitio ([hasPrivacyPolicy] /
 * [hasHelp]), en el login y en Ajustes → About.
 *
 * Publicadas el 2026-09-29 con GitHub Pages desde el repo público
 * `DesarrolloAntonio/nextcloudapps-support`. Para cambiar el texto se edita ese repo, no la app.
 */
object AppLinks {

    /**
     * URL de la política de privacidad. Vacía = no hay enlace; ver KDoc.
     *
     * `val` y no `const val` a posta: un `const val` dentro de un `object` no se exporta de forma
     * fiable como propiedad de instancia al framework de Obj-C, y `LoginView.swift` lo lee por
     * `AppLinks.shared`. Con `val` normal el acceso desde Swift está garantizado.
     */
    val PRIVACY_POLICY: String = "https://desarrolloantonio.github.io/nextcloudapps-support/privacy/"

    /** URL de la ayuda / soporte. Vacía = no hay enlace; ver [PRIVACY_POLICY]. */
    val HELP: String = "https://desarrolloantonio.github.io/nextcloudapps-support/help/"

    /** Correo de soporte, el mismo que la sección *Contact* de la ayuda. Vacío = sin fila. */
    val SUPPORT_EMAIL: String = "nextcloudapps@desarrollodroide.es"

    val hasPrivacyPolicy: Boolean get() = PRIVACY_POLICY.isNotBlank()

    val hasHelp: Boolean get() = HELP.isNotBlank()

    val hasSupportEmail: Boolean get() = SUPPORT_EMAIL.isNotBlank()

    /**
     * El `mailto:` de *Report a problem* (Ajustes → About), igual en Android y en iOS.
     *
     * Lleva la versión, el sistema y el dispositivo para no tener que preguntarlos. **Nunca** el
     * servidor ni el usuario: la política de privacidad dice que el desarrollador no recibe nada, y
     * el usuario ve el correo entero antes de enviarlo.
     */
    fun reportProblemMailto(appVersion: String, os: String, device: String): String {
        val subject = "Apps for Nextcloud — problem report"
        val body = buildString {
            append("What happened?\n\n\n")
            append("What did you expect?\n\n\n")
            append("Steps to reproduce:\n1. \n2. \n\n")
            append("---\n")
            append("App: ").append(appVersion).append('\n')
            append("System: ").append(os).append('\n')
            append("Device: ").append(device).append('\n')
        }
        return "mailto:$SUPPORT_EMAIL?subject=${percentEncode(subject)}&body=${percentEncode(body)}"
    }

    /** RFC 3986: todo lo que no sea *unreserved* va en `%XX` sobre UTF-8 (también el espacio). */
    internal fun percentEncode(text: String): String = buildString {
        for (byte in text.encodeToByteArray()) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch in "-._~") {
                append(ch)
            } else {
                append('%').append(HEX[c shr 4]).append(HEX[c and 0x0F])
            }
        }
    }

    private const val HEX = "0123456789ABCDEF"
}
