package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

/**
 * Implementation of SettingsRepository using multiplatform-settings
 */
class SettingsRepositoryImpl(
    private val settings: Settings
) : SettingsRepository {

    /**
     * JSON serializer with common configuration
     */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    // Lazy initialization of StateFlows
    private val _themeMode by lazy { MutableStateFlow(getThemeModeFromSettings()) }
    private val _useDynamicColors by lazy { MutableStateFlow(getUseDynamicColorsFromSettings()) }
    private val _compactView by lazy { MutableStateFlow(getCompactViewFromSettings()) }
    private val _seedColor by lazy { MutableStateFlow(getSeedColorFromSettings()) }
    private val _notesListStyle by lazy { MutableStateFlow(getNotesListStyleFromSettings()) }
    private val _useBlurEffects by lazy { MutableStateFlow(getUseBlurEffectsFromSettings()) }

    private fun resetStateFlows() {
        _themeMode.value = ThemeMode.AUTO
        _useDynamicColors.value = true
        _compactView.value = false
        _seedColor.value = null
        _notesListStyle.value = NotesListStyle.COMPACT
        _useBlurEffects.value = true
    }

    override fun getThemeMode(): StateFlow<ThemeMode> = _themeMode
    
    override suspend fun setThemeMode(themeMode: ThemeMode) {
        settings.putInt(KEY_THEME_MODE, themeMode.ordinal)
        _themeMode.value = themeMode
    }
    
    private fun getThemeModeFromSettings(): ThemeMode {
        val ordinal = settings.getIntOrNull(KEY_THEME_MODE) ?: ThemeMode.AUTO.ordinal
        return ThemeMode.values().getOrElse(ordinal) { ThemeMode.AUTO }
    }

    override fun getUseDynamicColors(): StateFlow<Boolean> = _useDynamicColors
    
    override suspend fun setUseDynamicColors(useDynamicColors: Boolean) {
        settings.putBoolean(KEY_USE_DYNAMIC_COLORS, useDynamicColors)
        _useDynamicColors.value = useDynamicColors
    }
    
    /**
     * Por defecto **apagado**: con minSdk 31 el color dinámico está soportado siempre, así que
     * venir activado hacía que el fondo de pantalla ganara a la paleta de la app en todas las
     * instalaciones y la marca no se viera nunca. Quien lo quiera lo enciende en Ajustes.
     *
     * Ojo: esto solo afecta a instalaciones nuevas. A quien ya tenga la clave guardada —incluido
     * quien la activó sin querer— le sigue mandando lo que tenga puesto.
     */
    private fun getUseDynamicColorsFromSettings(): Boolean {
        return settings.getBoolean(KEY_USE_DYNAMIC_COLORS, false)
    }
    
    override fun getUseBlurEffects(): StateFlow<Boolean> = _useBlurEffects

    override suspend fun setUseBlurEffects(useBlurEffects: Boolean) {
        settings.putBoolean(KEY_USE_BLUR_EFFECTS, useBlurEffects)
        _useBlurEffects.value = useBlurEffects
    }

    private fun getUseBlurEffectsFromSettings(): Boolean {
        return settings.getBoolean(KEY_USE_BLUR_EFFECTS, true)
    }

    override fun getCompactView(): StateFlow<Boolean> = _compactView
    
    override suspend fun setCompactView(compactView: Boolean) {
        settings.putBoolean(KEY_COMPACT_VIEW, compactView)
        _compactView.value = compactView
    }
    
    private fun getCompactViewFromSettings(): Boolean {
        return settings.getBoolean(KEY_COMPACT_VIEW, false)
    }

    override fun getSeedColor(): StateFlow<Int?> = _seedColor

    override suspend fun setSeedColor(seedColor: Int?) {
        if (seedColor != null) {
            settings.putInt(KEY_SEED_COLOR, seedColor)
        } else {
            settings.remove(KEY_SEED_COLOR)
        }
        _seedColor.value = seedColor
    }

    private fun getSeedColorFromSettings(): Int? {
        return if (settings.hasKey(KEY_SEED_COLOR)) {
            settings.getInt(KEY_SEED_COLOR, 0)
        } else {
            null
        }
    }

    override fun getCollapsedUpcomingSections(): Set<String> =
        settings.getStringOrNull(KEY_UPCOMING_COLLAPSED)
            ?.split(",")?.filter { it.isNotBlank() }?.toSet()
            ?: emptySet()

    override suspend fun setCollapsedUpcomingSections(sections: Set<String>) {
        settings.putString(KEY_UPCOMING_COLLAPSED, sections.sorted().joinToString(","))
    }

    override fun getNotesListStyle(): StateFlow<NotesListStyle> = _notesListStyle

    override suspend fun setNotesListStyle(style: NotesListStyle) {
        settings.putInt(KEY_NOTES_LIST_STYLE, style.ordinal)
        _notesListStyle.value = style
    }

    private fun getNotesListStyleFromSettings(): NotesListStyle {
        val ordinal = settings.getIntOrNull(KEY_NOTES_LIST_STYLE) ?: NotesListStyle.COMPACT.ordinal
        return NotesListStyle.entries.getOrElse(ordinal) { NotesListStyle.COMPACT }
    }

    /**
     * Extension function to get a String value or null if not present.
     * Must check hasKey first: getString(key, default) returns the default for a
     * missing key (it never throws), so the previous try/catch never produced
     * null and a caller using `?: fallback` never saw its fallback.
     */
    private fun Settings.getStringOrNull(key: String): String? {
        return if (hasKey(key)) getString(key, "") else null
    }

    /**
     * Extension function to get an Int value or null if not present.
     * C11 fix: getInt(key, 0) returns 0 for a missing key without throwing, so
     * the old try/catch always returned 0 (never null). That made
     * getThemeModeFromSettings() resolve to ordinal 0 (= DARK) on first launch
     * instead of falling back to AUTO. hasKey() distinguishes "absent" from "0".
     */
    private fun Settings.getIntOrNull(key: String): Int? {
        return if (hasKey(key)) getInt(key, 0) else null
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_USE_DYNAMIC_COLORS = "use_dynamic_colors"
        private const val KEY_USE_BLUR_EFFECTS = "use_blur_effects"
        private const val KEY_COMPACT_VIEW = "compact_view"
        private const val KEY_SEED_COLOR = "seed_color"
        private const val KEY_NOTES_LIST_STYLE = "notes_list_style"
        private const val KEY_UPCOMING_COLLAPSED = "upcoming_collapsed_sections"
    }
}