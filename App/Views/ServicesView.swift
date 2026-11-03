import SwiftUI
import PortalKit

enum ServiceDestination: Hashable {
    case awards
    case coursesForExam
    case registration
    case fees
}

struct ServicesView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openURL) private var openURL

    @State private var search = ""
    @State private var selectedWebService: ServiceItem?
    @State private var pendingPortalService: ServiceItem?

    var body: some View {
        List {
            ForEach(sections, id: \.0) { group, items in
                Section(group) {
                    ForEach(items) { item in
                        row(for: item)
                    }
                }
            }

            Section {
                Text("Portal forms open the official page only after your confirmation. Portico never fills or submits a write form automatically. Destructive services show an extra warning.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Services")
        .searchable(text: $search, prompt: "Search services")
        .navigationDestination(for: ServiceDestination.self) { destination in
            switch destination {
            case .awards:
                AwardsView()
            case .coursesForExam:
                CoursesForExamView()
            case .registration:
                RegistrationDetailView()
            case .fees:
                FeesView()
            }
        }
        .sheet(item: $selectedWebService) { item in
            PortalServiceSheet(item: item)
        }
        .alert(
            Text("Open \(pendingPortalService?.title ?? "portal page")?"),
            isPresented: Binding(
                get: { pendingPortalService != nil },
                set: { if !$0 { pendingPortalService = nil } }
            ),
            presenting: pendingPortalService
        ) { item in
            Button(
                "Open official portal page",
                role: isDestructive(item) ? .destructive : nil
            ) {
                selectedWebService = item
                pendingPortalService = nil
            }
            Button("Cancel", role: .cancel) {
                pendingPortalService = nil
            }
        } message: { item in
            Text(portalMessage(for: item))
        }
    }

    @ViewBuilder
    private func row(for item: ServiceItem) -> some View {
        if let destination = nativeDestination(for: item) {
            NavigationLink(value: destination) {
                ServiceLabel(item: item, isDestructive: isDestructive(item))
            }
        } else if item.kind == .attendance {
            Button {
                model.selectedTab = .attendance
            } label: {
                ServiceLabel(item: item, isDestructive: false, showsDisclosure: true)
            }
        } else if item.kind == .results {
            Button {
                model.selectedTab = .results
            } label: {
                ServiceLabel(item: item, isDestructive: false, showsDisclosure: true)
            }
        } else if item.kind == .profile {
            Button {
                model.selectedTab = .profile
            } label: {
                ServiceLabel(item: item, isDestructive: false, showsDisclosure: true)
            }
        } else if item.kind == .external {
            Button {
                if let url = URL(string: item.route) {
                    openURL(url)
                }
            } label: {
                ServiceLabel(item: item, isDestructive: false, showsDisclosure: true)
            }
        } else {
            Button {
                pendingPortalService = item
            } label: {
                ServiceLabel(item: item, isDestructive: isDestructive(item), showsDisclosure: true)
            }
        }
    }

    private func nativeDestination(for item: ServiceItem) -> ServiceDestination? {
        switch item.route {
        case "/Services/Awards":
            return .awards
        case "/Services/CoursesForExam":
            return .coursesForExam
        case "/Services/RegistrationDetails":
            return .registration
        case "/Services/AccountDetails", "/Services/PaymentReceipt":
            return .fees
        default:
            return nil
        }
    }

    private func isDestructive(_ item: ServiceItem) -> Bool {
        let text = "\(item.title) \(item.route)".lowercased()
        return text.contains("cancel")
    }

    private func portalMessage(for item: ServiceItem) -> String {
        if item.title.localizedCaseInsensitiveContains("bus") {
            return "This opens the official Cancel Bus page. It has no portal-side confirmation dialog. Portico will not click or submit anything, but the next action you take on the portal page is real. Continue only if you intend to cancel your bus service."
        }
        if isDestructive(item) {
            return "This page can change or cancel a service immediately. Portico will only open the official page; it never fills or submits the form for you. Check every choice before acting."
        }
        return "This opens the official \(item.title) page. Portico does not fill or submit the form for you. Continue only if you intend to make a change on the portal."
    }

    private var sections: [(String, [ServiceItem])] {
        let query = search.trimmingCharacters(in: .whitespacesAndNewlines)
        return ServiceCatalog.grouped().compactMap { group, items in
            let filtered = items.filter { item in
                guard !query.isEmpty else { return true }
                return item.title.localizedCaseInsensitiveContains(query)
                    || item.route.localizedCaseInsensitiveContains(query)
                    || item.group.localizedCaseInsensitiveContains(query)
                    || (item.subtitle?.localizedCaseInsensitiveContains(query) ?? false)
            }
            return filtered.isEmpty ? nil : (group, filtered)
        }
    }
}

struct ServiceLabel: View {
    let item: ServiceItem
    let isDestructive: Bool
    var showsDisclosure = false

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            Image(systemName: item.systemImage)
                .frame(width: 28)
                .foregroundStyle(.tint)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 3) {
                Text(item.title)
                    .foregroundStyle(.primary)
                if let subtitle = item.subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                if isDestructive {
                    Label("Can change or cancel a service", systemImage: "exclamationmark.triangle.fill")
                        .font(.caption2)
                        .foregroundStyle(.red)
                }
            }
            Spacer(minLength: 8)
            if showsDisclosure {
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
        }
        .padding(.vertical, 2)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel(
            "\(item.title)"
            + (isDestructive ? ", can change or cancel a service" : "")
        )
    }
}

#Preview {
    NavigationStack {
        ServicesView()
            .environment(AppModel.previewModel())
    }
}
