import SwiftUI
import UIKit

/// A captcha field with a fixed ASCII keypad. Captcha entry must not depend on
/// the device's active keyboard language, hardware-keyboard shortcuts, or
/// autocorrection. The field still accepts paste and a physical keyboard.
struct CaptchaCodeField: UIViewRepresentable {
    @Binding var text: String
    @Binding var isFocused: Bool
    var placeholder = "Characters in the image"
    var onSubmit: (() -> Void)?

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
        field.accessibilityHint = "Type the characters exactly as they appear in the image. The on-screen keypad is always ASCII."
        field.accessibilityIdentifier = "captcha.code"

        let keyboard = CaptchaKeyboardView()
        keyboard.onInsert = { [weak field] character in
            field?.insertText(character)
        }
        keyboard.onDelete = { [weak field] in
            field?.deleteBackward()
        }
        field.inputView = keyboard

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

    @MainActor
    final class Coordinator: NSObject, UITextFieldDelegate {
        var parent: CaptchaCodeField
        weak var field: UITextField?

        init(_ parent: CaptchaCodeField) {
            self.parent = parent
        }

        @objc func textChanged(_ field: UITextField) {
            parent.text = field.text ?? ""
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

/// A deliberately small ASCII keypad. It is an input view rather than a
/// replacement for the text field, so paste, selection, and hardware keyboards
/// continue to work.
@MainActor
final class CaptchaKeyboardView: UIInputView {
    var onInsert: ((String) -> Void)?
    var onDelete: (() -> Void)?

    private var isUppercase = true
    private var letterButtons: [UIButton] = []
    private let shiftButton = UIButton(type: .system)

    init() {
        super.init(frame: CGRect(x: 0, y: 0, width: 0, height: 230), inputViewStyle: .keyboard)
        allowsSelfSizing = true
        setup()
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    private func setup() {
        let rows = [
            ["1", "2", "3", "4", "5", "6", "7", "8", "9", "0"],
            ["Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"],
            ["A", "S", "D", "F", "G", "H", "J", "K", "L"],
            ["Z", "X", "C", "V", "B", "N", "M"]
        ]

        let stack = UIStackView()
        stack.axis = .vertical
        stack.spacing = 5
        stack.translatesAutoresizingMaskIntoConstraints = false
        addSubview(stack)

        for (index, row) in rows.enumerated() {
            let rowStack = UIStackView()
            rowStack.axis = .horizontal
            rowStack.spacing = 5
            rowStack.distribution = .fillEqually

            if index == rows.count - 1 {
                configureShiftButton()
                rowStack.addArrangedSubview(shiftButton)
            }

            for title in row {
                let button = keyButton(title: title, accessibilityLabel: title)
                if title.count == 1, title.first?.isLetter == true {
                    letterButtons.append(button)
                }
                button.addAction(
                    UIAction { [weak self] _ in self?.insert(title) },
                    for: .touchUpInside
                )
                rowStack.addArrangedSubview(button)
            }

            if index == rows.count - 1 {
                let delete = keyButton(title: "⌫", accessibilityLabel: "Backspace")
                delete.addAction(
                    UIAction { [weak self] _ in self?.onDelete?() },
                    for: .touchUpInside
                )
                rowStack.addArrangedSubview(delete)
            }

            stack.addArrangedSubview(rowStack)
        }

        NSLayoutConstraint.activate([
            stack.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 6),
            stack.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -6),
            stack.topAnchor.constraint(equalTo: topAnchor, constant: 6),
            stack.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -6)
        ])
        updateLetterTitles()
    }

    private func configureShiftButton() {
        shiftButton.setTitle("⇧", for: .normal)
        shiftButton.titleLabel?.font = .preferredFont(forTextStyle: .title3)
        shiftButton.setTitleColor(.label, for: .normal)
        shiftButton.backgroundColor = .tertiarySystemFill
        shiftButton.layer.cornerRadius = 6
        shiftButton.accessibilityLabel = "Shift"
        shiftButton.accessibilityHint = "Switches the letter keys between uppercase and lowercase."
        shiftButton.addAction(
            UIAction { [weak self] _ in
                guard let self else { return }
                isUppercase.toggle()
                updateLetterTitles()
                UIAccessibility.post(notification: .announcement, argument: isUppercase ? "Uppercase" : "Lowercase")
            },
            for: .touchUpInside
        )
    }

    private func keyButton(title: String, accessibilityLabel: String) -> UIButton {
        let button = UIButton(type: .system)
        button.setTitle(title, for: .normal)
        button.titleLabel?.font = .preferredFont(forTextStyle: .title3)
        button.titleLabel?.adjustsFontForContentSizeCategory = true
        button.setTitleColor(.label, for: .normal)
        button.backgroundColor = .secondarySystemFill
        button.layer.cornerRadius = 6
        button.accessibilityLabel = accessibilityLabel
        return button
    }

    private func updateLetterTitles() {
        for button in letterButtons {
            guard let current = button.title(for: .normal) else { continue }
            let title = isUppercase ? current.uppercased() : current.lowercased()
            button.setTitle(title, for: .normal)
        }
        shiftButton.accessibilityValue = isUppercase ? "Uppercase" : "Lowercase"
    }

    private func insert(_ character: String) {
        let value = isUppercase ? character.uppercased() : character.lowercased()
        onInsert?(value)
    }
}
