import SwiftUI
import UIKit
import PortalKit

/// Human-in-the-loop captcha entry. The image is displayed exactly as the
/// portal sent it; no OCR, no automatic solving, and no replay.
struct CaptchaEntryView: View {
    let challenge: CaptchaChallenge
    let isDemo: Bool
    let isSubmitting: Bool
    let errorMessage: String?
    let onSubmit: (String) async -> Void
    let onRefresh: () async -> Void
    let onCancel: () -> Void

    @State private var code = ""
    @State private var isRefreshing = false
    @State private var codeFocused = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    #if DEBUG
                    if isDemo {
                        demoPlaceholder
                    } else {
                        challengeImage
                    }
                    #else
                    challengeImage
                    #endif
                } header: {
                    Text("Portal code")
                } footer: {
                    Text("Portico forwards this image untouched. Type the characters exactly as you see them. The code is single-use and is never stored.")
                }

                if let context = challenge.contextLabel {
                    Section {
                        Text(context)
                            .foregroundStyle(.secondary)
                    }
                }

                Section {
                    CaptchaCodeField(
                        text: $code,
                        isFocused: $codeFocused,
                        onSubmit: submit
                    )
                    .frame(minHeight: 24)
                } footer: {
                    Text("The ASCII keypad below the field is always available. It avoids device keyboard languages, autocorrection, and simulator hardware-keyboard shortcuts.")
                }

                Section {
                    if let message = errorMessage {
                        Label(message, systemImage: "exclamationmark.triangle")
                            .font(.footnote)
                            .foregroundStyle(.red)
                    }

                    Button {
                        submit()
                    } label: {
                        HStack {
                            if isSubmitting {
                                ProgressView()
                                    .controlSize(.small)
                            }
                            Text(isSubmitting ? "Checking with the portal…" : "Continue")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .disabled(isSubmitting || isRefreshing || code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                    Button {
                        refresh()
                    } label: {
                        HStack {
                            if isRefreshing {
                                ProgressView()
                                    .controlSize(.small)
                            }
                            Label("New code", systemImage: "arrow.clockwise")
                        }
                    }
                    .disabled(isSubmitting || isRefreshing)
                } footer: {
                    Text("If the image is hard to read, request a new code. Never share or automate a portal captcha.")
                }
            }
            .navigationTitle(challenge.purpose.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel", action: onCancel)
                        .disabled(isSubmitting)
                }
            }
            .interactiveDismissDisabled(isSubmitting)
            .task {
                if !isDemo { codeFocused = true }
            }
        }
    }

    @ViewBuilder
    private var challengeImage: some View {
        if let image = UIImage(data: challenge.imageData) {
            Image(uiImage: image)
                .interpolation(.none)
                .resizable()
                .scaledToFit()
                .frame(maxWidth: 320, maxHeight: 110)
                .frame(maxWidth: .infinity, alignment: .center)
                .accessibilityLabel("\(challenge.purpose.title) captcha image from the portal")
                .accessibilityHint("Type the characters exactly as shown.")
        } else {
            Label("The portal image could not be displayed. Request a new code.", systemImage: "photo.badge.exclamationmark")
                .font(.footnote)
                .foregroundStyle(.secondary)
        }
    }

    private var demoPlaceholder: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Demo code", systemImage: "sparkles")
                .font(.headline)
            Text("This is a fictional demo placeholder, not a real captcha. Any non-empty code works.")
                .font(.footnote)
                .foregroundStyle(.secondary)
            Text("DEMO")
                .font(.system(.title2, design: .monospaced).bold())
                .tracking(4)
                .accessibilityLabel("Demo code placeholder, D E M O")
        }
        .accessibilityElement(children: .combine)
    }

    private func submit() {
        let trimmed = code.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isSubmitting, !isRefreshing else { return }
        codeFocused = false
        Task { await onSubmit(trimmed) }
    }

    private func refresh() {
        guard !isSubmitting, !isRefreshing else { return }
        isRefreshing = true
        Task {
            await onRefresh()
            isRefreshing = false
            code = ""
        }
    }
}
