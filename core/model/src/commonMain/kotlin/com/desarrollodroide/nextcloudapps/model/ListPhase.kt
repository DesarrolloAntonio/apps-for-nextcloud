package com.desarrollodroide.nextcloudapps.model

/** What there is to draw where a list goes. */
enum class ListPhase { LOADING, FAILED, EMPTY, CONTENT }

/**
 * A list with nothing in it has three reasons, and only one of them is that the user has nothing: it may still be on
 * its way, or it could not be loaded. What there is on the device is always shown, also while it loads or if that fails.
 *
 * [hasFailed] is about loading the list. A change that the server refuses says nothing about what there is.
 */
fun listPhaseOf(hasContent: Boolean, isLoading: Boolean, hasFailed: Boolean): ListPhase = when {
    hasContent -> ListPhase.CONTENT
    isLoading -> ListPhase.LOADING
    hasFailed -> ListPhase.FAILED
    else -> ListPhase.EMPTY
}
