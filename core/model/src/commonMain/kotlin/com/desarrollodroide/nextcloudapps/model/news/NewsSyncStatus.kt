package com.desarrollodroide.nextcloudapps.model.news

/**
 * DATA-31: un artículo tiene **dos** estados pendientes independientes, no uno.
 *
 * Antes había un solo enum `NewsSyncStatus` con los cinco valores y una sola columna en Room. Marcar
 * como leído un artículo al que acababas de dar la estrella ponía la fila en `PENDING_READ` y
 * **machacaba el `PENDING_STAR`**: la estrella no se subía jamás, y al siguiente pull el servidor la
 * quitaba de la pantalla. Pasaba también al revés. No es un caso raro: leer y marcar favorito es la
 * combinación normal de un lector de RSS.
 *
 * Dos ejes, dos enums, dos columnas. Así el tipo ya ni siquiera deja representar el estado imposible
 * de «pendiente de leído Y de favorito en el mismo hueco».
 */

/** Eje leído / no leído. */
enum class NewsReadSyncStatus {
    SYNCED,
    PENDING_READ,
    PENDING_UNREAD
}

/** Eje favorito / no favorito. */
enum class NewsStarSyncStatus {
    SYNCED,
    PENDING_STAR,
    PENDING_UNSTAR
}
