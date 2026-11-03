import SwiftUI
import PortalKit

struct HomeView: View {
    @Environment(AppModel.self) private var model
    @State private var showFees = false

    var body: some View {
        Group {
            if model.profile == nil && model.isLoadingDashboard {
                ProgressView("Loading your dashboard…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if model.profile == nil {
                ContentUnavailableView {
                    Label("Dashboard unavailable", systemImage: "wifi.exclamationmark")
                } description: {
                    Text(model.homeError ?? "Campus could not read the dashboard from the portal.")
                } actions: {
                    Button("Try again") {
                        Task { await model.refreshHome() }
                    }
                }
            } else {
                dashboard
            }
        }
        .navigationTitle("Home")
        .task { await model.loadHome() }
    }

    private var dashboard: some View {
        List {
            Section {
                header
                    .listRowInsets(EdgeInsets(top: 12, leading: 0, bottom: 12, trailing: 0))
                    .listRowBackground(Color.clear)
            }

            if let error = model.homeError {
                Section {
                    Label(error, systemImage: "exclamationmark.triangle")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                    Button("Retry") {
                        Task { await model.refreshHome() }
                    }
                }
            }

            Section {
                overviewRows
            } header: {
                Text("At a glance")
            } footer: {
                attendanceFootnote
            }

            Section("Quick actions") {
                Button {
                    model.selectedTab = .attendance
                } label: {
                    Label("Attendance", systemImage: AppTab.attendance.systemImage)
                }
                Button {
                    model.selectedTab = .results
                } label: {
                    Label("Results", systemImage: AppTab.results.systemImage)
                }
                Button {
                    showFees = true
                } label: {
                    Label("Fees and receipts", systemImage: "indianrupeesign.circle")
                }
                .task { await model.loadFeesIfNeeded() }
                Button {
                    model.selectedTab = .services
                } label: {
                    Label("All services", systemImage: AppTab.services.systemImage)
                }
            }

            if let profile = model.profile {
                Section("Student") {
                    LabeledContent("Programme", value: profile.programme)
                    LabeledContent("Semester", value: profile.semester)
                    LabeledContent("Batch", value: profile.batch)
                    LabeledContent("Roll number", value: profile.rollNumber)
                }
            }

            Section {
                Text("Campus is an unofficial client. Verify official notices, grades, and payments on the IUST portal.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .refreshable { await model.refreshHome() }
        .sheet(isPresented: $showFees) {
            NavigationStack {
                FeesView()
            }
        }
    }

    private var header: some View {
        HStack(alignment: .center, spacing: 14) {
            Image(systemName: "person.crop.circle.fill")
                .font(.system(size: 46))
                .foregroundStyle(.tint)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 4) {
                Text("Hello, \(model.firstName)")
                    .font(.largeTitle.bold())
                Text("Semester \(model.profile?.semester ?? "") · \(model.profile?.programme ?? "")")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                if model.isDemo {
                    Label("Demo mode · fictional data", systemImage: "sparkles")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    @ViewBuilder
    private var overviewRows: some View {
        LabeledContent("Attendance", value: model.overallAttendanceText)
        LabeledContent("Calculated CGPA", value: model.cgpaText)
        LabeledContent("Dues", value: model.duesText)

        if let attendance = model.attendance {
            if attendance.coursesBelowRequired > 0 {
                Label(
                    "\(attendance.coursesBelowRequired) courses below \(Int(attendance.requiredPercentage))% attendance",
                    systemImage: "exclamationmark.triangle.fill"
                )
                .font(.footnote)
                .foregroundStyle(.red)
            } else if !attendance.isEmpty {
                Label("All recorded courses are above the required attendance", systemImage: "checkmark.circle.fill")
                    .font(.footnote)
                    .foregroundStyle(.green)
            }
        }
    }

    @ViewBuilder
    private var attendanceFootnote: some View {
        if model.attendance == nil {
            Text("Open Attendance to load the portal's monthly summary for every course.")
        } else {
            Text("Calculated CGPA is based on credits and grade points. The portal publishes SGPA only. Attendance is calculated from total attended and held classes.")
        }
    }
}

#Preview {
    NavigationStack {
        HomeView()
            .environment(AppModel.previewModel())
    }
}

extension AppModel {
    static func previewModel() -> AppModel {
        let model = AppModel()
        model.enterDemo()
        return model
    }
}
