import SwiftUI
import PortalKit

struct AwardsView: View {
    @Environment(AppModel.self) private var model
    @State private var semester = "5"
    @State private var showPortal = false

    private let semesters = (1...8).map(String.init)

    var body: some View {
        Group {
            if case .awards = model.captchaTablesModule,
               let submission = model.captchaTables {
                GenericTablesView(tables: submission.tables, title: "Awards")
            } else {
                setup
            }
        }
        .navigationTitle("Awards")
        .toolbar {
            if model.captchaTables != nil {
                ToolbarItem(placement: .primaryAction) {
                    Button("New query") {
                        model.clearCaptchaTables()
                    }
                }
            }
        }
        .sheet(isPresented: $showPortal) {
            PortalServiceSheet(item: service)
        }
    }

    private var setup: some View {
        List {
            Section {
                Picker("Semester", selection: $semester) {
                    ForEach(semesters, id: \.self) { value in
                        Text("Semester \(value)").tag(value)
                    }
                }
                .disabled(model.isLoadingChallenge)
            } header: {
                Text("Choose a semester")
            } footer: {
                Text("The portal asks for a semester, then a human-solved image code before it shows awards.")
            }

            Section {
                Button {
                    Task { await model.beginAwards(semester: semester) }
                } label: {
                    HStack {
                        if model.isLoadingChallenge {
                            ProgressView()
                                .controlSize(.small)
                        }
                        Text(model.isLoadingChallenge ? "Requesting portal code…" : "Get awards")
                    }
                    .frame(maxWidth: .infinity)
                }
                .disabled(model.isLoadingChallenge)
            } footer: {
                Text("Awards are read-only in Portico. The portal's image code is forwarded untouched.")
            }

            #if DEBUG
            if model.isDemo {
                Section {
                    Label("Demo mode will show fictional award data.", systemImage: "sparkles")
                        .foregroundStyle(.secondary)
                }
            }
            #endif

            if model.portalActionsAvailable {
                Section {
                    Button {
                        showPortal = true
                    } label: {
                        Label("Open the official Awards page", systemImage: "safari")
                    }
                } footer: {
                    Text("Use the official page if the native flow does not work. Portico never submits the page for you.")
                }
            }
        }
    }

    private var service: ServiceItem {
        ServiceItem(
            title: "Awards",
            route: "/Services/Awards",
            group: "Examination",
            kind: .webForm,
            systemImage: "rosette"
        )
    }
}

struct CoursesForExamView: View {
    @Environment(AppModel.self) private var model
    @State private var session = ""
    @State private var showPortal = false

    var body: some View {
        Group {
            if case .coursesForExam = model.captchaTablesModule,
               let submission = model.captchaTables {
                GenericTablesView(tables: submission.tables, title: "Courses for Exam")
            } else {
                setup
            }
        }
        .navigationTitle("Courses for Exam")
        .toolbar {
            if model.captchaTables != nil {
                ToolbarItem(placement: .primaryAction) {
                    Button("New query") {
                        model.clearCaptchaTables()
                    }
                }
            }
        }
        .sheet(isPresented: $showPortal) {
            PortalServiceSheet(item: service)
        }
        .task {
            await model.loadAvailableSessions()
            if session.isEmpty {
                session = model.sessionName
                    ?? model.availableSessions.first
                    ?? "AUTUMN-2026"
            }
        }
    }

    private var setup: some View {
        List {
            Section {
                Picker("Session", selection: $session) {
                    ForEach(sessionOptions, id: \.self) { value in
                        Text(value).tag(value)
                    }
                }
                .disabled(model.isLoadingChallenge)
            } header: {
                Text("Choose a session")
            } footer: {
                Text("The portal asks for a session, then a human-solved image code before it lists exam courses.")
            }

            Section {
                Button {
                    Task { await model.beginCoursesForExam(session: session) }
                } label: {
                    HStack {
                        if model.isLoadingChallenge {
                            ProgressView()
                                .controlSize(.small)
                        }
                        Text(model.isLoadingChallenge ? "Requesting portal code…" : "Get courses")
                    }
                    .frame(maxWidth: .infinity)
                }
                .disabled(model.isLoadingChallenge || session.isEmpty)
            } footer: {
                Text("This is a read-only eligibility view. Portico does not register you for an exam.")
            }

            #if DEBUG
            if model.isDemo {
                Section {
                    Label("Demo mode will show fictional exam-course data.", systemImage: "sparkles")
                        .foregroundStyle(.secondary)
                }
            }
            #endif

            if model.portalActionsAvailable {
                Section {
                    Button {
                        showPortal = true
                    } label: {
                        Label("Open the official Courses for Exam page", systemImage: "safari")
                    }
                } footer: {
                    Text("Use the official page if the native flow does not work. Portico never submits the page for you.")
                }
            }
        }
    }

    private var sessionOptions: [String] {
        var values = model.availableSessions
        if !session.isEmpty && !values.contains(session) {
            values.insert(session, at: 0)
        }
        if values.isEmpty {
            values = ["AUTUMN-2026"]
        }
        return values
    }

    private var service: ServiceItem {
        ServiceItem(
            title: "Courses for Exam",
            route: "/Services/CoursesForExam",
            group: "Examination",
            kind: .webForm,
            systemImage: "checklist"
        )
    }
}

struct GenericTablesView: View {
    let tables: [PortalTable]
    let title: String

    var body: some View {
        Group {
            if tables.isEmpty {
                ContentUnavailableView(
                    "No rows returned",
                    systemImage: "tablecells",
                    description: Text("The portal returned no table rows for this selection.")
                )
            } else {
                List {
                    ForEach(tables) { table in
                        Section {
                            ForEach(Array(table.rows.enumerated()), id: \.offset) { _, row in
                                VStack(alignment: .leading, spacing: 5) {
                                    ForEach(Array(table.headers.enumerated()), id: \.offset) { index, header in
                                        HStack(alignment: .firstTextBaseline, spacing: 12) {
                                            Text(header)
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                            Spacer(minLength: 8)
                                            Text(row[safe: index] ?? "—")
                                                .multilineTextAlignment(.trailing)
                                        }
                                    }
                                }
                                .padding(.vertical, 2)
                            }
                        } header: {
                            Text(table.caption ?? "Result")
                        }
                    }

                    Section {
                        Text("The portal table is shown as returned. Portico does not interpret, change, or submit it.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
        .navigationTitle(title)
    }
}

private extension AppModel {
    /// Release builds have no demo session, so the official portal is always available.
    var portalActionsAvailable: Bool {
        #if DEBUG
        !isDemo
        #else
        true
        #endif
    }
}

#Preview {
    NavigationStack {
        AwardsView()
            .environment(AppModel.previewModel())
    }
}
