import SwiftUI
import PortalKit

struct MainView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    var body: some View {
        @Bindable var model = model

        Group {
            if horizontalSizeClass == .regular {
                splitView
            } else {
                TabView(selection: $model.selectedTab) {
                    NavigationStack { HomeView() }
                        .tabItem { Label(AppTab.home.title, systemImage: AppTab.home.systemImage) }
                        .tag(AppTab.home)

                    NavigationStack { AttendanceView() }
                        .tabItem { Label(AppTab.attendance.title, systemImage: AppTab.attendance.systemImage) }
                        .tag(AppTab.attendance)

                    NavigationStack { ResultsView() }
                        .tabItem { Label(AppTab.results.title, systemImage: AppTab.results.systemImage) }
                        .tag(AppTab.results)

                    NavigationStack { ServicesView() }
                        .tabItem { Label(AppTab.services.title, systemImage: AppTab.services.systemImage) }
                        .tag(AppTab.services)

                    NavigationStack { ProfileView() }
                        .tabItem { Label(AppTab.profile.title, systemImage: AppTab.profile.systemImage) }
                        .tag(AppTab.profile)
                }
            }
        }
        .sheet(isPresented: captchaSheetBinding) {
            captchaSheet
        }
    }

    private var splitView: some View {
        @Bindable var model = model
        let selection = Binding<AppTab?>(
            get: { model.selectedTab },
            set: { newValue in
                if let newValue { model.selectedTab = newValue }
            }
        )

        return NavigationSplitView {
            List(selection: selection) {
                Section {
                    ForEach(AppTab.allCases) { tab in
                        Label(tab.title, systemImage: tab.systemImage)
                            .tag(tab)
                    }
                } header: {
                    Text("Campus")
                }
            }
            .navigationTitle("Campus")
            .listStyle(.sidebar)
        } detail: {
            NavigationStack {
                destination(for: model.selectedTab)
            }
        }
        .navigationSplitViewStyle(.balanced)
    }

    @ViewBuilder
    private func destination(for tab: AppTab) -> some View {
        switch tab {
        case .home:
            HomeView()
        case .attendance:
            AttendanceView()
        case .results:
            ResultsView()
        case .services:
            ServicesView()
        case .profile:
            ProfileView()
        }
    }

    private var captchaSheetBinding: Binding<Bool> {
        Binding(
            get: { model.captchaSheetPresented },
            set: { newValue in
                if !newValue { model.cancelCaptcha() }
            }
        )
    }

    @ViewBuilder
    private var captchaSheet: some View {
        if let challenge = model.captchaChallenge {
            CaptchaEntryView(
                challenge: challenge,
                isDemo: model.isDemo,
                isSubmitting: model.isSubmittingCaptcha,
                errorMessage: model.captchaError,
                onSubmit: { code in await model.submitCaptcha(code: code) },
                onRefresh: { await model.refreshCaptcha() },
                onCancel: { model.cancelCaptcha() }
            )
            .id(challenge.id)
        } else {
            NavigationStack {
                ContentUnavailableView(
                    "Waiting for the portal code",
                    systemImage: "hourglass",
                    description: Text("Campus is requesting a fresh image from the portal.")
                )
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Cancel") { model.cancelCaptcha() }
                    }
                }
            }
        }
    }
}
