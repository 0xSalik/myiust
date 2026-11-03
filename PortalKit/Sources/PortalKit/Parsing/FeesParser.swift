import Foundation
import SwiftSoup

public enum FeesParser {
    public static func parseStatement(html: String, balanceText: String? = nil) throws -> FeeStatement {
        let document = try DOM.document(html)
        let table = DOM.byID(document, "cphMain_grdPayment")
        var receipts: [FeeReceipt] = []

        if let table {
            let rows = DOM.directRows(table)
            let headerRow = rows.first { !DOM.select($0, "th").isEmpty }
            let headers = headerRow.map { DOM.cellTexts($0).map { $0.lowercased() } } ?? []
            func index(_ needle: String, fallback: Int) -> Int {
                headers.firstIndex { $0.contains(needle) } ?? fallback
            }
            let numberIndex = index("receipt no", fallback: 1)
            let typeIndex = index("type of fee", fallback: 2)
            let amountIndex = index("amount", fallback: 3)
            let dateIndex = index("dated", fallback: 4)
            let statusIndex = index("status", fallback: 5)

            for row in rows where row !== headerRow {
                let cells = DOM.cellTexts(row)
                let minimum = max(numberIndex, max(amountIndex, max(dateIndex, statusIndex)))
                guard cells.count > minimum else { continue }
                let receiptNumber = cells[numberIndex]
                guard !receiptNumber.isEmpty, DOM.number(receiptNumber) != nil else { continue }
                let printInput = DOM.select(row, "input[type=submit]").first {
                    DOM.attr($0, "name").lowercased().contains("print")
                }
                let amountText = cells[amountIndex]
                receipts.append(
                    FeeReceipt(
                        receiptNumber: receiptNumber,
                        type: typeIndex < cells.count ? cells[typeIndex] : "",
                        amount: DOM.number(amountText) ?? 0,
                        amountText: amountText,
                        date: dateIndex < cells.count ? cells[dateIndex] : "",
                        status: statusIndex < cells.count ? cells[statusIndex] : "",
                        printFieldName: printInput.map { DOM.attr($0, "name") }
                    )
                )
            }
        }

        let balance = DOM.normalized(balanceText ?? "")
        let isClear = balance.isEmpty
            || balance.lowercased().contains("no dues")
            || (DOM.number(balance) ?? 0) <= 0

        guard !receipts.isEmpty || !balance.isEmpty else {
            throw PortalError.parse(page: "fees", reason: "receipt table")
        }

        return FeeStatement(
            balanceText: balance.isEmpty ? "Not published" : balance,
            isClear: isClear,
            receipts: receipts
        )
    }

    public static func parseReceiptDetail(html: String) throws -> ReceiptDetail {
        let document = try DOM.document(html)
        let values = labelValuePairs(in: document)

        func value(_ labels: [String]) -> String {
            for label in labels {
                if let value = values[label.lowercased()] { return value }
            }
            return ""
        }

        let receiptValue = value(["receipt number"])
        let receiptNumber: String
        let receiptType: String
        if let separator = receiptValue.range(of: " - ") {
            receiptNumber = String(receiptValue[..<separator.lowerBound]).trimmingCharacters(in: .whitespacesAndNewlines)
            receiptType = String(receiptValue[separator.upperBound...]).trimmingCharacters(in: .whitespacesAndNewlines)
        } else {
            receiptNumber = receiptValue
            receiptType = ""
        }

        guard !receiptNumber.isEmpty else {
            throw PortalError.parse(page: "receipt", reason: "receipt number")
        }

        return ReceiptDetail(
            receiptNumber: receiptNumber,
            registrationNumber: value(["registration number"]),
            name: value(["name"]),
            parentage: value(["parentage"]),
            batch: value(["batch"]),
            programme: value(["programme"]),
            contact: value(["contact"]),
            dated: value(["dated"]),
            depositedAmount: value(["deposited amount"]),
            depositedDate: value(["deposited date"]),
            transactionNumber: value(["transaction number"]),
            bankReferenceNumber: value(["bank reference number"]),
            paymentMode: value(["payment mode"]),
            paymentStatus: value(["payment status"]),
            accountNumber: value(["account no", "account number"]).nilIfEmpty
        )
    }

    private static func labelValuePairs(in document: Document) -> [String: String] {
        var result: [String: String] = [:]
        for row in DOM.select(document, "table tr") {
            let cells = DOM.select(row, "td, th")
            guard cells.count >= 2 else { continue }
            var index = 0
            while index + 1 < cells.count {
                let label = DOM.normalized(DOM.text(cells[index])).lowercased()
                let value = DOM.normalized(DOM.text(cells[index + 1]))
                if !label.isEmpty, !value.isEmpty {
                    result[label] = value
                }
                index += 2
            }
        }
        return result
    }
}

private extension String {
    var nilIfEmpty: String? { isEmpty ? nil : self }
}
