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
import com.desarrollodroide.nextcloudapps.feature.deck.share.ShareCardSheet
import com.desarrollodroide.nextcloudapps.feature.deck.share.ShareCardState
import com.desarrollodroide.nextcloudapps.feature.deck.share.ShareCardViewModel
import com.desarrollodroide.nextcloudapps.theme.AppTheme
import org.koin.android.ext.android.get

/** «Add to Deck» en la hoja de compartir. Ver ShareToBookmarksActivity. */
class ShareToDeckActivity : ShareSheetActivity() {

    private val prefs by lazy { getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE) }

    private val viewModel: ShareCardViewModel by viewModels {
        viewModelFactory {
            initializer {
                ShareCardViewModel(
                    shared = sharedText(),
                    sessionUseCase = get(),
                    observeBoards = get(),
                    manageCards = get(),
                    lastBoardId = prefs.getInt(KEY_LAST_BOARD, NONE).takeIf { it != NONE },
                    lastStackId = prefs.getInt(KEY_LAST_STACK, NONE).takeIf { it != NONE },
                    remember = { board, stack ->
                        prefs.edit { putInt(KEY_LAST_BOARD, board).putInt(KEY_LAST_STACK, stack) }
                    }
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val state by viewModel.state.collectAsState()
                LaunchedEffect(state) {
                    val saved = state as? ShareCardState.Saved ?: return@LaunchedEffect
                    val where = listOfNotNull(saved.boardTitle, saved.stackTitle).joinToString(" · ")
                        .takeIf { it.isNotEmpty() }?.let { " in $it" }.orEmpty()
                    confirmAndFinish("Added to Deck$where", saved.pending)
                }
                ShareCardSheet(
                    state = state,
                    onTitleChange = viewModel::onTitleChange,
                    onDescriptionChange = viewModel::onDescriptionChange,
                    onBoardSelected = viewModel::onBoardSelected,
                    onStackSelected = viewModel::onStackSelected,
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
