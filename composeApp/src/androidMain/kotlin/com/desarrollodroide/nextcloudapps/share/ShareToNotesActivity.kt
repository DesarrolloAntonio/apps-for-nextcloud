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
import com.desarrollodroide.nextcloudapps.feature.notes.share.ShareNoteSheet
import com.desarrollodroide.nextcloudapps.feature.notes.share.ShareNoteState
import com.desarrollodroide.nextcloudapps.feature.notes.share.ShareNoteViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareTarget
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.fetchLinkTitle
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.publishShareShortcut
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.removeShareShortcut
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.shareShortcutDestination
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.shareShortcutId
import com.desarrollodroide.nextcloudapps.notes.R as NotesR
import com.desarrollodroide.nextcloudapps.theme.UserTheme
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import org.koin.android.ext.android.get

/** "Save to Notes" in the share sheet. See ShareToBookmarksActivity. */
class ShareToNotesActivity : ShareSheetActivity() {

    private val prefs by lazy { getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE) }

    /** Category of the Direct Share shortcut, if the sheet is opened from one ("" = no category). */
    private val fromShortcut by lazy { intent.shareShortcutDestination(ShareTarget.NOTES) }

    private val viewModel: ShareNoteViewModel by viewModels {
        viewModelFactory {
            initializer {
                ShareNoteViewModel(
                    shared = sharedText(),
                    sessionUseCase = get(),
                    getNotes = get(),
                    manageNotes = get(),
                    lastCategory = fromShortcut ?: prefs.getString(KEY_LAST_CATEGORY, null),
                    rememberCategory = { prefs.edit { putString(KEY_LAST_CATEGORY, it) } },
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
                    val ready = state as? ShareNoteState.Ready
                    // The shortcut's category has no notes any more (emptied or renamed): drop the shortcut.
                    val shortcut = fromShortcut
                    if (ready != null && !shortcut.isNullOrEmpty() && ready.categories.isNotEmpty() &&
                        shortcut !in ready.categories
                    ) {
                        removeShareShortcut(this@ShareToNotesActivity, shareShortcutId(ShareTarget.NOTES, shortcut))
                    }

                    val saved = state as? ShareNoteState.Saved ?: return@LaunchedEffect
                    publishShareShortcut(
                        context = this@ShareToNotesActivity,
                        target = ShareTarget.NOTES,
                        destination = saved.category,
                        shortLabel = saved.category.ifEmpty { getString(UiR.string.common_notes) },
                        longLabel = getString(
                            R.string.app_shortcut_notes,
                            saved.category.ifEmpty { getString(UiR.string.common_no_category) }
                        ),
                        icon = R.drawable.ic_share_target_notes
                    )
                    val noteTitle = saved.noteTitle
                    val message = if (noteTitle != null) {
                        getString(
                            R.string.app_added_to,
                            noteTitle.ifBlank { getString(NotesR.string.notes_untitled) }
                        )
                    } else if (saved.category.isNotEmpty()) {
                        getString(R.string.app_saved_to_notes_in, saved.category)
                    } else {
                        getString(R.string.app_saved_to_notes)
                    }
                    confirmAndFinish(message, saved.pending)
                }
                ShareNoteSheet(
                    state = state,
                    onTitleChange = viewModel::onTitleChange,
                    onContentChange = viewModel::onContentChange,
                    onCategorySelected = viewModel::onCategorySelected,
                    onAppendingChange = viewModel::onAppendingChange,
                    onQueryChange = viewModel::onQueryChange,
                    onNoteSelected = viewModel::onNoteSelected,
                    onSave = viewModel::save,
                    onOpenApp = ::openAppAndFinish,
                    onDismiss = ::finish
                )
            }
        }
    }

    private companion object {
        const val KEY_LAST_CATEGORY = "last_note_category"
    }
}
