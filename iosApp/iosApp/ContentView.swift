// LEGACY: This file is kept for Compose UI support (optional)
// The main app now uses SwiftUI native views (App/NextcloudAppsApp.swift)
//
// To revert to Compose UI:
// 1. Uncomment the code below
// 2. In iOSApp.swift, change to use ContentView() instead of RootView()

/*
import UIKit
import SwiftUI
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea()
    }
}
*/



