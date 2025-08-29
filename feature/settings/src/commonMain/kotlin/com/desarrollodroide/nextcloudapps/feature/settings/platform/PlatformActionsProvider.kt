package com.desarrollodroide.nextcloudapps.feature.settings.platform

object PlatformActionsProvider {
    private var platformActions: PlatformActions? = null
    
    fun setPlatformActions(actions: PlatformActions) {
        platformActions = actions
    }
    
    fun getPlatformActions(): PlatformActions {
        return platformActions ?: error("PlatformActions not initialized")
    }
}
