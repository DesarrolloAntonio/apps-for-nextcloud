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
import com.desarrollodroide.nextcloudapps.feature.notes.share.ShareNoteSheet
import com.desarrollodroide.nextcloudapps.feature.notes.share.ShareNoteState
import com.desarrollodroide.nextcloudapps.feature.notes.share.ShareNoteViewModel
import com.desarrollodroide.nextcloudapps.theme.AppTheme
import org.koin.android.ext.android.get

/** «Save to Notes» en la hoja de compartir. Ver ShareToBookmarksActivity. */
class ShareToNotesActivity : ShareSheetActivity() {

    private val prefs by lazy { getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE) }

    private val viewModel: ShareNoteViewModel by viewModels {
        viewModelFactory {
            initializer {
                ShareNoteViewModel(
                    shared = sharedText(),
                    sessionUseCase = get(),
                    getNotes = get(),
                    manageNotes = get(),
                    lastCategory = prefs.getString(KEY_LAST_CATEGORY, null),
                    rememberCategory = { prefs.edit { putString(KEY_LAST_CATEGORY, it) } }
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
                    val saved = state as? ShareNoteState.Saved ?: return@LaunchedEffect
                    val where = saved.category.takeIf { it.isNotEmpty() }?.let { " in $it" }.orEmpty()
                    confirmAndFinish("Saved to Notes$where", saved.pending)
                }
                ShareNoteSheet(
                    state = state,
                    onTitleChange = viewModel::onTitleChange,
                    onContentChange = viewModel::onContentChange,
                    onCategorySelected = viewModel::onCategorySelected,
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
