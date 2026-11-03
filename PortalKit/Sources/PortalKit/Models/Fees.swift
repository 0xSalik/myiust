import Foundation

public struct FeeReceipt: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String { receiptNumber }
    public var receiptNumber: String
    public var type: String
    public var amount: Double
    public var amountText: String
    public var date: String
    public var status: String
    /// Name of the ASP.NET submit input that opens this receipt.
    public var printFieldName: String?

    public init(
        receiptNumber: String,
        type: String,
        amount: Double,
        amountText: String,
        date: String,
        status: String,
        printFieldName: String? = nil
    ) {
        self.receiptNumber = receiptNumber
        self.type = type
        self.amount = amount
        self.amountText = amountText
        self.date = date
        self.status = status
        self.printFieldName = printFieldName
    }
}

public struct FeeStatement: Codable, Sendable, Equatable {
    public var balanceText: String
    public var isClear: Bool
    public var receipts: [FeeReceipt]
    public var lastUpdated: Date

    public init(balanceText: String, isClear: Bool, receipts: [FeeReceipt], lastUpdated: Date = .now) {
        self.balanceText = balanceText
        self.isClear = isClear
        self.receipts = receipts
        self.lastUpdated = lastUpdated
    }

    public var totalPaid: Double {
        receipts.filter { $0.status.lowercased() == "paid" }.reduce(0) { $0 + $1.amount }
    }
}

public struct ReceiptDetail: Codable, Sendable, Equatable {
    public var receiptNumber: String
    public var registrationNumber: String
    public var name: String
    public var parentage: String
    public var batch: String
    public var programme: String
    public var contact: String
    public var dated: String
    public var depositedAmount: String
    public var depositedDate: String
    public var transactionNumber: String
    public var bankReferenceNumber: String
    public var paymentMode: String
    public var paymentStatus: String
    public var accountNumber: String?
    public var lastUpdated: Date

    public init(
        receiptNumber: String,
        registrationNumber: String,
        name: String,
        parentage: String,
        batch: String,
        programme: String,
        contact: String,
        dated: String,
        depositedAmount: String,
        depositedDate: String,
        transactionNumber: String,
        bankReferenceNumber: String,
        paymentMode: String,
        paymentStatus: String,
        accountNumber: String? = nil,
        lastUpdated: Date = .now
    ) {
        self.receiptNumber = receiptNumber
        self.registrationNumber = registrationNumber
        self.name = name
        self.parentage = parentage
        self.batch = batch
        self.programme = programme
        self.contact = contact
        self.dated = dated
        self.depositedAmount = depositedAmount
        self.depositedDate = depositedDate
        self.transactionNumber = transactionNumber
        self.bankReferenceNumber = bankReferenceNumber
        self.paymentMode = paymentMode
        self.paymentStatus = paymentStatus
        self.accountNumber = accountNumber
        self.lastUpdated = lastUpdated
    }
}
