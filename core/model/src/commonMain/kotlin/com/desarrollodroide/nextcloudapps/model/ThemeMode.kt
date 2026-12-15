package com.desarrollodroide.nextcloudapps.model

/** The theme the user picks in Settings. The stored value is the ordinal, so the order is fixed. */
enum class ThemeMode {
    DARK,
    LIGHT,

    /** Follows the system. */
    AUTO
}
