package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.AccentColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.cospend.isSettled

/** Green for what the user gets back, rose for what they owe, and the one of any other card for nothing. */
@Composable
fun balanceColors(balance: Double?): AccentColors = when {
    balance == null || balance.isSettled ->
        AccentColors(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.onSurface)
    balance > 0 -> ExpressiveAccent.Sage.colors()
    else -> ExpressiveAccent.Rose.colors()
}

/** What the amount next to it is. */
@Composable
fun balanceText(balance: Double): String = stringResource(
    when {
        balance.isSettled -> R.string.cospend_all_settled
        balance > 0 -> R.string.cospend_you_get_back
        else -> R.string.cospend_you_owe
    }
)
