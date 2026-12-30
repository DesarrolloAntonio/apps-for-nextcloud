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

    func getTripbookViewModel() -> TripbookViewModel {
        helper.getTripbookViewModel()
    }

    func getTasksViewModel() -> TasksViewModel {
        helper.getTasksViewModel()
    }

    func getTaskListsViewModel() -> TaskListsViewModel {
        helper.getTaskListsViewModel()
    }
}
