import SwiftUI
import PortalKit

/// The portal's day-by-day attendance for one course and one month.
///
/// The portal only answers this when a single month filter is selected, so the
/// screen asks for that month and then reads the daily grid the portal renders.
struct AttendanceDailyView: View {
    @Environment(AppModel.self) private var model

    let course: Course
    let session: String
    let month: AttendanceMonthOption

    @State private var showPortalPage = false

    private var daily: AttendanceDaily? {
        model.dailyAttendance[AppModel.dailyKey(course.id, month.label)]
    }

    var body: some View {
        List {
            if model.isLoadingDaily {
                Section {
                    ProgressView("Reading the portal's daily grid…")
                        .frame(maxWidth: .infinity)
                }
            } else if let daily, !daily.days.isEmpty {
                Section {
                    ForEach(daily.days) { day in
                        HStack(alignment: .firstTextBaseline, spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(weekdayText(day))
                                    .font(.headline)
                                Text(dateText(day))
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer(minLength: 8)
                            Text(day.value)
                                .font(.title3.monospacedDigit())
                                .foregroundStyle(dayTint(day))
                        }
                        .padding(.vertical, 2)
                    }
                } header: {
                    Text(month.label)
                } footer: {
                    Text("Each number is the class count the portal recorded for that date.")
                }

                Section {
                    LabeledContent("Month total", value: "\(daily.total ?? daily.days.reduce(0) { $0 + ($1.count ?? 0) })")
                        .fontWeight(.semibold)
                    if let courseTotal = courseTotal(daily) {
                        LabeledContent("Course total", value: "\(courseTotal)")
                    }
                    LabeledContent("Session", value: daily.session)
                } header: {
                    Text("Summary")
                }
            } else if let daily {
                Section {
                    Text("The portal recorded no class dates for \(course.name) in \(month.label).")
                        .foregroundStyle(.secondary)
                }
            } else if let error = model.dailyError {
                Section {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .foregroundStyle(.red)
                    Button("Try again") {
                        load(force: true)
                    }
                }
            } else {
                Section {
                    Button {
                        load()
                    } label: {
                        Label("Load day-by-day attendance", systemImage: "calendar.day.timeline.left")
                    }
                }
            }

            Section {
                Button {
                    showPortalPage = true
                } label: {
                    Label("Open the official attendance page", systemImage: "safari")
                }
            } footer: {
                Text("Attendance is read-only in Portico. The portal is authoritative.")
            }
        }
        .navigationTitle(course.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text(month.label)
                    .font(.headline)
            }
        }
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button {
                    load(force: true)
                } label: {
                    if model.isLoadingDaily {
                        ProgressView().controlSize(.small)
                    } else {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                }
                .disabled(model.isLoadingDaily)
            }
        }
        .task { load() }
        .sheet(isPresented: $showPortalPage) {
            PortalServiceSheet(
                item: ServiceItem(
                    title: "Attendance",
                    route: "/Services/Atnd_ViewMonthlyAttendance",
                    group: "Registration",
                    kind: .attendance,
                    systemImage: "calendar.badge.clock"
                )
            )
        }
    }

    /// Reading a month again must not ask the portal again.
    private func load(force: Bool = false) {
        Task {
            await model.loadDailyAttendance(
                course: course,
                session: session,
                month: month,
                force: force
            )
        }
    }

    private func weekdayText(_ day: AttendanceDay) -> String {
        guard let weekday = day.weekday else { return "Day \(day.day)" }
        return "\(weekday), \(day.day) \(month.label)"
    }

    private func dateText(_ day: AttendanceDay) -> String {
        guard let date = day.date else { return "" }
        return AttendanceCalendar.shortDate(for: date)
    }

    private func courseTotal(_ daily: AttendanceDaily) -> Int? {
        model.attendance?.courses.first { $0.courseId == course.id }?.attended
    }

    private func dayTint(_ day: AttendanceDay) -> Color {
        guard let count = day.count, count > 0 else { return .secondary }
        return .primary
    }
}
