import Foundation
import UIKit
import GoogleSignIn
import Shared

/// Swift side of the Kotlin `IosGoogleSignInBridge`: runs the GoogleSignIn SDK and reports a
/// typed `SignInError` back to the shared auth core, which exchanges the token with Firebase.
final class GoogleSignInBridge: NSObject, IosGoogleSignInBridge {
    func signIn(callback: IosGoogleSignInCallback) {
        DispatchQueue.main.async {
            guard let clientID = AppSettings.value("GIDClientID") else {
                callback.onFailure(error: .notConfigured)
                return
            }
            guard let presenter = Self.presentingViewController() else {
                callback.onFailure(error: .failed)
                return
            }
            GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
            GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { result, error in
                if let error {
                    callback.onFailure(error: Self.reason(for: error as NSError))
                    return
                }
                guard let idToken = result?.user.idToken?.tokenString else {
                    callback.onFailure(error: .failed)
                    return
                }
                callback.onSuccess(idToken: idToken, accessToken: result?.user.accessToken.tokenString)
            }
        }
    }

    func signOut() {
        DispatchQueue.main.async { GIDSignIn.sharedInstance.signOut() }
    }

    private static func reason(for error: NSError) -> SignInError {
        if error.domain == kGIDSignInErrorDomain && error.code == GIDSignInError.canceled.rawValue {
            return .cancelled
        }
        if error.domain == NSURLErrorDomain {
            return .offline
        }
        if let underlying = error.userInfo[NSUnderlyingErrorKey] as? NSError {
            return reason(for: underlying)
        }
        return .failed
    }

    private static func presentingViewController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }
}
