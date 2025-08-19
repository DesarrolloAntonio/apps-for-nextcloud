package com.desarrollodroide.nextcloudapps.feature.auth.model

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollEndpoint

sealed interface LoginUiState {
    data object Empty : LoginUiState
    data object Loading : LoginUiState
    data class Success(val account: NextcloudAccount) : LoginUiState
    data class Error(val message: String) : LoginUiState
    data class Requires2FA(
        val loginFlowUrl: String,
        val pollData: PollEndpoint
    ) : LoginUiState
    data class MultipleAccounts(
        val accounts: List<NextcloudAccount>,
        val activeAccountId: String? = null
    ) : LoginUiState
}
