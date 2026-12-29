package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import android.content.ClipData
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.FIRST_LIST_COLOR
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ListFormSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.OptionsSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.OrderListsSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.ShareListSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.TrashSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksFile
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.TextFileSaver
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.tasks.R
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What opens over the screen to do something with a list, or with all of them. */
internal enum class ListDoing { EDIT, SHARE, DELETE_CLOSED, DELETE, TRASH, OPTIONS, ORDER }

/** Which of them is open, and about which list. */
@Stable
internal class ListsDoing(doing: ListDoing? = null, listId: Long? = null) {
    var doing by mutableStateOf(doing)
        private set
    var listId by mutableStateOf(listId)
        private set

    fun open(doing: ListDoing, listId: Long? = null) {
        this.listId = listId
        this.doing = doing
    }

    fun close() { doing = null }

    companion object {
        val Saver = listSaver<ListsDoing, Any?>(
            save = { listOf(it.doing?.name, it.listId) },
            restore = { (doing, listId) -> ListsDoing((doing as String?)?.let(ListDoing::valueOf), listId as Long?) }
        )
    }
}

/** The menu of a list, the same among the others and when it is open. */
@Composable
internal fun ListMenu(
    isOpen: Boolean,
    list: TaskList,
    doing: ListsDoing,
    viewModel: TaskListsViewModel,
    onDismiss: () -> Unit
) = AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
    @Composable
    fun item(text: Int, icon: ImageVector, tag: String, isDestructive: Boolean = false, onClick: () -> Unit) =
        AppDropdownMenuItem(
            text = stringResource(text),
            icon = icon,
            isDestructive = isDestructive,
            onClick = { onDismiss(); onClick() },
            modifier = Modifier.testTag(tag)
        )
    if (list.canWrite) {
        item(R.string.tasks_edit_list, Icons.Outlined.Edit, "tasks_edit_list") { doing.open(ListDoing.EDIT, list.id) }
    }
    if (!list.isShared) {
        item(R.string.tasks_share_list, Icons.Outlined.Share, "tasks_share_list") {
            doing.open(ListDoing.SHARE, list.id)
        }
    }
    item(R.string.tasks_copy_address, Icons.Outlined.Link, "tasks_copy_address") { viewModel.copyAddress(list.id) }
    item(R.string.tasks_export, Icons.Outlined.FileUpload, "tasks_export_list") { viewModel.export(list) }
    AppDropdownMenuDivider()
    if (list.canWrite) {
        item(R.string.tasks_delete_closed, Icons.Outlined.DeleteSweep, "tasks_delete_closed") {
            doing.open(ListDoing.DELETE_CLOSED, list.id)
        }
    }
    if (list.isShared) {
        item(R.string.tasks_leave_list, Icons.Outlined.VisibilityOff, "tasks_delete_list", isDestructive = true) {
            doing.open(ListDoing.DELETE, list.id)
        }
    } else {
        item(R.string.tasks_delete_list, Icons.Outlined.Delete, "tasks_delete_list", isDestructive = true) {
            doing.open(ListDoing.DELETE, list.id)
        }
    }
}

/**
 * What is open of [doing], and what comes out of it.
 *
 * @param views the ones that are among the lists. On a phone, today and the week have a tab of their own.
 */
