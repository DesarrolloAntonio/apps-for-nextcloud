package com.desarrollodroide.nextcloudapps.feature.tasks.ui.models

import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.TasksTrash
import com.desarrollodroide.nextcloudapps.model.text.UiText

/**
 * What is done with the lists themselves, which is all on the server.
 *
 * @property isBusy something has been asked to the server, and nothing else can be until it answers.
 * @property error why the last thing could not be done, to tell it where it was asked for.
 * @property done how many things have been done: with each one, what was open to ask for it can close.
 */
data class TaskListsUiState(
    val isBusy: Boolean = false,
    val error: UiText? = null,
    val done: Int = 0,
    /** Who the open list is shared with; null while it is not known. */
    val sharees: List<ListSharee>? = null,
    /** Who else it may be shared with, for what is being looked for. */
    val people: List<ListSharee> = emptyList(),
    val isSearching: Boolean = false,
    /** Null while it is not known. */
    val trash: TasksTrash? = null,
    /** It has been made, and waits for the screen to ask where to leave it. */
    val file: TasksFile? = null,
    /** The address of a list, to be copied. */
    val addressToCopy: String? = null,
    /** Somewhere of the web to go to. */
    val addressToOpen: String? = null,
    val snackbarMessage: UiText? = null
)
