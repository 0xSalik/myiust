import SwiftUI
import PortalKit

struct ResultsView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        Group {
            if let results = model.results {
                resultsList(results)
            } else if model.isLoadingChallenge {
                ProgressView("Requesting a fresh portal code…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                emptyState
            }
        }
        .navigationTitle("Results")
        .toolbar {
            if model.results != nil {
                ToolbarItem(placement: .primaryAction) {
                    Button {
                        Task { await model.beginResults() }
                    } label: {
                        Label("Refresh results", systemImage: "arrow.clockwise")
                    }
                    .disabled(model.isLoadingChallenge)
                }
            }
        }
    }

    private var emptyState: some View {
        ContentUnavailableView {
            Label("Results are protected", systemImage: "lock.shield")
        } description: {
            Text(model.resultsError ?? "The portal requires a human-solved image code before it will show results. Portico forwards the image untouched; nothing is solved automatically.")
        } actions: {
            Button("Get results") {
                Task { await model.beginResults() }
            }
            .disabled(model.isLoadingChallenge)
        }
    }

    private func resultsList(_ results: ResultsSnapshot) -> some View {
        List {
            if let error = model.resultsError {
                Section {
                    Label(error, systemImage: "exclamationmark.triangle")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }

            Section {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Calculated CGPA")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    if let cgpa = results.calculatedCGPA {
                        Text(String(format: "%.2f", cgpa))
                            .font(.system(.largeTitle, design: .rounded).bold())
                            .monospacedDigit()
                    } else {
                        Text("Not available")
                            .font(.title2.bold())
                    }
                    Text("Calculated by Portico from course credits and grade points. The portal publishes SGPA only.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                    Text("Updated \(results.lastUpdated, format: .dateTime.day().month(.abbreviated).year().hour().minute())")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                }
                .padding(.vertical, 4)
            }

            if results.semesters.isEmpty {
                Section {
                    Text("The portal returned no semester rows.")
                        .foregroundStyle(.secondary)
                }
            } else {
                ForEach(results.semesters.sorted { $0.number > $1.number }) { semester in
                    Section {
                        ForEach(semester.courses) { course in
                            NavigationLink {
                                CourseResultDetail(course: course, semester: semester)
                            } label: {
                                CourseResultRow(course: course)
                            }
                        }
                    } header: {
                        HStack {
                            Text("Semester \(semester.number)")
                            Spacer()
                            if let sgpa = semester.sgpa {
                                Text(String(format: "SGPA %.2f", sgpa))
                            }
                        }
                    } footer: {
                        Text("\(semester.session) · Declared \(semester.declarationDate) · Notification \(semester.notification)")
                    }
                }
            }

            Section {
                Text("Results are read-only in Portico. If a grade or declaration date differs from the official portal or university notice, the official record is authoritative.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .refreshable {
            // Refresh still requires the human captcha. Do not reuse an old code.
            await model.beginResults()
        }
    }
}

struct CourseResultRow: View {
    let course: CourseResult

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(course.title)
                .font(.headline)
            HStack(spacing: 6) {
                Text(course.courseCode)
                Text("·")
                Text("\(course.credits, specifier: "%.0f") credits")
                Spacer()
                Text("Grade \(course.grade)")
                    .fontWeight(.semibold)
            }
            .font(.caption)
            .foregroundStyle(.secondary)
        }
        .padding(.vertical, 2)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(course.title), \(course.courseCode), \(course.credits) credits, grade \(course.grade)")
    }
}

struct CourseResultDetail: View {
    let course: CourseResult
    let semester: SemesterResult

    var body: some View {
        List {
            Section {
                LabeledContent("Course code", value: course.courseCode)
                LabeledContent("Credits", value: String(format: "%.0f", course.credits))
                LabeledContent("Marks", value: String(format: "%.0f", course.marks))
                LabeledContent("Grade", value: course.grade)
                if let point = course.gradePoint {
                    LabeledContent("Grade point", value: String(format: "%.1f", point))
                    LabeledContent("Description", value: GradeScale.label(for: course.grade))
                }
            } header: {
                Text(course.title)
            }

            Section {
                if course.components.isEmpty {
                    Text("The portal did not list component marks for this course.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(course.components) { component in
                        LabeledContent(component.name, value: String(format: "%.0f", component.marks))
                    }
                }
            } header: {
                Text("Components")
            } footer: {
                Text("Components are shown exactly as published by the portal. They are not recalculated or moderated by Portico.")
            }

            Section {
                LabeledContent("Semester", value: "\(semester.number)")
                LabeledContent("Session", value: semester.session)
                LabeledContent("Declared", value: semester.declarationDate)
                LabeledContent("Notification", value: semester.notification)
            } header: {
                Text("Publication")
            }
        }
        .navigationTitle(course.courseCode)
        .navigationBarTitleDisplayMode(.inline)
    }
}

#Preview {
    NavigationStack {
        ResultsView()
            .environment(AppModel.previewModel())
    }
}
