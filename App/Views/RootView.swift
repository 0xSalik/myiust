import SwiftUI

struct RootView: View {
    @State private var model = AppModel()

    var body: some View {
        @Bindable var model = model

        Group {
            switch model.phase {
            case .starting:
                LaunchView()
            case .signedOut:
                LoginView()
            case .signedIn:
                MainView()
            }
        }
        .environment(model)
        .task { await model.start() }
        .alert(item: $model.message) { message in
            Alert(
                title: Text(message.title),
                message: Text(message.message),
                dismissButton: .default(Text("OK"))
            )
        }
    }
}

struct LaunchView: View {
    var body: some View {
        VStack(spacing: 20) {
            Image(systemName: "graduationcap.fill")
                .font(.system(size: 56))
                .foregroundStyle(.tint)
                .accessibilityHidden(true)
            Text("Portico")
                .font(.largeTitle.bold())
            ProgressView("Opening your portal session…")
                .font(.callout)
                .foregroundStyle(.secondary)
            Text("An unofficial client for the IUST student portal.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal)
        }
        .padding()
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(.systemGroupedBackground))
    }
}

#Preview {
    LaunchView()
}
