package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.delay

/**
 * The screen of something that is not in the database. There is always a way back, and after a moment it says so: one that
 * has just been made takes a little to arrive.
 */
@Composable
fun GoneContent(icon: ImageVector, title: String, isRead: Boolean, onBackClick: () -> Unit) {
    var isGone by remember { mutableStateOf(false) }
    LaunchedEffect(isRead) {
        delay(ARRIVAL_MS)
        isGone = isRead
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        if (isGone) {
            EmptyContent(icon, title, stringResource(R.string.tripbook_is_gone_hint), Modifier.testTag("tb_gone"))
        }
        TopBarButton(
            Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onBackClick,
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private const val ARRIVAL_MS = 1_500L
