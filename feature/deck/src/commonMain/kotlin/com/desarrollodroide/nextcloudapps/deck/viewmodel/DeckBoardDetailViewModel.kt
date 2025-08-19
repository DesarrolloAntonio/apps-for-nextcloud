//package com.desarrollodroide.nextcloudapps.deck.viewmodel
//
//import androidx.lifecycle.ViewModel
//import androidx.lifecycle.viewModelScope
//import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
//import com.desarrollodroide.nextcloudapps.model.deck.Board
//import com.desarrollodroide.nextcloudapps.model.deck.Card
//import com.desarrollodroide.nextcloudapps.model.deck.Label
//import com.desarrollodroide.nextcloudapps.model.deck.Owner
//import com.desarrollodroide.nextcloudapps.model.deck.Stack
//import kotlinx.coroutines.flow.MutableStateFlow
//import kotlinx.coroutines.flow.StateFlow
//import kotlinx.coroutines.flow.asStateFlow
//import kotlinx.coroutines.flow.update
//import kotlinx.coroutines.launch
//
//data class BoardDetailUiState(
//    val isLoading: Boolean = false,
//    val board: Board? = null,
//    val stacks: List<Stack> = emptyList(),
//    val error: String? = null,
//    val selectedLabels: Set<Long> = emptySet(),
//    val selectedUsers: Set<String> = emptySet()
//)
//
//class DeckBoardDetailViewModel(
//    private val boardId: Long,
//    private val repository: DeckRepository
//) : ViewModel() {
//
//    private val _uiState = MutableStateFlow(BoardDetailUiState())
//    val uiState: StateFlow<BoardDetailUiState> = _uiState.asStateFlow()
//
//    init {
//        loadBoardDetails()
//    }
//
//    fun refresh() {
//        loadBoardDetails()
//    }
//
//    private fun loadBoardDetails() {
//        viewModelScope.launch {
//            _uiState.update { it.copy(isLoading = true, error = null) }
//
//            try {
//                val board = repository.getBoard(boardId)
//                val stacks = repository.getStacks(boardId)
//
//                _uiState.update {
//                    it.copy(
//                        isLoading = false,
//                        board = board,
//                        stacks = stacks.sortedBy { stack -> stack.order }
//                    )
//                }
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(
//                        isLoading = false,
//                        error = e.message ?: "Failed to load board details"
//                    )
//                }
//            }
//        }
//    }
//
//    fun createStack(title: String) {
//        viewModelScope.launch {
//            try {
//                val maxOrder = _uiState.value.stacks.maxOfOrNull { it.order } ?: 0
//                repository.createStack(boardId, title, maxOrder + 1)
//                loadBoardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to create stack")
//                }
//            }
//        }
//    }
//
//    fun updateStack(stackId: Long, title: String) {
//        viewModelScope.launch {
//            try {
//                repository.updateStack(boardId, stackId, title)
//                loadBoardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to update stack")
//                }
//            }
//        }
//    }
//
//    fun deleteStack(stackId: Long) {
//        viewModelScope.launch {
//            try {
//                repository.deleteStack(boardId, stackId)
//                loadBoardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to delete stack")
//                }
//            }
//        }
//    }
//
//    fun createCard(stackId: Long, title: String) {
//        viewModelScope.launch {
//            try {
//                val stack = _uiState.value.stacks.find { it.id == stackId }
//                val maxOrder = stack?.cards?.maxOfOrNull { it.order } ?: 0
//                repository.createCard(boardId, stackId, title, maxOrder + 1)
//                loadBoardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to create card")
//                }
//            }
//        }
//    }
//
//    fun moveCard(card: Card, targetStackId: Long) {
//        viewModelScope.launch {
//            try {
//                repository.moveCard(boardId, card.stackId, card.id, targetStackId, card.order)
//                loadBoardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to move card")
//                }
//            }
//        }
//    }
//
//    fun archiveCard(card: Card) {
//        viewModelScope.launch {
//            try {
//                repository.archiveCard(boardId, card.stackId, card.id)
//                loadBoardDetails()
//            } catch (e: Exception) {
//                _uiState.update {
//                    it.copy(error = e.message ?: "Failed to archive card")
//                }
//            }
//        }
//    }
//
//    fun applyFilter(labels: Set<Long>, users: Set<String>) {
//        _uiState.update {
//            it.copy(
//                selectedLabels = labels,
//                selectedUsers = users
//            )
//        }
//
//        // Apply filtering logic
//        viewModelScope.launch {
//            val allStacks = repository.getStacks(boardId)
//            val filteredStacks = if (labels.isEmpty() && users.isEmpty()) {
//                allStacks
//            } else {
//                allStacks.map { stack ->
//                    stack.copy(
//                        cards = stack.cards.filter { card ->
//                            val matchesLabel = labels.isEmpty() ||
//                                card.labels?.any { it.id in labels } == true
//                            val matchesUser = users.isEmpty() ||
//                                card.assignedUsers?.any { it.participant.uid in users } == true
//                            matchesLabel && matchesUser
//                        }
//                    )
//                }
//            }
//
//            _uiState.update {
//                it.copy(stacks = filteredStacks.sortedBy { stack -> stack.order })
//            }
//        }
//    }
//}
