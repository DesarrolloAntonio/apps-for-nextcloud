package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

data class CloneBoardOptions(
    val cloneCards: Boolean = true,
    val cloneAssignments: Boolean = true,
    val cloneLabels: Boolean = true,
    val cloneDueDates: Boolean = true,
    val includeArchivedCards: Boolean = false,
    val moveAllCardsToFirstStack: Boolean = false
)
