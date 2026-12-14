import SwiftUI
import UIKit

/// A captcha field backed by the normal system keyboard.
///
/// The early versions of this field used a plain SwiftUI text field and
/// people typing with a non-English keyboard active got non-ASCII
/// characters (and autocorrected ones) into the code, so the portal
/// rejected it. A custom on-screen keypad was built to dodge that, at the
/// cost of an unfamiliar keyboard everywhere.
///
/// The system keyboard stays, with the actual problem fixed at the field
/// level instead:
/// - `.asciiCapable` asks iOS for an ASCII keyboard whatever language is
///   active, so letters and digits come out as typed.
/// - Autocapitalization, autocorrection, smart quotes/dashes and spell
///   checking are off, so nothing rewrites the code.
/// - Editing keeps only printable ASCII characters, so a stray character
///   from a hardware keyboard or an IME cannot slip through.
struct CaptchaCodeField: UIViewRepresentable {
    @Binding var text: String
    @Binding var isFocused: Bool
    var placeholder = "Characters in the image"
    var onSubmit: (() -> Void)?

    /// Portal codes are short; 16 leaves generous room without a cap that
    /// could ever truncate a real code.
    static let maximumLength = 16

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> UITextField {
        let field = UITextField()
        field.delegate = context.coordinator
        field.placeholder = placeholder
        field.borderStyle = .none
        field.backgroundColor = .clear
        field.font = .preferredFont(forTextStyle: .body)
        field.adjustsFontForContentSizeCategory = true
        field.textColor = .label
        field.tintColor = .tintColor
        field.keyboardType = .asciiCapable
        field.autocapitalizationType = .none
        field.autocorrectionType = .no
        field.spellCheckingType = .no
        field.smartQuotesType = .no
        field.smartDashesType = .no
        field.smartInsertDeleteType = .no
        field.textContentType = nil
        field.returnKeyType = .go
        field.clearButtonMode = .whileEditing
        field.accessibilityLabel = "Portal code"
        field.accessibilityHint = "Type the characters exactly as they appear in the image."
        field.accessibilityIdentifier = "captcha.code"

        let toolbar = UIToolbar(frame: CGRect(x: 0, y: 0, width: 0, height: 44))
        toolbar.items = [
            UIBarButtonItem(systemItem: .flexibleSpace),
            UIBarButtonItem(title: "Done", style: .done, target: context.coordinator, action: #selector(Coordinator.done))
        ]
        toolbar.sizeToFit()
        field.inputAccessoryView = toolbar

        field.addTarget(
            context.coordinator,
            action: #selector(Coordinator.textChanged(_:)),
            for: .editingChanged
        )
        context.coordinator.field = field
        return field
    }

    func updateUIView(_ field: UITextField, context: Context) {
        context.coordinator.parent = self
        if field.text != text {
            field.text = text
        }
        guard field.isFirstResponder != isFocused else { return }
        let shouldFocus = isFocused
        DispatchQueue.main.async {
            guard field.window != nil else { return }
            if shouldFocus {
                field.becomeFirstResponder()
            } else {
                field.resignFirstResponder()
            }
        }
    }

    /// Printable ASCII only: the portal code alphabet, with no spaces and
    /// nothing a non-English IME or autocorrection could substitute.
    static func sanitized(_ value: String) -> String {
        String(value.filter { $0.isASCII && !$0.isWhitespace }.prefix(maximumLength))
    }

    @MainActor
    final class Coordinator: NSObject, UITextFieldDelegate {
        var parent: CaptchaCodeField
        weak var field: UITextField?

        init(_ parent: CaptchaCodeField) {
            self.parent = parent
        }

        @objc func textChanged(_ field: UITextField) {
            let cleaned = CaptchaCodeField.sanitized(field.text ?? "")
            if field.text != cleaned {
                field.text = cleaned
                field.selectedTextRange = field.textRange(
                    from: field.endOfDocument,
                    to: field.endOfDocument
                )
            }
            parent.text = cleaned
        }

        @objc func done() {
            parent.isFocused = false
            field?.resignFirstResponder()
        }

        func textFieldDidBeginEditing(_ textField: UITextField) {
            if !parent.isFocused { parent.isFocused = true }
        }

        func textFieldDidEndEditing(_ textField: UITextField) {
            if parent.isFocused { parent.isFocused = false }
        }

        func textFieldShouldReturn(_ textField: UITextField) -> Bool {
            parent.isFocused = false
            textField.resignFirstResponder()
            parent.onSubmit?()
            return false
        }
    }
}
