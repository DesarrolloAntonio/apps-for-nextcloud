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

    val hasPrivacyPolicy: Boolean get() = PRIVACY_POLICY.isNotBlank()

    val hasHelp: Boolean get() = HELP.isNotBlank()
}
