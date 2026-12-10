package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

/**
 * Opciones de clonado de un tablero. Sin Compose: la construye `BoardsListViewModel`, que es
 * commonMain. Vivía dentro de `CloneBoardDialog.kt`, y al bajar el diálogo a androidMain se llevaba
 * el modelo con él. Regla: en commonMain va sólo lo que usa iOS y lo que eso arrastra; el resto,
 * a androidMain.
 */
data class CloneBoardOptions(
    val cloneCards: Boolean = true,
    val cloneAssignments: Boolean = true,
    val cloneLabels: Boolean = true,
    val cloneDueDates: Boolean = true,
    val includeArchivedCards: Boolean = false,
    val moveAllCardsToFirstStack: Boolean = false
) {
    // Compatibility properties for API mapping
    val moveCardsToTop: Boolean get() = moveAllCardsToFirstStack
    val archiveCards: Boolean get() = includeArchivedCards
    // Note: cloneDescriptions is not supported by the API, 
    // descriptions are always cloned when cloneCards is true
    val cloneDescriptions: Boolean get() = cloneCards
}
