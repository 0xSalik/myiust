import SwiftUI
import PortalKit

/// The guaranteed sign-in fallback. The human signs in on the real portal in a
/// WKWebView; Portico only imports the resulting cookies after the portal sets
/// an authentication cookie. Password entry never passes through app code.
struct WebSignInView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    @State private var cookies: [StoredCookie] = []
    @State private var currentURL: URL?
    @State private var completed = false
    @State private var isLoading = true
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            ZStack {
                PortalWebView(
                    url: model.portalLoginURL,
                    cookies: [],
                    onNavigation: handleNavigation,
                    onCookies: handleCookies,
                    onLoadingChanged: { isLoading = $0 }
                )
                .ignoresSafeArea(edges: .bottom)

                if isLoading && !completed {
                    ProgressView("Loading the official portal…")
                        .padding()
                        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                        .padding()
                        .accessibilityLabel("Loading the official portal")
                }

                if completed {
                    ProgressView("Using your portal session…")
                        .padding()
                        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                        .padding()
                }
            }
            .navigationTitle("Portal sign in")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
            .safeAreaInset(edge: .bottom) {
                Text("This is the official portal page. Portico never sees, fills, or submits your password or forms.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(10)
                    .frame(maxWidth: .infinity)
                    .background(.regularMaterial)
            }
            .alert(
                "Couldn't use that session",
                isPresented: Binding(
                    get: { errorMessage != nil },
                    set: { if !$0 { errorMessage = nil } }
                )
            ) {
                Button("OK", role: .cancel) { errorMessage = nil }
            } message: {
                Text(errorMessage ?? "")
            }
        }
        .interactiveDismissDisabled(completed)
    }

    private func handleNavigation(_ url: URL) {
        currentURL = url
        completeIfPossible()
    }

    private func handleCookies(_ newCookies: [StoredCookie]) {
        cookies = newCookies
        completeIfPossible()
    }

    private func completeIfPossible() {
        guard !completed, errorMessage == nil, let currentURL else { return }
        let path = currentURL.path.lowercased()
        guard !path.contains("account/login"),
              !path.contains("account/register"),
              !path.contains("account/forgot") else { return }
        guard CookieJar(cookies: cookies).hasAuthCookie else { return }

        completed = true
        let importedCookies = cookies
        Task {
            let success = await model.signInWithWebCookies(importedCookies)
            if success {
                dismiss()
            } else {
                completed = false
                errorMessage = model.loginError ?? "The portal session could not be used by Portico. Try again."
            }
        }
    }
}
