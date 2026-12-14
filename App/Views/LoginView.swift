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
    @State private var captchaFocused = false
    @State private var loginAttemptFailed = false
    @State private var tokenHarvester = LoginTokenHarvester()
    @FocusState private var focusedField: Field?

    private enum Field {
        case registration
        case password
    }

    var body: some View {
        Form {
            Section {
                VStack(alignment: .leading, spacing: 10) {
                    Image(systemName: "graduationcap.fill")
                        .font(.system(size: 42))
                        .foregroundStyle(.tint)
                        .accessibilityHidden(true)
                    Text("MyIUST")
                        .font(.largeTitle.bold())
                    Text("Sign in to your IUST student portal.")
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 8)
            }

            Section {
                TextField("Registration number", text: $registration)
                    .textContentType(.username)
                    .keyboardType(.asciiCapable)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($focusedField, equals: .registration)
                    .submitLabel(.next)
                    .onSubmit { focusedField = .password }
                SecureField("Password", text: $password)
                    .textContentType(.password)
                    .keyboardType(.asciiCapable)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($focusedField, equals: .password)
                    .submitLabel(.next)
                    .onSubmit {
                        focusedField = nil
                        captchaFocused = true
                    }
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
                CaptchaCodeField(
                    text: $captcha,
                    isFocused: $captchaFocused,
                    onSubmit: submit
                )
                .frame(minHeight: 24)
            } header: {
                Text("Portal code")
            } footer: {
                Text("MyIUST never reads, solves, or remembers the code. The field uses the regular keyboard locked to ASCII, with autocorrection off, so the code goes in exactly as shown.")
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

                if loginAttemptFailed, model.loginChallenge?.hasBrowserVerification == true {
                    Text("The portal also runs an invisible Google check. MyIUST runs that check in the portal page inside this app right before signing in; your password is not entered there. If sign-in keeps failing, the portal sign-in page below is the other reliable path.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }

            Section {
                Button {
                    showWebSignIn = true
                } label: {
                    Label("Use the portal sign-in page", systemImage: "safari")
                }
                .disabled(model.isLoadingLogin)

                #if DEBUG
                Button {
                    model.enterDemo()
                } label: {
                    Label("Explore with fictional demo data", systemImage: "sparkles")
                }
                #endif
            } footer: {
                #if DEBUG
                Text("The portal page is a fallback if the native sign-in does not work. Demo mode uses fictional data only and never contacts the portal.")
                #else
                Text("The portal page is a fallback if the native sign-in does not work. MyIUST never sees, fills, or submits your password on that page.")
                #endif
            }

            Section {
                Text("MyIUST is an unofficial student client. It is not affiliated with or endorsed by the Islamic University of Science and Technology. The official portal remains the source of truth.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        // The hidden web view below runs the portal page's own invisible
        // Google check at sign-in time, seeded with the native session
        // cookies. It only supplies the generated token; credentials and
        // the image code stay in the native fields above.
        .overlay(alignment: .topLeading) {
            LoginTokenWebView(harvester: tokenHarvester)
                .frame(width: 1, height: 1)
                .opacity(0.01)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
        .task {
            let harvester = tokenHarvester
            model.loginBrowserTokenProvider = { @MainActor in
                await harvester.fetchToken(
                    cookies: await model.portalCookies(),
                    loginURL: model.portalLoginURL
                )
            }
            await model.prepareLogin()
            if registration.isEmpty { registration = model.rememberedRegistration }
            if password.isEmpty { password = model.rememberedPassword }
            if model.hasRememberedCredentials { remember = true }
        }
        .onChange(of: model.loginChallengeGeneration) { _, _ in
            captcha = ""
            focusedField = nil
            captchaFocused = false
        }
        .sheet(isPresented: $showWebSignIn) {
            WebSignInView()
        }
    }

    @ViewBuilder
    private var captchaImage: some View {
        if let challenge = model.loginChallenge, model.showsLiveLoginCaptcha {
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
        captchaFocused = false
        Task {
            let success = await model.signIn(
                registrationNumber: registration,
                password: password,
                captcha: captcha,
                remember: remember
            )
            loginAttemptFailed = !success
        }
    }
}

private extension AppModel {
    /// Release builds never enter demo mode, so the live captcha is always shown.
    var showsLiveLoginCaptcha: Bool {
        #if DEBUG
        !isDemo
        #else
        true
        #endif
    }
}

#Preview {
    NavigationStack {
        LoginView()
            .environment(AppModel())
    }
}
