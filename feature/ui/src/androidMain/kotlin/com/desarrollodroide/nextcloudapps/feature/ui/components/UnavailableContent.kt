package com.desarrollodroide.nextcloudapps.feature.ui.components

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * Why an app of the server cannot be used, and what to do about it.
 *
 * @param isChecking the server is being asked again.
 * @param storeText the button that leads to the app store of the server, if it helps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnavailableContent(
    appName: String,
    icon: ImageVector,
    accent: ExpressiveAccent,
    title: String,
    text: String,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    onBackClick: () -> Unit,
    testTag: String,
    storeText: String? = null,
    onOpenStore: () -> Unit = {},
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(appName, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    TopBarButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), onBackClick)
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
                .testTag(testTag)
        ) {
            val colors = accent.colors()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(168.dp).clip(ExpressiveShape.Sunny.asShape()).background(colors.container)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = colors.onContainer,
                    modifier = Modifier.size(76.dp)
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp)
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            )
            Button(onClick = onCheckAgain, enabled = !isChecking, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.common_check_again))
            }
            if (storeText != null) {
                TextButton(onClick = onOpenStore) { Text(storeText) }
            }
        }
    }
}
