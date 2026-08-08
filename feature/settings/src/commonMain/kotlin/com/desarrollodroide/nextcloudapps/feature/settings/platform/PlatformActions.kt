package com.desarrollodroide.nextcloudapps.feature.settings.platform

interface PlatformActions {
    fun openAppSettings()
    fun shareText(text: String)
    fun openUrl(url: String)
    fun getAppVersion(): String
    fun isDynamicColorSupported(): Boolean

    /** AND-761: el desenfoque de fondo necesita Android 12+; en iOS no se usa. */
    fun isBlurSupported(): Boolean
}
