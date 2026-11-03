import SwiftUI
import PortalKit

struct ProfileView: View {
    @Environment(AppModel.self) private var model

    @State private var showSignOut = false
    #if DEBUG
    @State private var showDemoConfirm = false
    #endif
    @State private var showPasswordConfirm = false
    @State private var showPasswordPortal = false

    var body: some View {
        Group {
            if let profile = model.profile {
                profileList(profile)
            } else if model.isLoadingDashboard {
                ProgressView("Loading your profile…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ContentUnavailableView {
                    Label("Profile unavailable", systemImage: "person.crop.circle.badge.exclamationmark")
                } description: {
                    Text(model.homeError ?? "Portico could not load your portal profile.")
                } actions: {
                    Button("Try again") {
                        Task { await model.refreshHome() }
                    }
                }
            }
        }
        .navigationTitle("Profile")
        .task {
            await model.loadHome()
            await model.loadRegistrationIfNeeded()
        }
        .alert(Text("Sign out of Portico?"), isPresented: $showSignOut) {
            Button("Sign out", role: .destructive) {
                Task { await model.signOut() }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This clears the portal session and cached snapshots from this device. It does not change anything on the portal.")
        }
        #if DEBUG
        .alert(Text("Open demo mode?"), isPresented: $showDemoConfirm) {
            Button("Open demo mode") {
                model.enterDemo()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Demo mode uses fictional data and never contacts the portal. Your live session stays available on this device, and you can leave demo mode at any time.")
        }
        #endif
        .alert(Text("Open the official password page?"), isPresented: $showPasswordConfirm) {
            Button("Open portal page", role: .destructive) {
                showPasswordPortal = true
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Portico will open the official page but will not fill or submit the form. Your new password is entered only on the portal.")
        }
        .sheet(isPresented: $showPasswordPortal) {
            PortalServiceSheet(
                item: ServiceItem(
                    title: "Change Password",
                    route: "/Account/ManagePassword",
                    group: "Account",
                    kind: .webForm,
                    systemImage: "key"
                )
            )
        }
    }

    private func profileList(_ profile: StudentProfile) -> some View {
        List {
            Section {
                HStack(alignment: .center, spacing: 14) {
                    Image(systemName: "person.crop.circle.fill")
                        .font(.system(size: 50))
                        .foregroundStyle(.tint)
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(profile.name)
                            .font(.title2.bold())
                        Text("\(profile.programme) · Semester \(profile.semester)")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                        #if DEBUG
                        if model.isDemo {
                            Label("Demo mode · fictional data", systemImage: "sparkles")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        #endif
                    }
                }
                .padding(.vertical, 4)
            }

            Section("Student") {
                LabeledContent("Registration", value: profile.registrationNumber)
                LabeledContent("Roll number", value: profile.rollNumber)
                LabeledContent("Batch", value: profile.batch)
                LabeledContent("Programme", value: profile.programme)
                LabeledContent("Semester", value: profile.semester)
                if !profile.parentage.isEmpty {
                    LabeledContent("Parentage", value: profile.parentage)
                }
            }

            Section("Contact") {
                if let email = profile.email, !email.isEmpty {
                    LabeledContent("Email") {
                        if let url = URL(string: "mailto:\(email)") {
                            Link(email, destination: url)
                        } else {
                            Text(email)
                        }
                    }
                }
                if let phone = profile.phone, !phone.isEmpty {
                    LabeledContent("Phone") {
                        if let url = URL(string: "tel:\(phone.filter { $0.isNumber || $0 == "+" })") {
                            Link(phone, destination: url)
                        } else {
                            Text(phone)
                        }
                    }
                }
                if let address = profile.address, !address.isEmpty {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Address")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text(address)
                    }
                }
            }

            Section("Academics") {
                LabeledContent("Calculated CGPA", value: model.cgpaText)
                LabeledContent("Attendance", value: model.overallAttendanceText)
                LabeledContent("Dues", value: model.duesText)
                NavigationLink {
                    RegistrationDetailView()
                } label: {
                    Label("Registered courses", systemImage: "list.bullet.rectangle")
                }
            }

            Section {
                NavigationLink {
                    SettingsView()
                } label: {
                    Label("Settings and privacy", systemImage: "gearshape")
                }

                #if DEBUG
                if model.isDemo {
                    Button("Leave demo mode") {
                        Task { await model.leaveDemo() }
                    }
                } else {
                    Button("Open demo mode") {
                        showDemoConfirm = true
                    }
                }
                #endif

                if model.liveActionsAllowed {
                    Button("Change password on the portal") {
                        showPasswordConfirm = true
                    }
                }
            } header: {
                Text("Portico")
            } footer: {
                Text("Password changes are handled only on the official portal page. Portico never asks for a new password.")
            }

            if model.liveActionsAllowed {
                Section {
                    Button("Sign out", role: .destructive) {
                        showSignOut = true
                    }
                }
            }

            Section {
                Text("Portico is an unofficial client and is not affiliated with IUST. The official student portal remains the source of truth for records, fees, and notices.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .refreshable { await model.refreshHome() }
    }
}

struct SettingsView: View {
    @Environment(AppModel.self) private var model

    @State private var showSignOut = false
    @State private var showClearCache = false
    #if DEBUG
    @State private var showDemoConfirm = false
    #endif

    var body: some View {
        List {
            #if DEBUG
            Section {
                if model.isDemo {
                    Button("Leave demo mode") {
                        Task { await model.leaveDemo() }
                    }
                } else {
                    Button("Open demo mode") {
                        showDemoConfirm = true
                    }
                }
            } header: {
                Text("Mode")
            } footer: {
                Text("Demo mode is entirely offline and uses fictional student data. It is useful for exploring the layout without signing in.")
            }
            #endif

            Section {
                Button("Clear cached portal snapshots", role: .destructive) {
                    showClearCache = true
                }
                #if DEBUG
                if model.isDemo {
                    Text("Demo data is not written to the snapshot cache.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
                #endif
            } header: {
                Text("Data & privacy")
            } footer: {
                Text("Portico caches read-only profile, attendance, results, fees, and registration snapshots on this device. It never caches passwords, cookies, captcha images, or raw HTML.")
            }

            Section {
                Text("Portico displays portal captcha images untouched. A human must type every code. The app never reads, solves, replays, or outsources a captcha.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                Text("Portico never submits a write form automatically. When you open a portal form, you are in the official portal page.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            } header: {
                Text("Safety")
            }

            if model.liveActionsAllowed {
                Section {
                    Button("Sign out", role: .destructive) {
                        showSignOut = true
                    }
                } header: {
                    Text("Session")
                } footer: {
                    Text("Signing out clears the portal session and cached portal snapshots from this device.")
                }
            }

            Section {
                LabeledContent("Version", value: model.appVersion)
                Text("Portico is an unofficial client and is not affiliated with or endorsed by the Islamic University of Science and Technology.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            } header: {
                Text("About")
            }
        }
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
        .alert(Text("Sign out of Portico?"), isPresented: $showSignOut) {
            Button("Sign out", role: .destructive) {
                Task { await model.signOut() }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This clears the portal session and cached snapshots from this device. It does not change anything on the portal.")
        }
        .alert(Text("Clear cached portal snapshots?"), isPresented: $showClearCache) {
            Button("Clear cache", role: .destructive) {
                model.clearCache()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This removes read-only portal data from this device. Your current portal session is not affected.")
        }
        #if DEBUG
        .alert(Text("Open demo mode?"), isPresented: $showDemoConfirm) {
            Button("Open demo mode") {
                model.enterDemo()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Demo mode uses fictional data and never contacts the portal. Your live session stays available on this device.")
        }
        #endif
    }
}

private extension AppModel {
    /// Release builds have no demo session, so live actions are always available.
    var liveActionsAllowed: Bool {
        #if DEBUG
        !isDemo
        #else
        true
        #endif
    }
}

#Preview {
    NavigationStack {
        ProfileView()
            .environment(AppModel.previewModel())
    }
}
