package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.TabItems
import com.desarrollodroide.nextcloudapps.feature.deck.utils.PickedFile
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** @param replyingTo the id of the comment that it answers. It is not in the list until this one arrives. */
data class CommentDraft(val text: String = "", val replyingTo: Int? = null)

/** @param reason what the server said. Without it, [what] could not be done is all that is known. */
data class CardFailure(val reason: UiText?, @param:StringRes val what: Int)

/**
 * What an open card has and the board does not bring: its files, its comments and its activity.
 *
 * It outlives the screen when it turns, so that what was on its way still has where to arrive. The rest of the card is
 * in [board], which Android and iOS share.
 *
 * @param openedCardId the card, as it was opened: see [BoardContentViewModel.getCardById].
 * @param boardId its board. [board] can open another one while something of this card is on its way.
 */
class CardDetailsViewModel(
    private val openedCardId: Int,
    private val boardId: Int,
    private val board: BoardContentViewModel,
    private val savedState: SavedStateHandle,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _files = MutableStateFlow(TabItems<Attachment>())
    val files: StateFlow<TabItems<Attachment>> = _files.asStateFlow()

    private val _comments = MutableStateFlow(TabItems<Comment>())
    val comments: StateFlow<TabItems<Comment>> = _comments.asStateFlow()

    private val _activity = MutableStateFlow(TabItems<Activity>())
    val activity: StateFlow<TabItems<Activity>> = _activity.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    /** Comments are not among the writes that [board] counts. A counter and not a boolean: they can overlap. */
    private val commentsInFlight = MutableStateFlow(0)
    val isSendingComment: StateFlow<Boolean> = commentsInFlight
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _failure = MutableStateFlow<CardFailure?>(null)
    val failure: StateFlow<CardFailure?> = _failure.asStateFlow()

    /** It is a Compose state and not a flow because a text field has to be told at once of what is typed in it. */
    var draft by mutableStateOf(CommentDraft(savedState[DRAFT_TEXT] ?: "", savedState[DRAFT_REPLY]))
        private set

    fun changeDraft(value: CommentDraft) {
        draft = value
        savedState[DRAFT_TEXT] = value.text
        savedState[DRAFT_REPLY] = value.replyingTo
    }

    fun openFiles() = load(_files, id = { it.type to it.id }) { board.getAttachments(it.id, it.stackId) }

    fun openComments() = load(_comments, id = { it.id }, newestFirst = true) { board.getComments(it.id) }

    fun openActivity() = load(_activity, id = { it.activityId }) { board.getCardActivity(it.id) }

    /**
     * What there was stays while it is asked for again, and also if that fails. What is added or deleted meanwhile is
     * kept: the answer may be from before.
     */
    private fun <T> load(
        tab: MutableStateFlow<TabItems<T>>,
        id: (T) -> Any,
        newestFirst: Boolean = false,
        request: suspend (Card) -> Result<List<T>>
    ) {
        val card = card() ?: return
        if (tab.value.isLoading) return
        tab.update { it.copy(isLoading = true) }
        val before = tab.value.items
        viewModelScope.launch {
            request(card)
                .onSuccess { answer ->
                    tab.update { TabItems(answer.withChangesSince(before, now = it.items, newestFirst, id)) }
                }
                .onFailure { tab.update { it.copy(isLoading = false, loadFailed = true) } }
        }
    }

    /**
     * Uploads a file to the card.
     *
     * @param read gives it, or null if it cannot be read. It can take long: the file may be big, or not on the device.
     */
    fun upload(read: () -> PickedFile?) {
        val opened = card()
        _isUploading.value = true
        finish {
            try {
                val file = withContext(ioDispatcher) { runCatching(read).getOrNull() }
                if (file == null) {
                    _failure.value = CardFailure(reason = null, R.string.deck_couldnt_read_that_file)
                    return@finish
                }
                // While the file was being read the card may have got its real id. Or another board may have been
                // opened, which does not have it.
                val card = card() ?: opened
                if (card == null) {
                    _failure.value = CardFailure(reason = null, R.string.deck_upload_failed)
                    return@finish
                }
                board.uploadAttachment(boardId, card.id, card.stackId, file.fileName, file.bytes)
                    .onSuccess { new -> _files.update { it.copy(items = it.items.without(new) + new) } }
                    .onFailure { fail(it, R.string.deck_upload_failed) }
            } finally {
                _isUploading.value = false
            }
        }
    }

    /** The whole attachment, because its id is only its own among the ones of its type. */
    fun deleteFile(file: Attachment) = finish {
        val card = card() ?: return@finish
        board.deleteAttachment(card.id, card.stackId, file.id, file.type)
            .onSuccess { _files.update { it.copy(items = it.items.without(file)) } }
            .onFailure { fail(it, R.string.deck_couldnt_delete_the_attachment) }
    }

    /** The field is emptied at once, or a second tap would send it twice. If it is rejected, it all comes back. */
    fun sendComment() {
        val card = card() ?: return
        val sent = draft
        if (sent.text.isBlank()) return
        changeDraft(CommentDraft())
        writeComment {
            board.createComment(card.id, sent.text, sent.replyingTo)
                .onSuccess { new ->
                    _comments.update { tab -> tab.copy(items = listOf(new) + tab.items.filter { it.id != new.id }) }
                }
                .onFailure {
                    fail(it, R.string.deck_couldnt_add_the_comment)
                    // Unless something else has been written meanwhile.
                    if (draft.text.isEmpty()) changeDraft(sent)
                }
        }
    }

    fun deleteComment(id: Int) {
        val card = card() ?: return
        writeComment {
            board.deleteComment(card.id, id)
                .onSuccess {
                    _comments.update { tab -> tab.copy(items = tab.items.filter { it.id != id }) }
                    if (draft.replyingTo == id) changeDraft(draft.copy(replyingTo = null))
                }
                .onFailure { fail(it, R.string.deck_couldnt_delete_the_comment) }
        }
    }

    private fun writeComment(write: suspend () -> Unit) {
        commentsInFlight.update { it + 1 }
        finish {
            try {
                write()
            } finally {
                commentsInFlight.update { it - 1 }
            }
        }
    }

    fun clearFailure() {
        _failure.value = null
    }

    private fun fail(error: Throwable, @StringRes what: Int) {
        _failure.value = CardFailure(error.uiText(), what)
    }

    /** Not the one it was opened with: a card created offline changes its id when it is uploaded. */
    private fun card(): Card? = board.getCardById(openedCardId)

    /** In the scope of the board, which is never closed: leaving must not stop halfway what the user has sent. */
    private fun finish(block: suspend () -> Unit) {
        board.viewModelScope.launch { block() }
    }

    private companion object {
        const val DRAFT_TEXT = "comment"
        const val DRAFT_REPLY = "replyingTo"
    }
}

private fun List<Attachment>.without(file: Attachment) = filterNot { it.id == file.id && it.type == file.type }

/**
 * An answer of the server with what has been added and deleted here since it was asked for.
 *
 * @param before what there was when it was asked for.
 * @param now what there is when it arrives.
 * @param newestFirst where the added ones go.
 */
internal fun <T> List<T>.withChangesSince(
    before: List<T>,
    now: List<T>,
    newestFirst: Boolean,
    id: (T) -> Any
): List<T> {
    val known = before.map(id).toSet()
    val current = now.map(id).toSet()
    val kept = filterNot { id(it) in known && id(it) !in current }
    val answered = kept.map(id).toSet()
    val added = now.filter { id(it) !in known && id(it) !in answered }
    return if (newestFirst) added + kept else kept + added
}
