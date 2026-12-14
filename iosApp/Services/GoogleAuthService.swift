import Foundation
import AuthenticationServices
import UIKit

final class GoogleAuthService: NSObject, ASWebAuthenticationPresentationContextProviding {
    private var session: ASWebAuthenticationSession?

    func signIn(inviteCode: String? = nil, completion: @escaping (String?) -> Void) {
        var comps = URLComponents(string: "\(APIClient.shared.baseURL)/api/auth/google/start")!
        if let code = inviteCode?.trimmingCharacters(in: .whitespacesAndNewlines), !code.isEmpty {
            comps.queryItems = [URLQueryItem(name: "invite", value: code.uppercased())]
        }
        guard let url = comps.url else { completion(nil); return }
        let auth = ASWebAuthenticationSession(url: url, callbackURLScheme: "soundly") { callbackURL, _ in
            let token = callbackURL.flatMap { URLComponents(url: $0, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "token" })?.value }
            completion(token)
        }
        auth.presentationContextProvider = self
        auth.prefersEphemeralWebBrowserSession = false
        session = auth
        auth.start()
    }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap { $0.windows }
            .first { $0.isKeyWindow } ?? ASPresentationAnchor()
    }
}
