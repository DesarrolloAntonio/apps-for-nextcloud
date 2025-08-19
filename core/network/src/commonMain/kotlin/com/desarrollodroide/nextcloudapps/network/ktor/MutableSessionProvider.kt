package com.desarrollodroide.nextcloudapps.network.ktor

/**
 * Mutable session provider that allows updating the session
 */
class MutableSessionProvider : () -> SessionInfo {
    private var currentSession = SessionInfo("", "", "")
    
    fun updateSession(session: SessionInfo) {
        currentSession = session
    }
    
    override fun invoke(): SessionInfo = currentSession
}
