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
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ShareBookmarkSheet
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ShareBookmarkState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.ShareBookmarkViewModel
import com.desarrollodroide.nextcloudapps.feature.bookmarks.share.parseSharedLink
import com.desarrollodroide.nextcloudapps.theme.AppTheme
import org.koin.android.ext.android.get

/**
 * «Save to Bookmarks» en la hoja de compartir del sistema (Chrome, Telegram, cualquier app que
 * comparta texto con un enlace).
 *
 * Es una actividad transparente con una hoja inferior encima de la app de la que vienes: eliges
 * la carpeta, guardas y vuelves donde estabas, sin abrir NextcloudApps. En el manifiesto va con
 * `taskAffinity=""` y fuera de recientes, para no arrastrar la tarea principal de la app.
 */
class ShareToBookmarksActivity : ShareSheetActivity() {

    private val prefs by lazy { getSharedPreferences(SHARE_PREFS, Context.MODE_PRIVATE) }

    private val viewModel: ShareBookmarkViewModel by viewModels {
        viewModelFactory {
            initializer {
                ShareBookmarkViewModel(
                    sharedLink = parseSharedLink(
                        text = intent.getStringExtra(Intent.EXTRA_TEXT),
                        subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    ),
                    sessionUseCase = get(),
                    manageBookmarks = get(),
                    manageFolders = get(),
                    lastFolderId = prefs.getInt(KEY_LAST_FOLDER, NO_FOLDER).takeIf { it != NO_FOLDER },
                    rememberFolder = { id -> prefs.edit { putInt(KEY_LAST_FOLDER, id) } }
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Sin esto la barra de estado salía como una franja negra encima de la app de la que vienes.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val state by viewModel.state.collectAsState()

                LaunchedEffect(state) {
                    val saved = state as? ShareBookmarkState.Saved ?: return@LaunchedEffect
                    val where = saved.folderTitle?.let { " in $it" }.orEmpty()
                    confirmAndFinish("Saved to Bookmarks$where", saved.pending)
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
        // Por cuenta no hace falta: al cerrar sesión cambian las carpetas y, si la guardada ya no
        // existe, la hoja cae a «No folder» sola.
        const val KEY_LAST_FOLDER = "last_bookmark_folder"
        const val NO_FOLDER = Int.MIN_VALUE
    }
}
