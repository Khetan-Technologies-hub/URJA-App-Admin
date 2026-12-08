import Foundation
import Shared

/// Firebase and Google settings, set in the uncommitted `Configuration/Secrets.xcconfig` and
/// surfaced through Info.plist. Missing values make sign-in report "not configured".
enum AppSettings {
    static func value(_ key: String) -> String? {
        guard let raw = Bundle.main.object(forInfoDictionaryKey: key) as? String else { return nil }
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty || trimmed.hasPrefix("$(") ? nil : trimmed
    }

    static func makeServices() -> AdminServices {
        let config = FirebaseFunctionsConfig.companion.fromSettings(
            projectId: value("URJAFirebaseProjectId"),
            region: value("URJAFunctionsRegion"),
            apiKey: value("URJAFirebaseApiKey"),
            emulatorBaseUrl: value("URJAFunctionsEmulatorUrl"),
            authEmulatorUrl: value("URJAAuthEmulatorUrl")
        )
        return AdminServices(
            config: config,
            google: BridgedGoogleIdTokenSource(bridge: GoogleSignInBridge()),
            store: KeychainTokenStore()
        )
    }
}
