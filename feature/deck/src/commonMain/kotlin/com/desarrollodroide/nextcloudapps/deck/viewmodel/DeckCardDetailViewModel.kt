//package com.desarrollodroide.nextcloudapps.deck.viewmodel
//
//import androidx.lifecycle.ViewModel
//import androidx.lifecycle.viewModelScope
//import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
//import com.desarrollodroide.nextcloudapps.model.deck.*
//import kotlinx.coroutines.flow.MutableStateFlow
//import kotlinx.coroutines.flow.StateFlow
//import kotlinx.coroutines.flow.asStateFlow
//import kotlinx.coroutines.flow.update
//import kotlinx.coroutines.launch
//
//data class CardDetailUiState(
//    val isLoading: Boolean = false,
//    val card: Card? = null,
//    val board: Board? = null,
//    val comments: List<Comment> = emptyList(),
//    val error: String? = null
//)
//
//class DeckCardDetailViewModel(
//    private val boardId: Long,
//    private val stackId: Long,
//    private val cardId: Long,
//    private val repository: DeckRepository
//) : ViewModel() {
//
//    private val _uiState = MutableStateFlow(CardDetailUiState())
//    val uiState: StateFlow<CardDetailUiState> = _uiState.asStateFlow()
//
//    init {
//        loadCardDetails()
//    }
//
//    fun refresh() {
//        loadCardDetails()
//    }
//
//    private fun loadCardDetails() {
//        viewModelScope.launch {
//            _uiState.update { it.copy(isLoading = true, error = null) }
//
//            try {
//                val board = repository.getBoard(boardId)
//                val card = repository.getCard(boardId, stackId, cardId)
//                val comments = repository.getCardComments(boardId, stackId, cardId)
//
//                _uiState.update {
//                    it.copy(
//                        isLoading = false,
//                        board = board,
//                        card = card,
//                        comments = comments.sortedByDescending { comment ->
//                            comment.creationDateTime
//                        }
//                    )
//                }
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(
//                        isLoading = false,
//                        error = e.message ?: "Failed to load card details"
//                    )
//                }
//            }
//        }
//    }
//
//    fun updateTitle(newTitle: String) {
//        viewModelScope.launch {
//            try {
//                repository.updateCard(
//                    boardId = boardId,
//                    stackId = stackId,
//                    cardId = cardId,
//                    title = newTitle
//                )
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to update title")
//                }
//            }
//        }
//    }
//
//    fun updateDescription(newDescription: String) {
//        viewModelScope.launch {
//            try {
//                repository.updateCard(
//                    boardId = boardId,
//                    stackId = stackId,
//                    cardId = cardId,
//                    description = newDescription
//                )
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to update description")
//                }
//            }
//        }
//    }
//
//    fun markAsDone() {
//        viewModelScope.launch {
//            try {
//                val currentTime = System.currentTimeMillis() / 1000
//                repository.updateCard(
//                    boardId = boardId,
//                    stackId = stackId,
//                    cardId = cardId,
//                    done = currentTime.toString()
//                )
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to mark as done")
//                }
//            }
//        }
//    }
//
//    fun archiveCard() {
//        viewModelScope.launch {
//            try {
//                repository.archiveCard(boardId, stackId, cardId)
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to archive card")
//                }
//            }
//        }
//    }
//
//    fun deleteCard() {
//        viewModelScope.launch {
//            try {
//                repository.deleteCard(boardId, stackId, cardId)
//                // Card deleted, should navigate back
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to delete card")
//                }
//            }
//        }
//    }
//
//    fun addLabel(label: Label) {
//        viewModelScope.launch {
//            try {
//                repository.assignLabel(boardId, stackId, cardId, label.id)
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to add label")
//                }
//            }
//        }
//    }
//
//    fun removeLabel(label: Label) {
//        viewModelScope.launch {
//            try {
//                repository.removeLabel(boardId, stackId, cardId, label.id)
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to remove label")
//                }
//            }
//        }
//    }
//
//    fun assignUser(user: Owner) {
//        viewModelScope.launch {
//            try {
//                repository.assignUser(boardId, stackId, cardId, user.uid)
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to assign user")
//                }
//            }
//        }
//    }
//
//    fun removeUser(assignedUser: AssignedUser) {
//        viewModelScope.launch {
//            try {
//                repository.unassignUser(
//                    boardId,
//                    stackId,
//                    cardId,
//                    assignedUser.participant.uid
//                )
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to remove user")
//                }
//            }
//        }
//    }
//
//    fun addComment(message: String) {
//        viewModelScope.launch {
//            try {
//                repository.addComment(boardId, stackId, cardId, message)
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to add comment")
//                }
//            }
//        }
//    }
//
//    fun deleteComment(comment: Comment) {
//        viewModelScope.launch {
//            try {
//                repository.deleteComment(boardId, stackId, cardId, comment.id)
//                loadCardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to delete comment")
//                }
//            }
//        }
//    }
//}
