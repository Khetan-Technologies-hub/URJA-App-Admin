import UIKit
import SwiftUI
import Shared

// Bridge: MainViewController uses Compose via ComposeUIViewController

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        // Import the shared Compose composition
        MainViewControllerKt.MainViewController()
    }
    
    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

/** Main SwiftUI view using architecture v2 patterns. */
struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea()
            .onAppear {
                // Initialize shared logic on appear
                print("URJAAdmin iOS App started with KMP Architecture v2")
            }
    }
}