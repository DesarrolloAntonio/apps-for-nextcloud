//package com.desarrollodroide.nextcloudapps.deck.viewmodel
//
//import androidx.lifecycle.ViewModel
//import androidx.lifecycle.viewModelScope
//import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
//import com.desarrollodroide.nextcloudapps.domain.usecase.deck.CreateBoardUseCase
//import com.desarrollodroide.nextcloudapps.domain.usecase.deck.GetBoardsUseCase
//import com.desarrollodroide.nextcloudapps.model.deck.Board
//import kotlinx.coroutines.flow.*
//import kotlinx.coroutines.launch
//
//data class DeckBoardsUiState(
//    val boards: List<Board> = emptyList(),
//    val isLoading: Boolean = false,
//    val error: String? = null,
//    val isCreatingBoard: Boolean = false
//)
//
//class DeckBoardsViewModel(
//    private val authRepository: AuthRepository,
//    private val getBoardsUseCase: GetBoardsUseCase,
//    private val createBoardUseCase: CreateBoardUseCase
//) : ViewModel() {
//
//    private val _uiState = MutableStateFlow(DeckBoardsUiState())
//    val uiState: StateFlow<DeckBoardsUiState> = _uiState.asStateFlow()
//
//    init {
//        loadBoards()
//        observeBoards()
//    }
//
//    private fun loadBoards() {
//        viewModelScope.launch {
//            _uiState.update { it.copy(isLoading = true, error = null) }
//
//            authRepository.getActiveAccount()?.let { account ->
//                getBoardsUseCase(account, details = true)
//                    .onSuccess { boards ->
//                        _uiState.update {
//                            it.copy(
//                                boards = boards,
//                                isLoading = false,
//                                error = null
//                            )
//                        }
//                    }
//                    .onFailure { exception ->
//                        _uiState.update {
//                            it.copy(
//                                isLoading = false,
//                                error = exception.message
//                            )
//                        }
//                    }
//            } ?: run {
//                _uiState.update {
//                    it.copy(
//                        isLoading = false,
//                        error = "No active account found"
//                    )
//                }
//            }
//        }
//    }
//
//    private fun observeBoards() {
//        viewModelScope.launch {
//            authRepository.getActiveAccount()?.let { account ->
//                getBoardsUseCase.observeBoards(account)
//                    .catch { exception ->
//                        _uiState.update {
//                            it.copy(error = exception.message)
//                        }
//                    }
//                    .collect { boards ->
//                        _uiState.update {
//                            it.copy(boards = boards)
//                        }
//                    }
//            }
//        }
//    }
//
//    fun createBoard(title: String, color: String) {
//        viewModelScope.launch {
//            _uiState.update { it.copy(isCreatingBoard = true, error = null) }
//
//            authRepository.getActiveAccount()?.let { account ->
//                createBoardUseCase(account, title, color)
//                    .onSuccess { board ->
//                        _uiState.update { currentState ->
//                            currentState.copy(
//                                boards = currentState.boards + board,
//                                isCreatingBoard = false,
//                                error = null
//                            )
//                        }
//                    }
//                    .onFailure { exception ->
//                        _uiState.update {
//                            it.copy(
//                                isCreatingBoard = false,
//                                error = exception.message
//                            )
//                        }
//                    }
//            } ?: run {
//                _uiState.update {
//                    it.copy(
//                        isCreatingBoard = false,
//                        error = "No active account found"
//                    )
//                }
//            }
//        }
//    }
//
//    fun refresh() {
//        loadBoards()
//    }
//
//    fun clearError() {
//        _uiState.update { it.copy(error = null) }
//    }
//}
