package com.desarrollodroide.nextcloudapps.feature.bookmarks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.*
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Test ViewModel para verificar que los use cases están operativos
 */
class TestBookmarksViewModel(
    private val getBookmarksUseCase: GetBookmarksUseCase,
    private val manageBookmarksUseCase: ManageBookmarksUseCase,
    private val manageFoldersUseCase: ManageFoldersUseCase,
    private val manageTagsUseCase: ManageTagsUseCase
) : ViewModel() {
    
    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading
    
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    
    fun loadBookmarks(account: NextcloudAccount) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            
            // Test: Obtener bookmarks
            getBookmarksUseCase(
                account = account,
                folder = -1,
                limit = 50
            ).fold(
                onSuccess = { bookmarksList ->
                    _bookmarks.value = bookmarksList
                },
                onFailure = { exception ->
                    _error.value = exception.message
                }
            )
            
            _isLoading.value = false
        }
    }
    
    fun createBookmark(
        account: NextcloudAccount,
        url: String,
        title: String
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            
            // Test: Crear bookmark
            manageBookmarksUseCase.createBookmark(
                account = account,
                url = url,
                title = title,
                tags = listOf("test")
            ).fold(
                onSuccess = { newBookmark ->
                    // Recargar lista
                    loadBookmarks(account)
                },
                onFailure = { exception ->
                    _error.value = exception.message
                }
            )
            
            _isLoading.value = false
        }
    }
    
    fun searchBookmarks(
        account: NextcloudAccount,
        query: String
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            
            // Test: Buscar bookmarks
            getBookmarksUseCase.searchBookmarks(
                account = account,
                query = query
            ).fold(
                onSuccess = { searchResults ->
                    _bookmarks.value = searchResults
                },
                onFailure = { exception ->
                    _error.value = exception.message
                }
            )
            
            _isLoading.value = false
        }
    }
    
    fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            
            // Test: Eliminar bookmark
            manageBookmarksUseCase.deleteBookmark(
                account = account,
                bookmarkId = bookmarkId
            ).fold(
                onSuccess = {
                    // Recargar lista
                    loadBookmarks(account)
                },
                onFailure = { exception ->
                    _error.value = exception.message
                }
            )
            
            _isLoading.value = false
        }
    }
    
    fun testAllOperations(account: NextcloudAccount) {
        viewModelScope.launch {
            println("🧪 Testing Bookmarks Use Cases...")
            
            // Test 1: Get all bookmarks
            println("📚 Test 1: Getting bookmarks...")
            getBookmarksUseCase(account).fold(
                onSuccess = { println("✅ Got ${it.size} bookmarks") },
                onFailure = { println("❌ Failed: ${it.message}") }
            )
            
            // Test 2: Get folders
            println("📁 Test 2: Getting folders...")
            manageFoldersUseCase.getFolderHierarchy(account).fold(
                onSuccess = { println("✅ Got ${it.size} folders") },
                onFailure = { println("❌ Failed: ${it.message}") }
            )
            
            // Test 3: Get tags
            println("🏷️ Test 3: Getting tags...")
            manageTagsUseCase.getTags(account).fold(
                onSuccess = { println("✅ Got ${it.size} tags") },
                onFailure = { println("❌ Failed: ${it.message}") }
            )
            
            // Test 4: Create a test bookmark
            println("➕ Test 4: Creating test bookmark...")
            manageBookmarksUseCase.createBookmark(
                account = account,
                url = "https://test.example.com",
                title = "Test Bookmark",
                description = "Created from TestBookmarksViewModel",
                tags = listOf("test", "automated")
            ).fold(
                onSuccess = { println("✅ Created bookmark with ID: ${it.id}") },
                onFailure = { println("❌ Failed: ${it.message}") }
            )
            
            println("🎉 Testing completed!")
        }
    }
}
