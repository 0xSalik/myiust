import SwiftUI
import PortalKit

struct FeesView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        Group {
            if let fees = model.fees {
                feesList(fees)
            } else if model.isLoadingFees {
                ProgressView("Loading fees and receipts…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if let error = model.feesError {
                ContentUnavailableView {
                    Label("Fees unavailable", systemImage: "wifi.exclamationmark")
                } description: {
                    Text(error)
                } actions: {
                    Button("Try again") {
                        Task { await model.loadFees(force: true) }
                    }
                }
            } else {
                ProgressView("Loading fees and receipts…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .navigationTitle("Fees & receipts")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button {
                    Task { await model.loadFees(force: true) }
                } label: {
                    if model.isLoadingFees {
                        ProgressView()
                            .controlSize(.small)
                            .accessibilityLabel("Refreshing fees")
                    } else {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                }
                .disabled(model.isLoadingFees)
            }
        }
        .task { await model.loadFeesIfNeeded() }
    }

    private func feesList(_ fees: FeeStatement) -> some View {
        List {
            Section {
                VStack(alignment: .leading, spacing: 8) {
                    Text(fees.balanceText)
                        .font(.title2.bold())
                    if fees.isClear {
                        Label("No dues pending", systemImage: "checkmark.circle.fill")
                            .font(.subheadline)
                            .foregroundStyle(.green)
                    } else {
                        Label("Dues may be pending", systemImage: "exclamationmark.triangle.fill")
                            .font(.subheadline)
                            .foregroundStyle(.red)
                    }
                    Text("Receipts shown as published by the portal. Portico does not pay, print, or submit fees.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 4)
            }

            Section {
                if fees.receipts.isEmpty {
                    Text("No fee receipts were published.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(fees.receipts) { receipt in
                        NavigationLink {
                            ReceiptDetailView(receipt: receipt)
                        } label: {
                            FeeReceiptRow(receipt: receipt)
                        }
                    }
                }
            } header: {
                Text("Receipts")
            } footer: {
                if !fees.receipts.isEmpty {
                    Text("Open a receipt for its read-only details. To print an official copy, use the portal's own print flow.")
                }
            }

            Section {
                Text("If a payment or balance differs from the official portal, the portal and the university accounts office are authoritative.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .refreshable { await model.loadFees(force: true) }
    }
}

struct FeeReceiptRow: View {
    let receipt: FeeReceipt

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(receipt.type)
                    .font(.headline)
                Spacer()
                Text(receipt.amountText)
                    .font(.headline)
                    .monospacedDigit()
            }
            HStack {
                Text(receipt.receiptNumber)
                Text("·")
                Text(receipt.date)
                Spacer()
                Text(receipt.status)
            }
            .font(.caption)
            .foregroundStyle(.secondary)
        }
        .padding(.vertical, 2)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(receipt.type), \(receipt.amountText), \(receipt.date), \(receipt.status)")
    }
}

struct ReceiptDetailView: View {
    @Environment(AppModel.self) private var model
    let receipt: FeeReceipt

    @State private var detail: ReceiptDetail?
    @State private var isLoading = false
    @State private var errorMessage: String?

    var body: some View {
        Group {
            if let detail {
                detailList(detail)
            } else if isLoading {
                ProgressView("Reading the official receipt…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if let errorMessage {
                ContentUnavailableView {
                    Label("Receipt unavailable", systemImage: "doc.text.magnifyingglass")
                } description: {
                    Text(errorMessage)
                } actions: {
                    Button("Try again") { Task { await load() } }
                }
            } else {
                ProgressView()
                    .task { await load() }
            }
        }
        .navigationTitle(receipt.receiptNumber)
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
    }

    private func detailList(_ detail: ReceiptDetail) -> some View {
        List {
            Section {
                LabeledContent("Receipt", value: detail.receiptNumber)
                LabeledContent("Status", value: detail.paymentStatus)
                LabeledContent("Amount", value: detail.depositedAmount)
                LabeledContent("Deposited", value: detail.depositedDate)
                LabeledContent("Payment mode", value: detail.paymentMode)
            } header: {
                Text("Payment")
            }

            Section {
                LabeledContent("Name", value: detail.name)
                LabeledContent("Registration", value: detail.registrationNumber)
                LabeledContent("Programme", value: detail.programme)
                LabeledContent("Batch", value: detail.batch)
                if !detail.contact.isEmpty {
                    LabeledContent("Contact", value: detail.contact)
                }
            } header: {
                Text("Student")
            }

            Section {
                if !detail.transactionNumber.isEmpty {
                    LabeledContent("Transaction", value: detail.transactionNumber)
                }
                if !detail.bankReferenceNumber.isEmpty {
                    LabeledContent("Bank reference", value: detail.bankReferenceNumber)
                }
                if let accountNumber = detail.accountNumber, !accountNumber.isEmpty {
                    LabeledContent("Account", value: accountNumber)
                }
                if !detail.dated.isEmpty {
                    LabeledContent("Dated", value: detail.dated)
                }
            } header: {
                Text("Reference")
            }

            Section {
                ShareLink(item: shareText(detail)) {
                    Label("Share receipt details", systemImage: "square.and.arrow.up")
                }
            }

            Section {
                Text("This is a read-only view. Portico cannot print, download, or submit a payment form. Use the official portal for an official printed receipt.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private func shareText(_ detail: ReceiptDetail) -> String {
        var lines = [
            "Fee receipt",
            "Receipt: \(detail.receiptNumber)",
            "Amount: \(detail.depositedAmount)",
            "Deposited: \(detail.depositedDate)",
            "Mode: \(detail.paymentMode)",
            "Status: \(detail.paymentStatus)"
        ]
        if !detail.transactionNumber.isEmpty {
            lines.append("Transaction: \(detail.transactionNumber)")
        }
        if !detail.bankReferenceNumber.isEmpty {
            lines.append("Bank reference: \(detail.bankReferenceNumber)")
        }
        return lines.joined(separator: "\n")
    }

    private func load() async {
        guard !isLoading, detail == nil else { return }
        isLoading = true
        errorMessage = nil
        defer { isLoading = false }
        if let loaded = await model.receiptDetail(receipt) {
            detail = loaded
        } else {
            errorMessage = model.receiptError ?? "The portal did not return this receipt."
        }
    }
}

#Preview {
    NavigationStack {
        FeesView()
            .environment(AppModel.previewModel())
    }
}
