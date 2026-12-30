package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.NoCardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.previewCard
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** An open card. Its header has the arrow and reaches the edges of the screen, so there is no bar. */
@Composable
fun CardDetailsPaneContent(
    state: CardDetailsState,
    actions: CardActions,
    snackbar: SnackbarHostState,
    onBackClick: () -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        // Only the BOTTOM gap. The top is handled by the header itself, which goes under the status
        // bar on purpose so its color reaches the screen edge; if the Scaffold reserved it too there
        // would be two gaps and the header would float with a strip of background above it.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    ) { insets ->
        Box(modifier = Modifier.fillMaxSize().padding(insets)) {
            SelectionContainer { CardDetailsContent(state, actions, onBackClick) }
        }
    }
}

/** What there is in place of a card. @param isOpening it is on its way. If not, somebody has deleted it. */
@Composable
fun MissingCardContent(isOpening: Boolean, onBackClick: () -> Unit) {
    AppPane(bar = { AppPaneBar(title = "", onBackClick = onBackClick) }) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (isOpening) CircularProgressIndicator() else Text(stringResource(R.string.deck_card_not_found))
        }
    }
}

@Composable
private fun PanePreview(state: CardDetailsState) {
    AppTheme {
        CardDetailsPaneContent(state, NoCardActions, remember { SnackbarHostState() }, onBackClick = {})
    }
}

@ThemePreviews
@Composable
private fun CardFilledPreview() = PanePreview(previewCard)

@ThemePreviews
@Composable
private fun CardReadOnlyPreview() = PanePreview(previewCard.copy(canEdit = false))

@ThemePreviews
@Composable
private fun CardArchivedPreview() =
    PanePreview(previewCard.copy(card = DeckPreviewData.sampleCardArchived, description = ""))

@ThemePreviews
@Composable
private fun CardSavingPreview() = PanePreview(previewCard.copy(isSaving = true))

@ThemePreviews
@Composable
private fun CardOpeningPreview() {
    AppTheme { MissingCardContent(isOpening = true, onBackClick = {}) }
}

@ThemePreviews
@Composable
private fun CardNotFoundPreview() {
    AppTheme { MissingCardContent(isOpening = false, onBackClick = {}) }
}
