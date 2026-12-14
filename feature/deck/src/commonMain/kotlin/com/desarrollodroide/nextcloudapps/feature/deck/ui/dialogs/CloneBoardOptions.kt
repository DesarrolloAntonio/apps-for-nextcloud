package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

/**
 * Clone options of a board. No Compose: `BoardsListViewModel` builds it, and that is commonMain.
 * Rule: commonMain holds only what iOS uses and what that pulls in; everything else goes to
 * androidMain.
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
