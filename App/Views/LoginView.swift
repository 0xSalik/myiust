import SwiftUI
import UIKit
import PortalKit

struct LoginView: View {
    @Environment(AppModel.self) private var model

    @State private var registration = ""
    @State private var password = ""
    @State private var captcha = ""
    @State private var remember = false
    @State private var showWebSignIn = false
    @FocusState private var focusedField: Field?

    private enum Field {
        case registration
        case password
        case captcha
    }

    var body: some View {
        Form {
            Section {
                VStack(alignment: .leading, spacing: 10) {
                    Image(systemName: "graduationcap.fill")
                        .font(.system(size: 42))
                        .foregroundStyle(.tint)
                        .accessibilityHidden(true)
                    Text("Campus")
                        .font(.largeTitle.bold())
                    Text("Sign in to your IUST student portal.")
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 8)
            }

            Section {
                TextField("Registration number", text: $registration)
                    .textContentType(.username)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($focusedField, equals: .registration)
                    .submitLabel(.next)
                    .onSubmit { focusedField = .password }
                SecureField("Password", text: $password)
                    .textContentType(.password)
                    .focused($focusedField, equals: .password)
                    .submitLabel(.next)
                    .onSubmit { focusedField = .captcha }
                Toggle("Remember me on this device", isOn: $remember)
            } header: {
                Text("Sign in")
            } footer: {
                Text("Your password is sent only to the official portal. If you choose Remember me, it is stored in this device's Keychain and never in the app's files or logs.")
            }

            Section {
                HStack(alignment: .center, spacing: 16) {
                    captchaImage
                    Spacer(minLength: 8)
                    Button {
                        Task { await model.refreshLoginChallenge() }
                    } label: {
                        Label("New code", systemImage: "arrow.clockwise")
                    }
                    .disabled(model.isLoadingChallenge || model.isLoadingLogin)
                }
                TextField("Characters in the image", text: $captcha)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($focusedField, equals: .captcha)
                    .submitLabel(.go)
                    .onSubmit { submit() }
                    .accessibilityLabel("Portal code")
                    .accessibilityHint("Type the characters exactly as they appear in the image.")
            } header: {
                Text("Portal code")
            } footer: {
                Text("Campus never reads, solves, or remembers the code. Type exactly what you see. Codes are single-use.")
            }

            Section {
                Button {
                    submit()
                } label: {
                    HStack {
                        if model.isLoadingLogin {
                            ProgressView()
                                .controlSize(.small)
                        }
                        Text(model.isLoadingLogin ? "Signing in…" : "Sign in")
                    }
                    .frame(maxWidth: .infinity)
                }
                .disabled(model.isLoadingLogin || model.isLoadingChallenge)

                if let error = model.loginError {
                    Text(error)
                        .font(.footnote)
                        .foregroundStyle(.red)
                        .accessibilityLabel("Sign-in error: \(error)")
                }
            }

            Section {
                Button {
                    showWebSignIn = true
                } label: {
                    Label("Use the portal sign-in page", systemImage: "safari")
                }
                .disabled(model.isLoadingLogin)

                Button {
                    model.enterDemo()
                } label: {
                    Label("Explore with fictional demo data", systemImage: "sparkles")
                }
            } footer: {
                Text("The portal page is a fallback if the native sign-in does not work. Demo mode uses fictional data only and never contacts the portal.")
            }

            Section {
                Text("Campus is an unofficial student client. It is not affiliated with or endorsed by the Islamic University of Science and Technology. The official portal remains the source of truth.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .task {
            await model.prepareLogin()
            if registration.isEmpty { registration = model.rememberedRegistration }
            if password.isEmpty { password = model.rememberedPassword }
            if model.hasRememberedCredentials { remember = true }
        }
        .onChange(of: model.loginChallengeGeneration) { _, _ in
            captcha = ""
            focusedField = model.isDemo ? nil : .captcha
        }
        .sheet(isPresented: $showWebSignIn) {
            WebSignInView()
        }
    }

    @ViewBuilder
    private var captchaImage: some View {
        if let challenge = model.loginChallenge, !model.isDemo {
            if let image = UIImage(data: challenge.captchaImageData) {
                Image(uiImage: image)
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 140, height: 44)
                    .accessibilityLabel("Portal captcha image")
                    .accessibilityHint("Type the characters exactly as shown.")
            } else {
                Label("Image unavailable", systemImage: "photo.badge.exclamationmark")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        } else if model.isLoadingChallenge {
            ProgressView("Loading code…")
                .font(.footnote)
        } else {
            Button("Load code") {
                Task { await model.refreshLoginChallenge() }
            }
        }
    }

    private func submit() {
        guard !model.isLoadingLogin else { return }
        focusedField = nil
        Task {
            _ = await model.signIn(
                registrationNumber: registration,
                password: password,
                captcha: captcha,
                remember: remember
            )
        }
    }
}

#Preview {
    NavigationStack {
        LoginView()
            .environment(AppModel())
    }
}
