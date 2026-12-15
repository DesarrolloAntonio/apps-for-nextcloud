package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.ThemeMode
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Implementation of SettingsRepository using multiplatform-settings
 */
class SettingsRepositoryImpl(
    private val settings: Settings
) : SettingsRepository {

    // Lazy initialization of StateFlows
    private val _themeMode by lazy { MutableStateFlow(getThemeModeFromSettings()) }
    private val _useDynamicColors by lazy { MutableStateFlow(getUseDynamicColorsFromSettings()) }
    private val _seedColor by lazy { MutableStateFlow(getSeedColorFromSettings()) }
    private val _notesListStyle by lazy { MutableStateFlow(getNotesListStyleFromSettings()) }
    private val _useBlurEffects by lazy { MutableStateFlow(getUseBlurEffectsFromSettings()) }

    override fun getThemeMode(): StateFlow<ThemeMode> = _themeMode
    
    override suspend fun setThemeMode(themeMode: ThemeMode) {
        settings.putInt(KEY_THEME_MODE, themeMode.ordinal)
        _themeMode.value = themeMode
    }
    
    private fun getThemeModeFromSettings(): ThemeMode {
        val ordinal = settings.getIntOrNull(KEY_THEME_MODE) ?: ThemeMode.AUTO.ordinal
        return ThemeMode.entries.getOrElse(ordinal) { ThemeMode.AUTO }
    }

    override fun getUseDynamicColors(): StateFlow<Boolean> = _useDynamicColors
    
    override suspend fun setUseDynamicColors(useDynamicColors: Boolean) {
        settings.putBoolean(KEY_USE_DYNAMIC_COLORS, useDynamicColors)
        _useDynamicColors.value = useDynamicColors
    }
    
    /**
     * **Off** by default: otherwise the wallpaper would win over the app palette on every install. Anyone
     * who wants it turns it on in Settings.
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

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_USE_DYNAMIC_COLORS = "use_dynamic_colors"
        private const val KEY_USE_BLUR_EFFECTS = "use_blur_effects"
        private const val KEY_SEED_COLOR = "seed_color"
        private const val KEY_NOTES_LIST_STYLE = "notes_list_style"
        private const val KEY_UPCOMING_COLLAPSED = "upcoming_collapsed_sections"
    }
}