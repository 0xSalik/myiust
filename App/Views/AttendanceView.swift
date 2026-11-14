import SwiftUI
import PortalKit

struct AttendanceView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        Group {
            if let attendance = model.attendance {
                attendanceList(attendance)
            } else if let error = model.attendanceError {
                ContentUnavailableView {
                    Label("Attendance unavailable", systemImage: "wifi.exclamationmark")
                } description: {
                    Text(error)
                } actions: {
                    Button("Try again") {
                        Task { await model.loadAttendance(force: true) }
                    }
                }
            } else {
                ProgressView("Fetching attendance for every course…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .navigationTitle("Attendance")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button {
                    Task { await model.loadAttendance(force: true) }
                } label: {
                    if model.isLoadingAttendance {
                        ProgressView()
                            .controlSize(.small)
                            .accessibilityLabel("Refreshing attendance")
                    } else {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                }
                .disabled(model.isLoadingAttendance)
            }
        }
        .task { await model.loadAttendanceIfNeeded() }
    }

    private func attendanceList(_ attendance: AttendanceOverview) -> some View {
        List {
            Section {
                overallSummary(attendance)
            } header: {
                Text("Overall")
            }

            if !model.availableSessions.isEmpty {
                Section {
                    Picker("Session", selection: sessionBinding) {
                        ForEach(model.availableSessions, id: \.self) { session in
                            Text(session).tag(session)
                        }
                    }
                    .disabled(model.isLoadingAttendance)
                } footer: {
                    Text("Changing the session loads that term from the portal. Older terms use the same monthly summary.")
                }
            }

            Section {
                ForEach(sortedCourses(attendance)) { snapshot in
                    NavigationLink {
                        AttendanceDetailView(snapshot: snapshot)
                    } label: {
                        AttendanceRow(snapshot: snapshot)
                    }
                }
            } header: {
                Text("Courses")
            } footer: {
                Text("Percentages are calculated from the portal's total attended and held counts. The required percentage is set by the university.")
            }

            Section {
                Text("Attendance is read-only in Portico. If the portal shows a different figure, the portal is authoritative.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .refreshable { await model.loadAttendance(force: true) }
    }

    private func overallSummary(_ attendance: AttendanceOverview) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Text(String(format: "%.1f%%", attendance.overallPercentage))
                    .font(.system(.largeTitle, design: .rounded).bold())
                    .monospacedDigit()
                Spacer()
                Text("Required \(Int(attendance.requiredPercentage))%")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            ProgressView(value: min(max(attendance.overallPercentage / 100, 0), 1))
                .tint(attendance.overallPercentage >= attendance.requiredPercentage ? .green : .red)
                .accessibilityLabel("Overall attendance")
                .accessibilityValue(String(format: "%.1f percent", attendance.overallPercentage))
            HStack {
                Text("\(attendance.totalAttended) attended of \(attendance.totalHeld) classes")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                Spacer()
                if attendance.coursesBelowRequired > 0 {
                    Label(
                        "\(attendance.coursesBelowRequired) below",
                        systemImage: "exclamationmark.triangle.fill"
                    )
                    .font(.footnote)
                    .foregroundStyle(.red)
                } else {
                    Label("On track", systemImage: "checkmark.circle.fill")
                        .font(.footnote)
                        .foregroundStyle(.green)
                }
            }
        }
        .padding(.vertical, 4)
    }

    private var sessionBinding: Binding<String> {
        Binding(
            get: { model.sessionName ?? model.availableSessions.first ?? "" },
            set: { newSession in
                Task { await model.loadAttendance(session: newSession) }
            }
        )
    }

    private func sortedCourses(_ attendance: AttendanceOverview) -> [AttendanceSnapshot] {
        attendance.courses.sorted { lhs, rhs in
            if lhs.isBelowRequired != rhs.isBelowRequired {
                return lhs.isBelowRequired
            }
            return lhs.courseName.localizedCaseInsensitiveCompare(rhs.courseName) == .orderedAscending
        }
    }
}

struct AttendanceRow: View {
    let snapshot: AttendanceSnapshot

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(snapshot.courseName)
                    .font(.headline)
                Text("\(snapshot.attended) of \(snapshot.held) classes")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 4) {
                Text(String(format: "%.0f%%", snapshot.percentage))
                    .font(.headline)
                    .monospacedDigit()
                HStack(spacing: 3) {
                    Image(systemName: symbol)
                    Text(statusText)
                }
                .font(.caption2)
                .foregroundStyle(statusColor)
                .multilineTextAlignment(.trailing)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(
            "\(snapshot.courseName), \(snapshot.attended) of \(snapshot.held) classes, "
            + String(format: "%.0f percent", snapshot.percentage) + ", \(statusText)"
        )
    }

    private var statusText: String {
        if snapshot.held == 0 { return "No classes recorded" }
        return snapshot.isBelowRequired ? "Below \(Int(snapshot.requiredPercentage))%" : "Clear"
    }

    private var symbol: String {
        if snapshot.held == 0 { return "minus.circle" }
        return snapshot.isBelowRequired ? "exclamationmark.triangle.fill" : "checkmark.circle.fill"
    }

    private var statusColor: Color {
        if snapshot.held == 0 { return .secondary }
        return snapshot.isBelowRequired ? .red : .green
    }
}

struct AttendanceDetailView: View {
    @Environment(AppModel.self) private var model
    let snapshot: AttendanceSnapshot

