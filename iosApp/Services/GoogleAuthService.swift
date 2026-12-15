import Foundation
import AuthenticationServices
import UIKit

/// Handles Google OAuth sign-in when `APIClient.shared.googleIOSClientId` is configured.
@MainActor
final class GoogleAuthService: NSObject, ASWebAuthenticationPresentationContextProviding {
    static let shared = GoogleAuthService()

    var isConfigured: Bool {
        !APIClient.shared.googleIOSClientId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    func signIn() async throws -> String {
        let clientId = APIClient.shared.googleIOSClientId
        guard !clientId.isEmpty else {
            throw APIError(code: 400, message: "Google Sign-In is not configured")
        }
        let redirect = "soundly://auth/google"
        let nonce = UUID().uuidString
        let urlString = "https://accounts.google.com/o/oauth2/v2/auth?client_id=\(clientId)&redirect_uri=\(redirect)&response_type=id_token&scope=openid%20email%20profile&nonce=\(nonce)"
        guard let authURL = URL(string: urlString) else {
            throw APIError(code: 400, message: "Invalid Google auth URL")
        }

        return try await withCheckedThrowingContinuation { continuation in
            let session = ASWebAuthenticationSession(url: authURL, callbackURLScheme: "soundly") { callbackURL, error in
                if let error {
                    continuation.resume(throwing: error)
                    return
                }
                guard let url = callbackURL,
                      let fragment = url.fragment else {
                    continuation.resume(throwing: APIError(code: 401, message: "No ID token returned"))
                    return
                }
                let params = fragment.split(separator: "&").reduce(into: [String: String]()) { acc, pair in
                    let parts = pair.split(separator: "=", maxSplits: 1)
                    if parts.count == 2 { acc[String(parts[0])] = String(parts[1]) }
                }
                if let idToken = params["id_token"], !idToken.isEmpty {
                    continuation.resume(returning: idToken)
                } else {
                    continuation.resume(throwing: APIError(code: 401, message: "Missing id_token"))
                }
            }
            session.presentationContextProvider = self
            session.prefersEphemeralWebBrowserSession = false
            session.start()
        }
    }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap { $0.windows }
            .first { $0.isKeyWindow } ?? ASPresentationAnchor()
    }
}
