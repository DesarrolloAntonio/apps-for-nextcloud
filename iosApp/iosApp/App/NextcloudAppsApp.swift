import SwiftUI
import ComposeApp

@main
struct NextcloudAppsApp: App {

    init() {
        // Initialize Koin when app starts
        MainViewControllerKt.doInitKoin()
    }

    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}
