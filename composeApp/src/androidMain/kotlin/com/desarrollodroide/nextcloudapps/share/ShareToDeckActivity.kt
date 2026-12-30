package com.desarrollodroide.nextcloudapps.share

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.edit
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.desarrollodroide.nextcloudapps.R
import com.desarrollodroide.nextcloudapps.feature.deck.share.ShareCardSheet
import com.desarrollodroide.nextcloudapps.feature.deck.share.ShareCardState
import com.desarrollodroide.nextcloudapps.feature.deck.share.ShareCardViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareTarget
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.deckShortcutDestination
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.fetchLinkTitle
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseDeckShortcutDestination
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.publishShareShortcut
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.removeShareShortcut
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.shareShortcutDestination
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.shareShortcutId
import com.desarrollodroide.nextcloudapps.theme.UserTheme
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import org.koin.android.ext.android.get

/** "Add to Deck" in the share sheet. See ShareToBookmarksActivity. */
class ShareToDeckActivity : ShareSheetActivity() {

    private val prefs by lazy { getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE) }

    /** Board and stack of the Direct Share shortcut, if the sheet is opened from one. Wins over "the last one". */
    private val fromShortcut by lazy {
        intent.shareShortcutDestination(ShareTarget.DECK)?.let(::parseDeckShortcutDestination)
    }

    private val viewModel: ShareCardViewModel by viewModels {
        viewModelFactory {
            initializer {
                ShareCardViewModel(
                    shared = sharedText(),
                    sessionUseCase = get(),
                    observeBoards = get(),
                    manageCards = get(),
                    lastBoardId = fromShortcut?.first ?: prefs.getInt(KEY_LAST_BOARD, NONE).takeIf { it != NONE },
                    lastStackId = fromShortcut?.second ?: prefs.getInt(KEY_LAST_STACK, NONE).takeIf { it != NONE },
                    remember = { board, stack ->
                        prefs.edit { putInt(KEY_LAST_BOARD, board).putInt(KEY_LAST_STACK, stack) }
                    },
                    fetchTitle = { fetchLinkTitle(it) },
                    isOnline = { isOnline() }
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            UserTheme {
                val state by viewModel.state.collectAsState()
                LaunchedEffect(state) {
                    val ready = state as? ShareCardState.Ready
                    // The shortcut's board is gone (archived, no permission): drop the shortcut.
                    val shortcut = fromShortcut
                    if (ready != null && shortcut != null && ready.boards.isNotEmpty() &&
                        ready.boards.none { it.id == shortcut.first }
                    ) {
                        removeShareShortcut(
                            this@ShareToDeckActivity,
                            shareShortcutId(ShareTarget.DECK, deckShortcutDestination(shortcut.first, shortcut.second))
                        )
                    }

                    val saved = state as? ShareCardState.Saved ?: return@LaunchedEffect
                    val where = listOfNotNull(saved.boardTitle, saved.stackTitle).joinToString(" › ")
                    publishShareShortcut(
                        context = this@ShareToDeckActivity,
                        target = ShareTarget.DECK,
                        destination = deckShortcutDestination(saved.boardId, saved.stackId),
                        shortLabel = saved.stackTitle ?: getString(UiR.string.common_deck),
                        longLabel = getString(R.string.app_shortcut_deck, where),
                        icon = R.drawable.ic_share_target_deck
                    )
                    val message = if (saved.cardTitle != null) {
                        getString(R.string.app_added_to, saved.cardTitle)
                    } else if (where.isNotEmpty()) {
                        getString(R.string.app_added_to_deck_in, where)
                    } else {
                        getString(R.string.app_added_to_deck)
                    }
                    confirmAndFinish(message, saved.pending)
                }
                ShareCardSheet(
                    state = state,
                    onTitleChange = viewModel::onTitleChange,
                    onDescriptionChange = viewModel::onDescriptionChange,
                    onBoardSelected = viewModel::onBoardSelected,
                    onStackSelected = viewModel::onStackSelected,
                    onAppendingChange = viewModel::onAppendingChange,
                    onCardSelected = viewModel::onCardSelected,
                    onSave = viewModel::save,
                    onOpenApp = ::openAppAndFinish,
                    onDismiss = ::finish
                )
            }
        }
    }

    private companion object {
        const val KEY_LAST_BOARD = "last_deck_board"
        const val KEY_LAST_STACK = "last_deck_stack"
        const val NONE = Int.MIN_VALUE
    }
}
