import SwiftUI
import PortalKit

struct PortalServiceSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    let item: ServiceItem

    @State private var cookies: [StoredCookie]?
    @State private var isLoadingCookies = true
    @State private var isOnLoginPage = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if isDestructive {
                    Label(
                        "This official page can change or cancel a service. Portico does not fill or submit it. Check every choice before acting.",
                        systemImage: "exclamationmark.triangle.fill"
                    )
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(12)
                    .background(.regularMaterial)
                    .accessibilityElement(children: .combine)
                }

                content
            }
            .navigationTitle(item.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
            .safeAreaInset(edge: .bottom) {
                if livePortalEnabled {
                    Text("Official portal page. Portico does not fill or submit forms for you.")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity)
                        .padding(8)
                        .background(.regularMaterial)
                }
            }
        }
        .task {
            await loadCookies()
        }
    }

    @ViewBuilder
    private var content: some View {
        #if DEBUG
        if model.isDemo {
            ContentUnavailableView {
                Label("Portal forms are disabled in demo mode", systemImage: "safari")
            } description: {
                Text("Demo mode uses fictional data. Leave demo mode to open the official portal page. Portico will still never submit a form for you.")
            }
        } else {
            portalContent
        }
        #else
        portalContent
        #endif
    }

    @ViewBuilder
    private var portalContent: some View {
        if let url, let cookies {
            ZStack(alignment: .top) {
                PortalWebView(
                    url: url,
                    cookies: cookies,
                    onNavigation: { current in
                        isOnLoginPage = current.path.lowercased().contains("account/login")
                    },
                    onCookies: { currentCookies in
                        guard CookieJar(cookies: currentCookies).hasAuthCookie else { return }
                        Task { await model.adoptWebCookies(currentCookies) }
                    }
                )
                if isOnLoginPage {
                    Label("The portal is asking you to sign in again. You can do that below.", systemImage: "person.badge.key")
                        .font(.footnote)
                        .padding(10)
                        .background(.regularMaterial)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                        .padding()
                }
            }
        } else if isLoadingCookies {
            ProgressView("Opening the official portal page…")
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if url == nil {
            ContentUnavailableView(
                "Portal page unavailable",
                systemImage: "safari",
                description: Text("The portal route is not valid.")
            )
        } else {
            ContentUnavailableView(
                "Portal page unavailable",
                systemImage: "safari",
                description: Text("Portico could not prepare the portal session.")
            )
        }
    }

    private var url: URL? {
        if let absolute = URL(string: item.resolvedRoute), absolute.scheme != nil {
            return absolute
        }
        return URL(string: item.resolvedRoute, relativeTo: PortalSession.portalBaseURL)?.absoluteURL
    }

    private var isDestructive: Bool {
        "\(item.title) \(item.route)".lowercased().contains("cancel")
    }

    private var livePortalEnabled: Bool {
        #if DEBUG
        !model.isDemo
        #else
        true
        #endif
    }

    private func loadCookies() async {
        guard livePortalEnabled else {
            cookies = []
            isLoadingCookies = false
            return
        }
        cookies = await model.portalCookies()
        isLoadingCookies = false
    }
}

#Preview {
    PortalServiceSheet(
        item: ServiceItem(
            title: "View Lecture Plan",
            route: "/Services/ls-view-lecture-plan",
            group: "Registration",
            kind: .webForm,
            systemImage: "book"
        )
    )
    .environment(AppModel.previewModel())
}
