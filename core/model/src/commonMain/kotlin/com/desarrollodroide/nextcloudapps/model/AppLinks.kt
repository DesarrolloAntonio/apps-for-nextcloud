package com.desarrollodroide.nextcloudapps.model

/**
 * External links of the app (privacy policy, help).
 *
 * **Why it exists and why the values may be empty.** The *Privacy Policy* and *Help* buttons on the
 * login screen used to have an empty `onClick` (a TODO): they were drawn, they could be tapped,
 * and they did **nothing**, on both platforms. This is the first screen a new user sees, and the
 * Play Store **requires** an accessible privacy policy.
 *
 * The rule: **an empty string means "no link", and then the button is not drawn**. Better to have
 * no button than a button that misleads. Android and iOS read from this same place
 * ([hasPrivacyPolicy] / [hasHelp]), on the login screen and in Settings → About.
 *
 * Published with GitHub Pages from the public repo `DesarrolloAntonio/nextcloudapps-support`.
 * To change the text, edit that repo, not the app.
 */
object AppLinks {

    /**
     * URL of the privacy policy. Empty = no link; see the KDoc above.
     *
     * It is a `val` and not a `const val` on purpose: a `const val` inside an `object` is not reliably
     * exported as an instance property to the Obj-C framework, and `LoginView.swift` reads it through
     * `AppLinks.shared`. With a plain `val` the access from Swift is guaranteed.
     */
    val PRIVACY_POLICY: String = "https://nextcloudapps.desarrollodroide.es/privacy/"

    /** URL of the help / support page. Empty = no link; see [PRIVACY_POLICY]. */
    val HELP: String = "https://nextcloudapps.desarrollodroide.es/help/"

    /** Support email, the same as the *Contact* section of the help. Empty = no row. */
    val SUPPORT_EMAIL: String = "nextcloudapps@desarrollodroide.es"

    val hasPrivacyPolicy: Boolean get() = PRIVACY_POLICY.isNotBlank()

    val hasHelp: Boolean get() = HELP.isNotBlank()

    val hasSupportEmail: Boolean get() = SUPPORT_EMAIL.isNotBlank()

    /**
     * The `mailto:` of *Report a problem* (Settings → About), the same on Android and iOS.
     *
     * It carries the version, the OS and the device so nobody has to ask for them. **Never** the
     * server or the user: the privacy policy says the developer receives nothing, and the user sees
     * the whole email before sending it.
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

    /** RFC 3986: everything that is not *unreserved* goes as `%XX` over UTF-8 (the space too). */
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
