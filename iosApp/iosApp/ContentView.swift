import SwiftUI
import Shared

struct ComposeView: UIViewControllerRepresentable {
    let services: AdminServices

    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController(services: services)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

struct ContentView: View {
    let services: AdminServices

    var body: some View {
        ComposeView(services: services)
            .ignoresSafeArea()
    }
}
