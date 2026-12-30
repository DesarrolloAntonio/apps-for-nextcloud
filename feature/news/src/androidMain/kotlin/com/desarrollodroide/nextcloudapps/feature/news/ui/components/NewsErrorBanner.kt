package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.isSyncFailure
import com.desarrollodroide.nextcloudapps.feature.ui.components.InfoBanner
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * What failed, on top of the list of feeds or articles.
 *
 * Only a sync can be retried from here; the rest say what happened and are closed.
 */
@Composable
internal fun NewsErrorBanner(
    error: UiText,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSyncError = error.isSyncFailure()
    InfoBanner(
        text = (if (isSyncError) UiMessage.SHOWING_SAVED_ARTICLES.text() else error).asString(),
        modifier = modifier,
        onDismiss = onDismiss,
        actionText = if (isSyncError) stringResource(UiR.string.common_retry) else null,
        onAction = onRetry
    )
}
