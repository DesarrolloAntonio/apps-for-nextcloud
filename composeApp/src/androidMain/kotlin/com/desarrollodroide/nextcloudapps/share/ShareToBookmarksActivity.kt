package com.desarrollodroide.nextcloudapps.share

import android.content.Context
import android.content.Intent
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
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ROOT_FOLDER_ID
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ShareBookmarkSheet
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ShareBookmarkState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ShareBookmarkViewModel
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.parseSharedLink
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareTarget
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.publishShareShortcut
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.removeShareShortcut
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.shareShortcutDestination
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.shareShortcutId
import com.desarrollodroide.nextcloudapps.theme.UserTheme
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import org.koin.android.ext.android.get

/**
 * "Save to Bookmarks" in the system share sheet (Chrome, Telegram, any app that shares text with
 * a link).
 *
 * It is a transparent activity with a bottom sheet on top of the app you come from: you pick the
 * folder, save, and go back to where you were, without opening NextcloudApps. In the manifest it
 * has `taskAffinity=""` and is excluded from recents, so it does not drag the app's main task.
 */
class ShareToBookmarksActivity : ShareSheetActivity() {

    private val prefs by lazy { getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE) }

    /** Folder of the Direct Share shortcut, if the sheet is opened from one. Wins over "the last one". */
    private val fromShortcut by lazy { intent.shareShortcutDestination(ShareTarget.BOOKMARKS)?.toIntOrNull() }

    private val viewModel: ShareBookmarkViewModel by viewModels {
        viewModelFactory {
            initializer {
                ShareBookmarkViewModel(
                    sharedLink = parseSharedLink(
                        text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
                        subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    ),
                    sessionUseCase = get(),
                    manageBookmarks = get(),
                    manageFolders = get(),
                    getBookmarks = get(),
                    lastFolderId = fromShortcut ?: prefs.getInt(KEY_LAST_FOLDER, NO_FOLDER).takeIf { it != NO_FOLDER },
                    rememberFolder = { id -> prefs.edit { putInt(KEY_LAST_FOLDER, id) } }
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Without this, the status bar shows up as a black strip over the app you come from.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            UserTheme {
                val state by viewModel.state.collectAsState()

                LaunchedEffect(state) {
                    val ready = state as? ShareBookmarkState.Ready
                    // The shortcut's folder no longer exists: drop the shortcut.
                    val shortcut = fromShortcut
                    if (ready != null && shortcut != null && shortcut != ROOT_FOLDER_ID &&
                        ready.folders.isNotEmpty() && ready.folders.none { it.id == shortcut }
                    ) {
                        removeShareShortcut(
                            this@ShareToBookmarksActivity,
                            shareShortcutId(ShareTarget.BOOKMARKS, shortcut.toString())
                        )
                    }

                    val saved = state as? ShareBookmarkState.Saved ?: return@LaunchedEffect
                    publishShareShortcut(
                        context = this@ShareToBookmarksActivity,
                        target = ShareTarget.BOOKMARKS,
                        destination = saved.folderId.toString(),
                        shortLabel = saved.folderTitle ?: getString(UiR.string.common_bookmarks),
                        longLabel = getString(
                            R.string.app_shortcut_bookmarks,
                            saved.folderTitle ?: getString(UiR.string.common_no_folder)
                        ),
                        icon = R.drawable.ic_share_target_bookmarks
                    )
                    val message = saved.folderTitle?.let { getString(R.string.app_saved_to_bookmarks_in, it) }
                        ?: getString(R.string.app_saved_to_bookmarks)
                    confirmAndFinish(message, saved.pending)
                }

                ShareBookmarkSheet(
                    state = state,
                    onTitleChange = viewModel::onTitleChange,
                    onFolderSelected = viewModel::onFolderSelected,
                    onSave = viewModel::save,
                    onOpenApp = ::openAppAndFinish,
                    onDismiss = ::finish
                )
            }
        }
    }

    private companion object {
        const val KEY_LAST_FOLDER = "last_bookmark_folder"
        const val NO_FOLDER = Int.MIN_VALUE
    }
}
