package com.desarrollodroide.nextcloudapps.feature.cospend.ui.models

import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.text.UiText

data class CospendUiState(
    /** Null until the server says, or for as long as it does not answer. */
    val availability: CospendAvailability? = null,
    /** Nothing to show yet and something on its way. */
    val isLoading: Boolean = true,
    /** The database has been read: what is not here is not on this device. */
    val isRead: Boolean = false,
    /** Only during a pull-to-refresh. */
    val isRefreshing: Boolean = false,
    /** Why there is nothing to show. With something saved it is a [snackbarMessage] instead. */
    val error: UiText? = null,
    val projects: List<CospendProject> = emptyList(),
    /** The project that is on screen, whose expenses are [bills] and [bin]. */
    val openProjectId: String? = null,
    /** The latest first. Null until they are read. */
    val bills: List<CospendBill>? = null,
    val bin: List<CospendBill> = emptyList(),
    val isBinLoading: Boolean = false,
    /** Why the bin may not have everything that the one of the server has. */
    val binError: UiText? = null,
    /** Expenses with something that is not on the server yet, also the ones in [attention]. */
    val pendingCount: Int = 0,
    /** Changes that need an answer of the user. */
    val attention: List<CospendAttention> = emptyList(),
    val answeringRef: String? = null,
    /** Why the last answer could not be saved. It goes inside the sheet: a snackbar would be under it. */
    val answerError: UiText? = null,
    /** The server is doing something that the user has to wait for. */
    val isWorking: Boolean = false,
    val snackbarMessage: UiText? = null,
) {
    val active: List<CospendProject> get() = projects.filter { !it.isArchived }
    val archived: List<CospendProject> get() = projects.filter { it.isArchived }

    fun project(id: String): CospendProject? = projects.firstOrNull { it.id == id }

    fun bill(id: Long): CospendBill? = bills?.firstOrNull { it.id == id }

    /** The ones of a project, or all of them. */
    fun attentionIn(projectId: String?): List<CospendAttention> =
        if (projectId == null) attention else attention.filter { it.projectId == projectId }

    /** The server cannot be used. What was saved from it is still there, but there is no way to go on with it. */
    val isUnavailable: Boolean get() = availability != null && availability != CospendAvailability.AVAILABLE
}
