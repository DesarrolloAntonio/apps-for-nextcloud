package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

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

    private fun resetStateFlows() {
        _themeMode.value = ThemeMode.AUTO
        _useDynamicColors.value = true
        _compactView.value = false
        _seedColor.value = null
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
    
    private fun getUseDynamicColorsFromSettings(): Boolean {
        return settings.getBoolean(KEY_USE_DYNAMIC_COLORS, true)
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

    /**
     * Extension function to get a String value or null if not present
     */
    private fun Settings.getStringOrNull(key: String): String? {
        return try {
            getString(key, "")
        } catch (e: NoSuchElementException) {
            null
        }
    }
    
    /**
     * Extension function to get an Int value or null if not present
     */
    private fun Settings.getIntOrNull(key: String): Int? {
        return try {
            getInt(key, 0)
        } catch (e: NoSuchElementException) {
            null
        }
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_USE_DYNAMIC_COLORS = "use_dynamic_colors"
        private const val KEY_COMPACT_VIEW = "compact_view"
        private const val KEY_SEED_COLOR = "seed_color"
    }
}