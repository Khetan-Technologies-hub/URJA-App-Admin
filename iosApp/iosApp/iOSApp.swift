import SwiftUI
import GoogleSignIn
import Shared

@main
struct iOSApp: App {
    /// Built once per launch so the signed-in session is shared by every view.
    private let services = AppSettings.makeServices()

    var body: some Scene {
        WindowGroup {
            ContentView(services: services)
                .onOpenURL { url in
                    // Completes the Google sign-in redirect (URL scheme from GOOGLE_REVERSED_CLIENT_ID).
                    GIDSignIn.sharedInstance.handle(url)
                }
        }
    }
}