@Composable
internal fun ListsDoingHost(
    doing: ListsDoing,
    views: List<TasksView>,
    state: TasksUiState,
    viewModel: TasksViewModel,
    listsViewModel: TaskListsViewModel,
    snackbar: SnackbarHostState
) {
    val listsState by listsViewModel.uiState.collectAsStateWithLifecycle()
    val close = { doing.close(); listsViewModel.clearError() }
    val list = state.lists.firstOrNull { it.id == doing.listId }

    // What was asked for has been done, and what was open to ask for it closes. In the others there is more to do.
    var seen by rememberSaveable { mutableIntStateOf(listsState.done) }
    LaunchedEffect(listsState.done) {
        val closes = doing.doing == ListDoing.EDIT || doing.doing == ListDoing.ORDER
        if (listsState.done != seen && closes) close()
        seen = listsState.done
    }

    val error = listsState.error?.asString()
    when (doing.doing) {
        null -> LaunchedEffect(error) {
            // With nothing open there is nowhere else to tell it.
            if (error != null) {
                snackbar.showSnackbar(error)
                listsViewModel.clearError()
            }
        }
        ListDoing.EDIT -> list?.let {
            ListFormSheet(
                title = stringResource(R.string.tasks_edit_list),
                action = stringResource(UiR.string.common_save),
                initialName = it.name,
                initialColor = it.color ?: FIRST_LIST_COLOR,
                isBusy = listsState.isBusy,
                error = error,
                onSave = { name, color -> listsViewModel.edit(it.id, name, color) },
                onDismiss = close
            )
        }
        ListDoing.SHARE -> list?.let { ShareListSheet(it, listsState, listsViewModel, close) }
        ListDoing.DELETE_CLOSED -> list?.let {
            ConfirmDeleteDialog(
                title = stringResource(R.string.tasks_delete_closed_question),
                text = stringResource(R.string.tasks_delete_closed_why, it.name),
                onDismiss = close,
                onConfirm = { close(); viewModel.deleteClosed(it.id) },
                confirmTestTag = "tasks_confirm"
            )
        }
        ListDoing.DELETE -> list?.let {
            ConfirmDeleteDialog(
                title = stringResource(
                    if (it.isShared) R.string.tasks_leave_list_question else R.string.tasks_delete_list_question, it.name
                ),
                text = stringResource(
                    if (it.isShared) R.string.tasks_leave_list_why else R.string.tasks_delete_list_why
                ),
                confirmText = if (it.isShared) stringResource(R.string.tasks_leave_list) else null,
                onDismiss = close,
                onConfirm = { close(); listsViewModel.delete(it.id) },
                confirmTestTag = "tasks_confirm"
            )
        }
        ListDoing.TRASH -> TrashSheet(listsState, state.now, listsViewModel, close)
        ListDoing.OPTIONS ->
            OptionsSheet(state, views, viewModel::setDefaultList, viewModel::setViewVisibility, close)
        ListDoing.ORDER -> OrderListsSheet(state.lists, listsState.isBusy, error, listsViewModel::order, close)
    }

    val resources = LocalResources.current
    LaunchedEffect(listsState.snackbarMessage) {
        listsState.snackbarMessage?.let {
            snackbar.showSnackbar(it.asString(resources))
            listsViewModel.clearSnackbar()
        }
    }
    CalendarFileSaver(listsState.file, snackbar, listsViewModel::fileKept)
    CalendarFileSaver(state.file, snackbar, viewModel::fileKept)

    val clipboard = LocalClipboard.current
    val copied = stringResource(R.string.tasks_address_copied)
    LaunchedEffect(listsState.addressToCopy) {
        val address = listsState.addressToCopy ?: return@LaunchedEffect
        clipboard.setClipEntry(ClipData.newPlainText(address, address).toClipEntry())
        listsViewModel.addressCopied()
        snackbar.showSnackbar(copied)
    }
    val context = LocalContext.current
    LaunchedEffect(listsState.addressToOpen) {
        val address = listsState.addressToOpen ?: return@LaunchedEffect
        listsViewModel.addressOpened()
        context.openOutside(address.toUri())
    }
}

@Composable
private fun CalendarFileSaver(file: TasksFile?, snackbar: SnackbarHostState, onKept: () -> Unit) {
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.tasks_file_saved)
    val notSaved = stringResource(R.string.tasks_file_not_saved)
    TextFileSaver(file?.name, file?.text, "text/calendar") { isSaved ->
        onKept()
        if (isSaved != null) scope.launch { snackbar.showSnackbar(if (isSaved) saved else notSaved) }
    }
}

@Composable
internal fun rememberListsDoing(): ListsDoing = rememberSaveable(saver = ListsDoing.Saver) { ListsDoing() }
