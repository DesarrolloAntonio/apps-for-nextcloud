package com.desarrollodroide.nextcloudapps.domain.repository.nextcloud

import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import kotlinx.coroutines.flow.StateFlow

/**
 * Repository for managing application settings and preferences.
 * This repository handles app theme, UI preferences, and other settings.
 */
interface SettingsRepository {
    
    /**
     * Gets the current theme mode as an observable StateFlow
     * @return StateFlow of current ThemeMode
     */
    fun getThemeMode(): StateFlow<ThemeMode>
    
    /**
     * Sets the application theme mode
     * @param themeMode The theme mode to apply
     */
    suspend fun setThemeMode(themeMode: ThemeMode)
    
    /**
     * Gets whether dynamic colors are enabled as an observable StateFlow
     * @return StateFlow of the dynamic colors setting
     */
    fun getUseDynamicColors(): StateFlow<Boolean>
    
    /**
     * Sets whether to use dynamic colors
     * @param useDynamicColors True to enable dynamic colors, false otherwise
     */
    suspend fun setUseDynamicColors(useDynamicColors: Boolean)
    
    /**
     * Gets whether compact view is enabled as an observable StateFlow
     * @return StateFlow of the compact view setting
     */
    /**
     * AND-761: si las barras usan el desenfoque de fondo (Haze) o se pintan opacas.
     *
     * Es un efecto caro —cada barra recaptura el contenido que hay debajo— y en un móvil
     * justo se nota. Sólo aplica en Android 12+; en iOS y en Android viejo se ignora.
     */
    fun getUseBlurEffects(): StateFlow<Boolean>

    suspend fun setUseBlurEffects(useBlurEffects: Boolean)

    fun getCompactView(): StateFlow<Boolean>
    
    /**
     * Sets whether to use compact view
     * @param compactView True to enable compact view, false otherwise
     */
    suspend fun setCompactView(compactView: Boolean)

    /**
     * Gets the seed color for theme generation as an observable StateFlow
     * @return StateFlow of the seed color (ARGB Int), null means use default theme
     */
    fun getSeedColor(): StateFlow<Int?>

    /**
     * Sets the seed color for theme generation
     * @param seedColor The ARGB color value, or null to use default theme
     */
    suspend fun setSeedColor(seedColor: Int?)

    /**
     * Gets the notes list style (phone) as an observable StateFlow.
     * @return StateFlow of the current [NotesListStyle] (defaults to COMPACT)
     */
    fun getNotesListStyle(): StateFlow<NotesListStyle>

    /**
     * Sets the notes list style (phone).
     * @param style COMPACT (chips) or SIDEBAR (categories screen)
     */
    suspend fun setNotesListStyle(style: NotesListStyle)

    /**
     * Las secciones de *Upcoming cards* que el usuario ha plegado (por nombre). Con cuerpo por
     * defecto para que los fakes de test no tengan que implementarlo (autopass 2026-10-07: el
     * plegado sólo vivía en el ViewModel y se perdía al salir y volver o al matar el proceso).
     */
    fun getCollapsedUpcomingSections(): Set<String> = emptySet()

    suspend fun setCollapsedUpcomingSections(sections: Set<String>) {}
}