package com.desarrollodroide.nextcloudapps.network.cache.deck

import co.touchlab.kermit.Logger

/**
 * Simple cache for ETags and Last-Modified headers
 * Used for conditional requests with 304 Not Modified responses
 * 
 * TODO: PERSISTIR ETAGS EN BASE DE DATOS O DATASTORE
 * PROBLEMA ACTUAL:
 * - Los ETags se guardan solo en memoria (mutableMapOf)
 * - Se pierden al cerrar/reiniciar la aplicación
 * - Primera request después de reiniciar → sin ETag → 200 OK (descarga completa innecesaria)
 * 
 * SOLUCIÓN RECOMENDADA:
 * 1. Opción simple: Usar DataStore para persistir key-value de ETags
 *    - Ventaja: Implementación rápida, ideal para cache simple
 *    - Desventaja: Sin índices ni consultas complejas
 * 
 * 2. Opción robusta: Crear HttpCacheEntity en base de datos
 *    @Entity(tableName = "http_cache")
 *    data class HttpCacheEntity(
 *        @PrimaryKey val key: String,
 *        val etag: String?,
 *        val lastModified: String?,
 *        val timestamp: Long  // Para limpiar cache vieja
 *    )
 *    - Ventaja: Más control, TTL automático, consultas eficientes
 *    - Desventaja: Más código, necesita DAO
 * 
 * IMPACTO:
 * - Con persistencia: Solo descarga cuando hay cambios reales en servidor
 * - Sin persistencia: Descarga completa en cada inicio de app (actual)
 * 
 * NOTA: Considerar TTL (time-to-live) para limpiar ETags antiguos (ej: 7 días)
 */
class HttpCache {
    private val logger = Logger.Companion.withTag("HttpCache")
    // TODO: Reemplazar con DataStore o base de datos para persistencia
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