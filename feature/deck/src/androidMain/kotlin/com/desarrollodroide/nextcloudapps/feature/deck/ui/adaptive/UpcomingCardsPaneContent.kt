package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.NoCardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.UpcomingCardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** What can be done with the upcoming cards. */
data class UpcomingCardsActions(
    val onRefresh: () -> Unit,
    val onToggleSection: (DateUtils.UpcomingCategory) -> Unit,
    /** Opening a card is the first entry of its menu. */
    val cards: CardMenuActions
)

/** The cards of all the boards by how close their date is. @param onBackClick null with the boards in view. */
@Composable
fun UpcomingCardsPaneContent(
    state: UpcomingCardsUiState,
    actions: UpcomingCardsActions,
    snackbar: SnackbarHostState,
    onBackClick: (() -> Unit)?
) {
    AppPane(
        bar = { AppPaneBar(title = stringResource(R.string.deck_upcoming_cards), onBackClick = onBackClick) },
        isUnderSystemBar = true,
        snackbar = snackbar
    ) { room ->
        val top = room.calculateTopPadding()
        PullToRefresh(
            // The progress bar below says that the boards are arriving: this is only the gesture.
            isRefreshing = false,
            onRefresh = actions.onRefresh,
            room = room
        ) {
            Box {
                UpcomingCardsContent(state, actions, top, bottomPadding = room.calculateBottomPadding())
                // The boards are downloaded one at a time, and the list grows meanwhile.
                if (state.isFetchingBoards && !state.isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(top = top)
                    )
                }
            }
        }
    }
}

@Composable
private fun PanePreview(state: UpcomingCardsUiState) {
    AppTheme {
        UpcomingCardsPaneContent(
            state = state,
            actions = UpcomingCardsActions(onRefresh = {}, onToggleSection = {}, cards = NoCardMenuActions),
            snackbar = remember { SnackbarHostState() },
            onBackClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun UpcomingPreview() = PanePreview(
    DeckPreviewData.upcoming.copy(
        expandedSections = setOf(DateUtils.UpcomingCategory.OVERDUE, DateUtils.UpcomingCategory.TOMORROW),
        isFetchingBoards = true
    )
)

@ThemePreviews
@Composable
private fun UpcomingEmptyPreview() = PanePreview(UpcomingCardsUiState(isLoading = false))

@ThemePreviews
@Composable
private fun UpcomingLoadingPreview() = PanePreview(UpcomingCardsUiState())
