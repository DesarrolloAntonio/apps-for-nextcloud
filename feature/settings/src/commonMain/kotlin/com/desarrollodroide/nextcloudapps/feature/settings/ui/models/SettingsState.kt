package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode

/**
 * Estado de la pantalla de Ajustes.
 *
 * Vive en commonMain y NO en androidMain con el resto de la pantalla porque **Swift lo consume**
 * (`iosApp/Core/Auth/AuthManager.swift`). La carpeta se llama `ui/` pero aquí no hay Compose: es
 * del cierre compartido. Ver «Dónde va cada clase» en CLAUDE.md.
 */
data class SettingsState(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val isDarkMode: Boolean = false,
    val useDynamicColors: Boolean = true,
    val seedColor: Int? = null,
    /** AND-761: desenfoque de fondo en las barras (sólo Android 12+). */
    val useBlurEffects: Boolean = true,
    val isLoading: Boolean = false,
    val shouldNavigateToLogin: Boolean = false,
    /**
     * `ABS-01` — a qué servidor y con qué usuario estás conectado.
     *
     * La sección *Account* era **sólo** el botón de cerrar sesión: la app no decía por ningún sitio
     * con qué cuenta estaba trabajando, ni en Android ni en iOS. Y el dato ya estaba a mano — el
     * ViewModel llamaba a `getCurrentSession()` sólo para contar cambios pendientes. Vacío = todavía
     * no ha cargado la sesión (o no hay).
     */
    val serverUrl: String = "",
    val username: String = "",
    val displayName: String = "",
    /**
     * Cambios hechos sin red que aún no han llegado al servidor (Deck + Notes + Bookmarks).
     * El logout borra las bases de datos locales, así que estos se pierden: hay que avisar.
     */
    val pendingOfflineChanges: Int = 0
)
