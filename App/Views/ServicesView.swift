import SwiftUI
import PortalKit

enum ServiceDestination: Hashable {
    case awards
    case coursesForExam
    case registration
    case fees
    case service(ServiceItem)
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
                Text("Every service is shown natively. Portico sends a form to the portal only after you confirm it, and destructive services always open the official page with a warning.")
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
            case .service(let item):
                ServiceDetailView(item: item)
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
        switch item.behavior {
        case .nativePage, .nativeForm:
            NavigationLink(value: ServiceDestination.service(item)) {
                ServiceLabel(item: item, isDestructive: false)
            }
        case .external:
            Button {
                if let url = URL(string: item.route) {
                    openURL(url)
                }
            } label: {
                ServiceLabel(item: item, isDestructive: false, showsDisclosure: true)
            }
        case .webPage:
            Button {
                pendingPortalService = item
            } label: {
                ServiceLabel(item: item, isDestructive: isDestructive(item), showsDisclosure: true)
            }
        case .dedicated:
            if let destination = dedicatedDestination(for: item) {
                NavigationLink(value: destination) {
                    ServiceLabel(item: item, isDestructive: false)
                }
            } else {
                Button {
                    openDedicatedTab(for: item)
                } label: {
                    ServiceLabel(item: item, isDestructive: false, showsDisclosure: true)
                }
            }
        }
    }

    private func dedicatedDestination(for item: ServiceItem) -> ServiceDestination? {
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

    private func openDedicatedTab(for item: ServiceItem) {
        switch item.kind {
        case .attendance:
            model.selectedTab = .attendance
        case .results:
            model.selectedTab = .results
        case .profile:
            model.selectedTab = .profile
        case .fees:
            model.selectedTab = .profile
        case .external, .webForm, .fallback:
            break
        }
    }

    private func isDestructive(_ item: ServiceItem) -> Bool {
        if item.isDestructive { return true }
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
        let items = model.dashboard?.services ?? ServiceCatalog.all
        let filtered = items.filter { item in
            guard !query.isEmpty else { return true }
            return item.title.localizedCaseInsensitiveContains(query)
                || item.route.localizedCaseInsensitiveContains(query)
                || item.group.localizedCaseInsensitiveContains(query)
                || (item.subtitle?.localizedCaseInsensitiveContains(query) ?? false)
        }
        // The portal's own groups come first, then anything the portal adds.
        var order = ServiceCatalog.groups
        for item in filtered where !order.contains(item.group) {
            order.append(item.group)
        }
        return order.compactMap { group in
            let groupItems = filtered.filter { $0.group == group }
            return groupItems.isEmpty ? nil : (group, groupItems)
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
                if let note = item.note, !note.isEmpty {
                    Text(note)
                        .font(.caption2)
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
