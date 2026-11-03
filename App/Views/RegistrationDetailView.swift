import SwiftUI
import PortalKit

struct RegistrationDetailView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        Group {
            if let registration = model.registration {
                registrationList(registration)
            } else if model.isLoadingRegistration {
                ProgressView("Loading registered courses…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if let error = model.registrationError {
                ContentUnavailableView {
                    Label("Registration unavailable", systemImage: "list.bullet.rectangle")
                } description: {
                    Text(error)
                } actions: {
                    Button("Try again") {
                        Task { await model.loadRegistration(force: true) }
                    }
                }
            } else {
                ProgressView("Loading registered courses…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .navigationTitle("Registered courses")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button {
                    Task { await model.loadRegistration(force: true) }
                } label: {
                    if model.isLoadingRegistration {
                        ProgressView()
                            .controlSize(.small)
                            .accessibilityLabel("Refreshing registration")
                    } else {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                }
                .disabled(model.isLoadingRegistration)
            }
        }
        .task { await model.loadRegistrationIfNeeded() }
    }

    private func registrationList(_ registration: RegistrationSnapshot) -> some View {
        List {
            Section {
                LabeledContent("Session", value: registration.session)
                LabeledContent("Programme", value: registration.programme)
                LabeledContent("Batch", value: registration.batch)
                LabeledContent("Roll number", value: registration.rollNumber)
            } header: {
                Text("Registration")
            }

            Section {
                if registration.courses.isEmpty {
                    Text("The portal did not list registered courses.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(registration.courses.sorted { $0.code < $1.code }) { course in
                        VStack(alignment: .leading, spacing: 3) {
                            Text(course.title)
                                .font(.headline)
                            HStack {
                                Text(course.code)
                                Text("·")
                                Text("\(course.credits, specifier: "%.0f") credits")
                                Text("·")
                                Text(course.kind)
                            }
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        }
                        .padding(.vertical, 2)
                        .accessibilityElement(children: .combine)
                        .accessibilityLabel("\(course.title), \(course.code), \(course.credits) credits, \(course.kind)")
                    }
                }
            } header: {
                Text("Courses")
            } footer: {
                Text("Registration is read-only in Portico. If a course is missing or wrong, use the official portal or contact the university.")
            }
        }
        .refreshable { await model.loadRegistration(force: true) }
    }
}

#Preview {
    NavigationStack {
        RegistrationDetailView()
            .environment(AppModel.previewModel())
    }
}
