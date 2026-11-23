import SwiftUI
import PortalKit

/// A portal service rendered natively.
///
/// Read-only services show the portal's own values and grids. Form services
/// render the portal's real controls, and every submission goes through an
/// explicit confirmation first. Services marked destructive keep the official
/// page and are never rendered here.
struct ServiceDetailView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openURL) private var openURL

    let item: ServiceItem

    @State private var pendingAction: PortalAction?
    @State private var showPortalPage = false
    @State private var captchaFocused = false

    private var state: ServicePageState {
        model.serviceState(for: item.route)
    }

    var body: some View {
        List {
            if let error = state.error {
                Section {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .foregroundStyle(.red)
                    Button("Try again") {
                        Task { await model.loadServicePage(item, force: true) }
                    }
                }
            }

            if let notice = state.resultNotice {
                Section {
                    Label(notice, systemImage: "checkmark.circle.fill")
                        .foregroundStyle(.green)
                }
            }

            if let page = state.page {
                if !page.notices.isEmpty {
                    Section("Portal message") {
                        ForEach(page.notices, id: \.self) { notice in
                            Text(notice)
                                .font(.footnote)
                        }
                    }
                }

                if !page.content.isEmpty {
                    Section("Information") {
                        ForEach(Array(page.content.enumerated()), id: \.offset) { _, block in
                            Text(block)
                                .font(.callout)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }

                if !page.links.isEmpty {
                    Section(page.isLinkMenu ? "Open" : "Links") {
                        ForEach(page.links) { link in
                            linkRow(link)
                        }
                    }
                }

                if !page.fields.isEmpty {
                    Section("Details") {
                        ForEach(page.fields) { field in
                            LabeledContent(field.label, value: field.value)
                        }
                    }
                }

                if page.hasCaptcha, let imageURL = page.captchaImageURL {
                    Section {
                        PortalCaptchaImage(urlString: imageURL, route: item.route)
                    } header: {
                        Text("Portal code")
                    } footer: {
                        Text("Type the characters you see. Portico never reads or solves the image for you.")
                    }
                }

                if !controls.isEmpty {
                    Section {
                        ForEach(controls) { control in
                            controlRow(control)
                        }
                    } header: {
                        Text(item.behavior == .nativeForm ? "Form" : "Options")
                    } footer: {
                        if item.behavior == .nativeForm {
                            Text("These are the portal's own fields. Nothing is sent until you confirm a submission.")
                        } else {
                            Text("Changing an option and pressing the portal's button refreshes this page.")
                        }
                    }
                }

                if !page.tables.isEmpty {
                    Section("Portal tables") {
                        ForEach(page.tables) { table in
                            VStack(alignment: .leading, spacing: 8) {
                                if let caption = table.caption, !caption.isEmpty {
                                    Text(caption)
                                        .font(.subheadline.weight(.semibold))
                                }
                                PortalTableGrid(table: table)
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }

                if !page.actions.isEmpty, !page.hasFileUpload {
                    Section {
                        ForEach(page.actions) { action in
                            Button {
                                pendingAction = action
                            } label: {
                                HStack {
                                    if state.isSubmitting {
                                        ProgressView().controlSize(.small)
                                    }
                                    Text(action.label)
                                }
                                .frame(maxWidth: .infinity)
                            }
                            .disabled(state.isSubmitting)
                        }
                    } footer: {
                        Text("Portico asks for confirmation before it sends anything to the portal.")
                    }
                }

                if page.hasFileUpload {
                    Section {
                        Label(
                            "This form needs a file upload. Portico cannot attach files, so complete it on the official page.",
                            systemImage: "paperclip"
                        )
                        .font(.footnote)
                    }
                }

                Section {
                    Button {
                        showPortalPage = true
                    } label: {
                        Label("Open the official page", systemImage: "safari")
                    }
                } footer: {
                    Text("The official portal page always stays available as a fallback.")
                }
            } else if state.isLoading {
                Section {
                    ProgressView("Loading the portal page…")
                        .frame(maxWidth: .infinity)
                }
            }
        }
        .navigationTitle(item.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button {
                    Task { await model.loadServicePage(item, force: true) }
                } label: {
                    if state.isLoading {
                        ProgressView().controlSize(.small)
                    } else {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                }
                .disabled(state.isLoading)
            }
        }
        .task {
            await model.loadServicePage(item)
        }
        .sheet(isPresented: $showPortalPage) {
            PortalServiceSheet(item: item)
        }
        .alert(
            Text("Send this to the portal?"),
            isPresented: Binding(
                get: { pendingAction != nil },
                set: { if !$0 { pendingAction = nil } }
            ),
            presenting: pendingAction
        ) { action in
            Button("Send to portal") {
                pendingAction = nil
                Task { await model.submitServicePage(item, action: action) }
            }
            Button("Cancel", role: .cancel) {
                pendingAction = nil
            }
        } message: { action in
            Text(confirmationText(for: action))
        }
    }

    // MARK: - Controls

    /// Radio buttons share one field name, so they are rendered as one picker.
    private var controls: [PortalControl] {
        guard let page = state.page else { return [] }
        var seen = Set<String>()
        var result: [PortalControl] = []
        for control in page.controls where control.kind != .radio {
            result.append(control)
        }
        for control in page.controls where control.kind == .radio {
            guard seen.insert(control.name).inserted else { continue }
            result.append(control)
        }
        return result
    }

    private func radioOptions(for control: PortalControl) -> [PortalOption] {
        state.page?.controls.filter { $0.name == control.name }.map {
            PortalOption(value: $0.value, label: $0.label, isSelected: $0.value == currentValue(for: control))
        } ?? []
    }

    private func currentValue(for control: PortalControl) -> String {
        state.values[control.name] ?? control.value
    }

    @ViewBuilder
    private func controlRow(_ control: PortalControl) -> some View {
        switch control.kind {
        case .select:
            Picker(control.label, selection: binding(for: control)) {
                ForEach(control.options) { option in
                    Text(option.label.isEmpty ? option.value : option.label).tag(option.value)
                }
            }
            .disabled(isLocked(control) || state.isSubmitting)
        case .radio:
            Picker(control.label, selection: binding(for: control)) {
                ForEach(radioOptions(for: control)) { option in
                    Text(option.label.isEmpty ? option.value : option.label).tag(option.value)
                }
            }
            .pickerStyle(.menu)
            .disabled(isLocked(control) || state.isSubmitting)
        case .checkbox:
            Toggle(control.label, isOn: binding(for: control, asBool: true))
                .disabled(control.isDisabled || state.isSubmitting)
        case .textarea:
            VStack(alignment: .leading, spacing: 6) {
                Text(control.label)
                    .font(.subheadline)
                TextEditor(text: binding(for: control))
                    .frame(minHeight: 110)
                    .disabled(isLocked(control) || state.isSubmitting)
            }
        case .password:
            SecureField(control.label, text: binding(for: control))
                .textContentType(.password)
                .disabled(control.isDisabled || state.isSubmitting)
        case .captcha:
            VStack(alignment: .leading, spacing: 6) {
                Text(control.label)
                    .font(.subheadline)
                CaptchaCodeField(text: binding(for: control), isFocused: $captchaFocused)
            }
        case .file:
            Label(
                control.label + (control.isRequired ? " (required)" : ""),
                systemImage: "paperclip"
            )
            .font(.subheadline)
            .foregroundStyle(.secondary)
        case .number, .date, .time, .email, .phone, .text:
            TextField(control.label, text: binding(for: control))
                .keyboardType(keyboard(for: control))
                .textContentType(contentType(for: control))
                .disabled(isLocked(control) || control.isReadOnly || state.isSubmitting)
        }
    }

    /// The portal locks some fields until their row checkbox is ticked.
    private func isLocked(_ control: PortalControl) -> Bool {
        guard control.isDisabled else { return false }
        guard let checkbox = control.enabledByCheckbox else { return true }
        return (state.values[checkbox] ?? "").isEmpty
    }

    @ViewBuilder
    private func linkRow(_ link: PortalLink) -> some View {
        if link.isDocument {
            Button {
                if let url = URL(string: link.url) { openURL(url) }
            } label: {
                Label(link.title, systemImage: "doc.richtext")
            }
        } else if let destination = ServiceCatalog.all.first(where: {
            $0.resolvedRoute == link.url || URL(string: $0.resolvedRoute)?.path == URL(string: link.url)?.path
        }) {
            NavigationLink(value: ServiceDestination.service(destination)) {
                Label(link.title, systemImage: destination.systemImage)
            }
        } else {
            NavigationLink(value: ServiceDestination.service(
                ServiceItem(
                    title: link.title,
                    route: link.url,
                    group: item.group,
                    behavior: link.title.lowercased().contains("cancel") ? .webPage : .nativePage,
                    isDestructive: link.title.lowercased().contains("cancel")
                )
            )) {
                Label(link.title, systemImage: "arrow.right.circle")
            }
        }
    }

    private func binding(for control: PortalControl) -> Binding<String> {
        Binding(
            get: { currentValue(for: control) },
            set: { model.setServiceValue($0, name: control.name, route: item.route) }
        )
    }

    private func binding(for control: PortalControl, asBool: Bool) -> Binding<Bool> {
        Binding(
            get: { !currentValue(for: control).isEmpty },
            set: { newValue in
                model.setServiceValue(
                    newValue ? (control.value.isEmpty ? "on" : control.value) : "",
                    name: control.name,
                    route: item.route
                )
            }
        )
    }

    private func keyboard(for control: PortalControl) -> UIKeyboardType {
        switch control.kind {
        case .number: return .numberPad
        case .phone: return .phonePad
        case .email: return .emailAddress
        default: return .default
        }
    }

    private func contentType(for control: PortalControl) -> UITextContentType? {
        switch control.kind {
        case .email: return .emailAddress
        case .phone: return .telephoneNumber
        default: return nil
        }
    }

    // MARK: - Confirmation

    private func confirmationText(for action: PortalAction) -> String {
        var lines: [String] = []
        if let page = state.page {
            let filled = page.controls.compactMap { control -> String? in
                let value = currentValue(for: control).trimmingCharacters(in: .whitespacesAndNewlines)
                guard !value.isEmpty else { return nil }
                // A password is never echoed back, not even on screen.
                if control.kind == .password {
                    return "\(control.label): set"
                }
                return "\(control.label): \(value)"
            }
            if !filled.isEmpty {
                lines.append("You are sending these values:")
                lines.append(filled.prefix(8).joined(separator: "\n"))
                if filled.count > 8 {
                    lines.append("…and \(filled.count - 8) more.")
                }
            }
        }
        lines.append("")
        lines.append("This sends \"\(action.label)\" for \(item.title) to the university portal.")
        return lines.joined(separator: "\n")
    }
}

/// A portal grid rendered natively, with a horizontal scroll for wide tables.
struct PortalTableGrid: View {
    let table: PortalTable

    var body: some View {
        ScrollView(.horizontal) {
            Grid(alignment: .leading, horizontalSpacing: 18, verticalSpacing: 6) {
                GridRow {
                    ForEach(Array(table.headers.enumerated()), id: \.offset) { _, header in
                        Text(header)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                    }
                }
                ForEach(Array(table.rows.enumerated()), id: \.offset) { _, row in
                    GridRow {
                        ForEach(Array(table.headers.enumerated()), id: \.offset) { index, _ in
                            Text(row[safe: index] ?? "—")
                                .font(.callout)
                        }
                    }
                }
            }
            .padding(.vertical, 2)
        }
        .accessibilityElement(children: .contain)
    }
}

#Preview {
    NavigationStack {
        ServiceDetailView(
            item: ServiceCatalog.item(for: "/Services/TransportApplication")!
        )
        .environment(AppModel.previewModel())
    }
}

/// The portal's own captcha image, fetched with the native session. The image
/// is shown untouched; Portico never reads or solves it.
struct PortalCaptchaImage: View {
    @Environment(AppModel.self) private var model
    let urlString: String
    let route: String

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            #if DEBUG
            if model.isDemo {
                Label("Demo code image", systemImage: "photo")
                    .font(.callout)
                    .foregroundStyle(.secondary)
                    .frame(height: 44)
                    .accessibilityLabel("Portal code image")
            } else if let data = model.serviceCaptchaImages[route], let image = UIImage(data: data) {
                Image(uiImage: image)
                    .resizable()
                    .interpolation(.none)
                    .scaledToFit()
                    .frame(height: 44)
                    .accessibilityLabel("Portal code image")
            } else {
                ProgressView("Loading the portal code…")
            }
            #else
            if let data = model.serviceCaptchaImages[route], let image = UIImage(data: data) {
                Image(uiImage: image)
                    .resizable()
                    .interpolation(.none)
                    .scaledToFit()
                    .frame(height: 44)
                    .accessibilityLabel("Portal code image")
            } else {
                ProgressView("Loading the portal code…")
            }
            #endif
            Button {
                Task { await model.loadServiceCaptcha(ServiceItem(title: "", route: route, group: "")) }
            } label: {
                Label("New code", systemImage: "arrow.clockwise")
                    .font(.caption)
            }
        }
        .task {
            if model.serviceCaptchaImages[route] == nil {
                await model.loadServiceCaptcha(ServiceItem(title: "", route: route, group: ""))
            }
        }
    }
}
