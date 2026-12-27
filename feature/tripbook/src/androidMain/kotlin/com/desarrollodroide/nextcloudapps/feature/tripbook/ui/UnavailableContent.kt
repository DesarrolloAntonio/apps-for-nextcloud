package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.openOutside
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Why the server cannot be used, and what to do about it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnavailableContent(
    availability: TripbookAvailability,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val (title, text) = when (availability) {
        TripbookAvailability.SERVER_TOO_OLD -> R.string.tripbook_server_too_old to R.string.tripbook_server_too_old_text
        TripbookAvailability.APP_TOO_OLD -> R.string.tripbook_app_too_old to R.string.tripbook_app_too_old_text
        else -> R.string.tripbook_not_installed to R.string.tripbook_not_installed_text
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tripbook_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    TopBarButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onBackClick)
                }
            )
        }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(32.dp)
                .testTag("tb_unavailable")
        ) {
            val rose = ExpressiveAccent.Rose.colors()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(168.dp).clip(ExpressiveShape.Sunny.asShape()).background(rose.container)
            ) {
                Icon(
                    Icons.Filled.Luggage,
                    contentDescription = null,
                    tint = rose.onContainer,
                    modifier = Modifier.size(76.dp)
                )
            }
            Text(
                stringResource(title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp)
            )
            Text(
                stringResource(text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            )
            Button(onClick = onCheckAgain, enabled = !isChecking, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.tripbook_check_again))
            }
            if (availability != TripbookAvailability.APP_TOO_OLD) {
                TextButton(onClick = { context.openOutside(APP_STORE.toUri()) }) {
                    Text(stringResource(R.string.tripbook_see_in_app_store))
                }
            }
        }
    }
}

private const val APP_STORE = "https://apps.nextcloud.com/apps/tripbook"

@ThemePreviews
@Composable
private fun UnavailableContentPreview() = AppTheme {
    UnavailableContent(TripbookAvailability.NOT_INSTALLED, isChecking = false, onCheckAgain = {}, onBackClick = {})
}
