package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import kotlinx.coroutines.delay

/** The frame of everything that opens from the bottom in Tasks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TasksSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    sidePadding: Dp = 20.dp,
    /** False for what has a list of its own that scrolls. */
    isScrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.exposeTestTags()
                .then(if (isScrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(start = sidePadding, end = sidePadding, bottom = 24.dp)
        ) {
            title?.let {
                Text(it, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

/** For the field that is written in as soon as a sheet opens. */
@Composable
internal fun rememberFirstFocus(): FocusRequester {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // While the sheet comes in, the field may not be there yet.
        var isFocused = false
        repeat(20) {
            if (!isFocused) isFocused = focus.requestFocus()
            if (!isFocused) delay(25)
        }
    }
    return focus
}
