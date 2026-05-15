import Foundation
import ComposeApp

/// Singleton helper to access Koin dependencies from Swift
final class KoinHelper {
    static let shared = KoinHelper()

    private let helper: KoinIOSHelper

    private init() {
        self.helper = KoinIOSHelperKt.koinHelper
    }

    // MARK: - ViewModels

    func getLoginViewModel() -> LoginViewModel {
        helper.getLoginViewModel()
    }

    func getBoardsListViewModel() -> BoardsListViewModel {
        helper.getBoardsListViewModel()
    }

    func getBoardContentViewModel() -> BoardContentViewModel {
        helper.getBoardContentViewModel()
    }

    func getUpcomingCardsViewModel() -> UpcomingCardsViewModel {
        helper.getUpcomingCardsViewModel()
    }

    func getBookmarksViewModel() -> BookmarksViewModel {
        helper.getBookmarksViewModel()
    }

    func getNewsViewModel() -> NewsNewsViewModel {
        helper.getNewsViewModel()
    }

    func getNotesViewModel() -> NotesViewModel {
        helper.getNotesViewModel()
    }

    // MARK: - Auth (using Any to avoid export issues)

    /// Get auth repository - returns as Any since type isn't exported
    func getAuthRepository() -> Any {
        helper.getAuthRepository()
    }

    /// Get session use case - returns as Any since type isn't exported
    func getSessionUseCase() -> Any {
        helper.getSessionUseCase()
    }
}