    @State private var selectedMonth: AttendanceMonthOption?

    var body: some View {
        List {
            Section {
                HStack(alignment: .firstTextBaseline) {
                    Text(String(format: "%.1f%%", snapshot.percentage))
                        .font(.system(.largeTitle, design: .rounded).bold())
                        .monospacedDigit()
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text("\(snapshot.attended) attended")
                        Text("\(snapshot.held) held")
                    }
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                }
                ProgressView(value: min(max(snapshot.percentage / 100, 0), 1))
                    .tint(snapshot.held == 0 ? .secondary : snapshot.isBelowRequired ? .red : .green)
                    .accessibilityLabel("Course attendance")
                    .accessibilityValue(String(format: "%.1f percent", snapshot.percentage))
                LabeledContent("Required", value: "\(Int(snapshot.requiredPercentage))%")
                LabeledContent("Session", value: snapshot.session)
                LabeledContent("Status", value: snapshot.held == 0 ? "No classes recorded" : snapshot.isBelowRequired ? "Shortage" : "Clear")
            } header: {
                Text("Summary")
            }

            Section {
                if snapshot.months.isEmpty {
                    Text("The portal has not recorded any monthly classes for this course.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(snapshot.months) { month in
                        LabeledContent(month.month, value: "\(month.attended) attended")
                    }
                }
            } header: {
                Text("By month")
            } footer: {
                Text("The monthly view shows attended classes only. The portal does not expose held classes per month through this page.")
            }

            dailySection

            Section {
                projection
            } header: {
                Text("Projection")
            } footer: {
                Text("This is an estimate. It assumes every future class counts toward this course and that the portal continues to use the same required percentage.")
            }

            Section {
                Text("If this figure differs from the official portal, the portal is authoritative. Portico never marks attendance.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle(snapshot.courseName)
        .navigationBarTitleDisplayMode(.inline)
        .task {
            await model.loadAttendanceMonthsIfNeeded()
            if selectedMonth == nil {
                selectedMonth = model.attendanceMonths.first
            }
        }
    }

    @ViewBuilder
    private var dailySection: some View {
        Section {
            if model.attendanceMonths.isEmpty {
                Text("Loading the portal's month filters…")
                    .foregroundStyle(.secondary)
            } else {
                Picker("Month", selection: monthBinding) {
                    ForEach(model.attendanceMonths) { month in
                        Text(month.label).tag(Optional(month))
                    }
                }
                .disabled(model.isLoadingDaily)

                if model.isLoadingDaily {
                    ProgressView("Loading the portal's daily grid…")
                } else if let daily = model.dailyAttendance[snapshot.courseId] {
                    if daily.days.isEmpty {
                        Text("The portal recorded no class dates for this course and month.")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(daily.days) { day in
                            LabeledContent(monthName(day.day), value: day.value)
                        }
                        if let total = daily.total {
                            LabeledContent("Total", value: "\(total)")
                                .fontWeight(.semibold)
                        }
                    }
                } else if let error = model.dailyError {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .foregroundStyle(.red)
                    Button("Try again") {
                        loadDaily(force: true)
                    }
                } else {
                    Button {
                        loadDaily(force: false)
                    } label: {
                        Label("Show day-by-day attendance", systemImage: "calendar.day.timeline.left")
                    }
                }
            }
        } header: {
            Text("Day by day")
        } footer: {
            Text("The portal only offers this when a single month is selected. It answers with the class count it recorded for each date and a total for the month.")
        }
    }

    private func loadDaily(force: Bool) {
        guard let month = selectedMonth else { return }
        Task {
            await model.loadDailyAttendance(
                course: Course(id: snapshot.courseId, name: snapshot.courseName),
                session: snapshot.session,
                month: month,
                force: force
            )
        }
    }

    private var monthBinding: Binding<AttendanceMonthOption?> {
        Binding(
            get: { selectedMonth },
            set: { newValue in
                selectedMonth = newValue
                guard newValue != nil else { return }
                model.dailyAttendance[snapshot.courseId] = nil
                loadDaily(force: true)
            }
        )
    }

    private func monthName(_ day: Int) -> String {
        let month = selectedMonth?.label ?? ""
        return month.isEmpty ? "Day \(day)" : "\(day) \(month)"
    }

    @ViewBuilder
    private var projection: some View {
        if snapshot.held == 0 {
            Text("No classes have been recorded yet, so there is no projection.")
                .foregroundStyle(.secondary)
        } else if snapshot.isBelowRequired {
            let projection = snapshot.projection
            if projection.mustAttend == 0 {
                Text("You are at the required level.")
            } else {
                Text("Attend \(projection.mustAttend) consecutive class\(projection.mustAttend == 1 ? "" : "es") to reach \(Int(snapshot.requiredPercentage))%.")
                LabeledContent(
                    "Estimated after that",
                    value: String(format: "%.1f%%", projection.percentageAfterAttending)
                )
            }
        } else {
            let projection = snapshot.projection
            if projection.canMiss == 0 {
                Text("You are above the requirement, but every future class needs attention to stay there.")
            } else {
                Text("You can miss up to \(projection.canMiss) class\(projection.canMiss == 1 ? "" : "es") and stay at or above \(Int(snapshot.requiredPercentage))%.")
            }
        }
    }
}

#Preview {
    NavigationStack {
        AttendanceView()
            .environment(AppModel.previewModel())
    }
}
