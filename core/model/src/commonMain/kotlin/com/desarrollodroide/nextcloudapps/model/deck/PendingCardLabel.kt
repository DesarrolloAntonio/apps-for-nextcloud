package com.desarrollodroide.nextcloudapps.model.deck

/**
 * Una etiqueta puesta o quitada sin red que todavía no ha llegado al servidor (QA-A13-05).
 *
 * Lleva los títulos porque la hoja de «Pending Sync» los pinta y el drenaje ya los tiene a mano:
 * pedirlos otra vez desde la UI significaría una consulta por fila.
 */
data class PendingCardLabel(
    val cardId: Int,
    val labelId: Int,
    val cardTitle: String,
    val labelTitle: String
)
