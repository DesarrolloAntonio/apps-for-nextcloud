package com.desarrollodroide.nextcloudapps.common.utils

object UrlUtils {
    
    fun normalize(url: String): String {
        var normalized = url.trim()
        
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            normalized = "https://$normalized"
        }
        
        return normalized.removeSuffix("/")
    }
    
    fun isValid(url: String): Boolean {
        val trimmedUrl = url.trim()
        
        if (trimmedUrl.isBlank()) return false
        
        val urlPattern = Regex(
            "^(https?://)?" +
            "((([a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?)\\.)*" +
            "[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?|" +
            "localhost|" +
            "((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}" +
            "(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?))" +
            "(:[0-9]{1,5})?" +
            "(/.*)?$"
        )
        
        return urlPattern.matches(trimmedUrl)
    }
}

fun String.normalizeServerUrl(): String = UrlUtils.normalize(this)
fun String.isValidServerUrl(): Boolean = UrlUtils.isValid(this)
