package com.desarrollodroide.nextcloudapps.network.cache

import co.touchlab.kermit.Logger

/**
 * Simple cache for ETags and Last-Modified headers
 * Used for conditional requests with 304 Not Modified responses
 */
class HttpCache {
    private val logger = Logger.withTag("HttpCache")
    private val etagCache = mutableMapOf<String, String>()
    private val lastModifiedCache = mutableMapOf<String, String>()
    
    fun putETag(key: String, etag: String?) {
        etag?.let {
            // Keep the ETag as-is, including quotes if present
            // The server expects ETags with quotes in If-None-Match header
            val etagToStore = it.trim()
            etagCache[key] = etagToStore
            logger.d { "Cached ETag for key $key: $etagToStore" }
        }
    }
    
    fun putLastModified(key: String, lastModified: String?) {
        lastModified?.let {
            lastModifiedCache[key] = it.trim()
            logger.d { "Cached Last-Modified for key $key: $it" }
        }
    }
    
    fun getETag(key: String): String? = etagCache[key]
    
    fun getLastModified(key: String): String? = lastModifiedCache[key]
    
    fun clear() {
        etagCache.clear()
        lastModifiedCache.clear()
        logger.d { "Cleared all cache entries" }
    }
    
    fun clearKey(key: String) {
        etagCache.remove(key)
        lastModifiedCache.remove(key)
        logger.d { "Cleared cache for key: $key" }
    }
}
