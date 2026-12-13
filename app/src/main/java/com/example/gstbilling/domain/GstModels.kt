package com.example.gstbilling.domain

import kotlinx.serialization.Serializable

@Serializable
enum class InvoiceType(
    val key: String,
    val label: String,
    val prefix: String,
    val documentTitle: String,
    val defaultShowGst: Boolean,
    val countsAsSale: Boolean,
    val stockSign: Int
) {
    TAX_INVOICE("tax-invoice", "Tax Invoice", "INV", "TAX INVOICE", true, true, -1),
    QUOTATION("quotation", "Quotation", "QUO", "QUOTATION", true, false, 0),
    SALES_ORDER("sales-order", "Sales Order", "SO", "SALES ORDER", true, false, 0),
    PROFORMA("proforma", "Proforma / Estimate", "EST", "PROFORMA INVOICE", true, false, 0),
    BILL_OF_SUPPLY("bill-of-supply", "Bill of Supply (No GST)", "BOS", "BILL OF SUPPLY", false, true, -1),
    COMPOSITION("composition", "Composition (Bill of Supply)", "COMP", "BILL OF SUPPLY", false, true, -1),
    CREDIT_NOTE("credit-note", "Credit Note", "CN", "CREDIT NOTE", true, false, 1),
    DELIVERY_CHALLAN("delivery-challan", "Delivery Challan", "DC", "DELIVERY CHALLAN", false, false, -1),
    EXPORT_INVOICE("export-invoice", "Export Invoice", "EXP", "EXPORT INVOICE", false, true, -1),
    NON_GST_SALE("non-gst-sale", "Non-GST Sale", "NGST", "CASH MEMO / BILL", false, true, -1),
    DEBIT_NOTE("debit-note", "Purchase Return / Debit Note", "DN", "DEBIT NOTE (PURCHASE RETURN)", true, false, -1);

    companion object {
        fun fromKey(key: String?): InvoiceType =
            entries.firstOrNull { it.key == key } ?: TAX_INVOICE
    }
}

@Serializable
data class InvoiceLineItem(
    val id: String = "",
    val productId: String = "",
    val name: String = "",
    val description: String = "",
    val hsn: String = "",
    val quantity: Double = 1.0,
    val unit: String = "Pcs",
    val rate: Double = 0.0,
    val mrp: Double = 0.0,
    val discount: Double = 0.0,
    val discountType: String = "fixed", // "fixed" | "percent"
    val discountBase: String = "net",   // "net" | "unit" | "with-tax"
    val billDiscShare: Double = 0.0,
    val taxPercent: Double = 18.0,
    val cessPercent: Double = 0.0,
    val returnCondition: String = "Good",
    val category: String = "",
    val batchNo: String = "",
    val expiryDate: String = "",
    val serialNo: String = ""
)

@Serializable
data class InvoicePayment(
    val id: String = "",
    val amount: Double = 0.0,
    val date: String = "",
    val mode: String = "bank-transfer", // bank-transfer, upi, cash, cheque, card, other
    val note: String = "",
    val receiptNo: String = "",
    val recordedAt: Long = System.currentTimeMillis(),
    val auto: Boolean = false
)

@Serializable
data class InvoiceOptions(
    val showGst: Boolean = true,
    val taxInclusive: Boolean = false,
    val reverseCharge: Boolean = false,
    val isLut: Boolean = false,
    val lutArn: String = "",
    val showRoundOff: Boolean = true,
    val showHsn: Boolean = true,
    val showDiscount: Boolean = true,
    val showBankDetails: Boolean = true,
    val showUpi: Boolean = true,
    val showTerms: Boolean = true,
    val showNotes: Boolean = true,
    val showAmountWords: Boolean = true,
    val showCess: Boolean = false,
    val showTds: Boolean = false,
    val tdsSection: String = "194J",
    val tdsRate: Double = 10.0,
    val tdsCumulativeThisYear: Double = 0.0,
    val showTcs: Boolean = false,
    val tcsSection: String = "206C(1H)",
    val tcsRate: Double = 0.1,
    val tcsCumulativeThisYear: Double = 0.0,
    val invoiceDiscountValue: Double = 0.0,
    val invoiceDiscountType: String = "fixed", // "fixed" | "percent"
    val invoiceDiscountBeforeGst: Boolean = false,
    val shippingCharges: Double = 0.0,
    val currency: String = "INR",
    val exchangeRate: Double = 1.0
)

@Serializable
data class InvoiceOrderDetails(
    val placeOfSupply: String = "",
    val dueDate: String = "",
    val buyerOrderNo: String = "",
    val vehicleNo: String = "",
    val dispatchDocNo: String = "",
    val dispatchedThrough: String = "",
    val destination: String = "",
    val paymentTerms: String = "",
    val deliveryTerms: String = "",
    // Export Invoice specific fields
    val exportType: String = "WOPAY", // WOPAY (LUT / Bond 0%) | WPAY (With Payment of IGST)
    val shippingBillNo: String = "",
    val shippingBillDate: String = "",
    val portCode: String = "",
    val portOfLoading: String = "",
    val portOfDischarge: String = "",
    val countryOfOrigin: String = "India",
    val countryOfDestination: String = "",
    val incoterms: String = "FOB",
    val vesselFlightNo: String = "",
    val containerNo: String = "",
    val blAwbNo: String = "",
    val iecCode: String = "",
    val adCode: String = "",
    val swiftCode: String = "",
    val grossWeight: String = "",
    val netWeight: String = "",
    val totalPackages: String = "",
    val shippingMarks: String = "",
    val buyerAadharNo: String = "" // Consignee / Buyer Aadhaar or Tax ID No
)

@Serializable
data class ComputedLine(
    val qty: Double,
    val rate: Double,
    val discount: Double,
    val taxPct: Double,
    val cessPct: Double,
    val gross: Double,
    val afterDiscount: Double,
    val taxable: Double,
    val tax: Double,
    val cess: Double
)

@Serializable
data class InvoiceTotals(
    val subtotal: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgst: Double = 0.0,
    val sgst: Double = 0.0,
    val utgst: Double = 0.0,
    val igst: Double = 0.0,
    val cess: Double = 0.0,
    val tcsAmount: Double = 0.0,
    val tdsAmount: Double = 0.0,
    val invoiceDiscountAmount: Double = 0.0,
    val billDiscountBeforeGst: Double = 0.0,
    val shippingCharges: Double = 0.0,
    val roundOff: Double = 0.0,
    val total: Double = 0.0,
    val netReceivable: Double = 0.0,
    val totalTaxAmount: Double = 0.0,
    val isInterstate: Boolean = false,
    val isIntraUt: Boolean = false,
    val taxInclusive: Boolean = false,
    val lutZeroRated: Boolean = false,
    val isReverseCharge: Boolean = false,
    val rcmTaxTotal: Double = 0.0,
    val warnings: List<String> = emptyList(),
    val lines: List<ComputedLine> = emptyList()
)

@Serializable
enum class BillThemeColor(
    val key: String,
    val label: String,
    val primaryHex: String,
    val tintHex: String,
    val waveAccentHex: String
) {
    NAVY("navy", "Navy Blue", "#1E325C", "#E8EEF9", "#C4635C"),
    BLUE("blue", "Royal Blue", "#1D4ED8", "#DBEAFE", "#60A5FA"),
    ORANGE("orange", "Orange", "#C2410C", "#FFEDD5", "#FB923C"),
    RED("red", "Red", "#B91C1C", "#FEE2E2", "#F87171"),
    BLACK("black", "Black", "#18181B", "#F1F5F9", "#71717A"),
    EMERALD("emerald", "Emerald", "#065F46", "#D1FAE5", "#34D399"),
    INDIGO("indigo", "Indigo", "#3730A3", "#E0E7FF", "#818CF8");

    companion object {
        fun fromKey(key: String?): BillThemeColor =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NAVY
    }
}

@Serializable
data class BusinessProfile(
    val id: String = "default",
    val businessName: String = "",
    val address: String = "",
    val state: String = "",
    val country: String = "India",
    val gstin: String = "",
    val pan: String = "",
    val email: String = "",
    val phone: String = "",
    val bankName: String = "",
    val accountNumber: String = "",
    val ifsc: String = "",
    val upiId: String = "",
    val lutArn: String = "",
    val termsDefault: String = "1. Goods once sold will not be taken back.\n2. Interest @ 18% p.a. will be charged if payment is not made within due date.\n3. Subject to local jurisdiction.",
    val isActive: Boolean = true,
    val logoBase64: String = "",
    val signatureBase64: String = "",
    val billThemeColor: String = "navy",
    val bankOpeningBalance: Double = 0.0,
    val iecCode: String = "",
    val adCode: String = "",
    val swiftCode: String = ""
)

@Serializable
data class ClientRecord(
    val id: String = "",
    val name: String = "",
    val gstin: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val state: String = "",
    val country: String = "India",
    val isSez: Boolean = false,
    val creditLimit: Double = 0.0,
    val openingBalance: Double = 0.0,
    val partyType: String = "customer", // customer | supplier | both
    val notes: String = ""
)

@Serializable
data class ProductRecord(
    val id: String = "",
    val kind: String = "goods", // "goods" | "service"
    val name: String = "",
    val description: String = "",
    val hsn: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val mrp: Double = 0.0,
    val taxPercent: Double = 18.0,
    val cessPercent: Double = 0.0,
    val unit: String = "Pcs",
    val stock: Double? = null, // null means untracked or service
    val category: String = "",
    val brand: String = "",
    val batchNo: String = "",
    val mfgDate: String = "",
    val expiryDate: String = "",
    val serialNo: String = "",
    val isManufactured: Boolean = false,
    val isTaxInclusive: Boolean = false, // true = sellingPrice includes GST
    val rawMaterialNotes: String = ""
)

@Serializable
data class RawMaterialItem(
    val id: String = "",
    val finalProductId: String = "",       // Linked manufactured product ID
    val finalProductName: String = "",
    val rawMaterialName: String = "",
    val itemCode: String = "",
    val stock: Double = 0.0,
    val unit: String = "Pcs",
    val purchaseDate: String = "",
    val purchasePrice: Double = 0.0,
    val qtyRequiredPerUnit: Double = 1.0,  // Raw material needed per 1 final product
    val supplierName: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class BillDocument(
    val id: String = "",
    val profileId: String = "default",
    val invoiceNumber: String = "",
    val invoiceType: String = InvoiceType.TAX_INVOICE.key,
    val invoiceDate: String = "",
    val dueDate: String = "",
    val status: String = "unpaid", // unpaid, partial, paid, overdue, cancelled
    val clientId: String = "",
    val clientName: String = "",
    val clientGstin: String = "",
    val clientState: String = "",
    val clientCountry: String = "India",
    val clientAddress: String = "",
    val clientPhone: String = "",
    val clientAadhar: String = "", // Client / Buyer 12-digit Aadhaar Card Number
    val clientIsSez: Boolean = false,
    val items: List<InvoiceLineItem> = emptyList(),
    val packingList: List<PackingBoxItem> = emptyList(),
    val options: InvoiceOptions = InvoiceOptions(),
    val orderDetails: InvoiceOrderDetails = InvoiceOrderDetails(),
    val totals: InvoiceTotals = InvoiceTotals(),
    val payments: List<InvoicePayment> = emptyList(),
    val paidAmount: Double = 0.0,
    val notes: String = "",
    val terms: String = "",
    val stockApplied: Map<String, Double> = emptyMap(),
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val trashedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class PurchaseItem(
    val name: String = "",
    val hsn: String = "",
    val quantity: Double = 1.0,
    val unit: String = "Pcs",
    val rate: Double = 0.0,
    val discount: Double = 0.0,
    val discountType: String = "fixed", // fixed | percent
    val taxPercent: Double = 18.0,
    val cessPercent: Double = 0.0,
    val productId: String = "",
    val category: String = "",
    val batchNo: String = "",
    val expiryDate: String = "",
    val serialNo: String = "",
    val isRawMaterial: Boolean = false
)

@Serializable
data class PurchaseRecord(
    val id: String = "",
    val profileId: String = "default",
    val purchaseType: String = "purchase", // purchase | debit_note (Purchase Return)
    val originalInvoiceRef: String = "",
    val date: String = "",
    val isPartyPurchase: Boolean = true,
    val partyId: String = "",
    val supplierName: String = "",
    val supplierGstin: String = "",
    val supplierPhone: String = "",
    val supplierState: String = "",
    val supplierAddress: String = "",
    val invoiceNumber: String = "",
    val voucherNumber: String = "",
    val items: List<PurchaseItem> = emptyList(),
    val interstate: Boolean = false,
    val reverseCharge: Boolean = false,
    val applyRoundOff: Boolean = false,
    val taxableAmount: Double = 0.0,
    val totalTax: Double = 0.0,
    val cessAmount: Double = 0.0,
    val tcsAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paymentStatus: String = "Unpaid", // Unpaid, Partial, Paid
    val paidAmount: Double = 0.0,
    val paymentMode: String = "bank-transfer",
    val tdsSection: String = "",
    val tdsRate: Double = 0.0,
    val tdsAmount: Double = 0.0,
    val note: String = "",
    val stockApplied: Map<String, Double> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class ExpenseRecord(
    val id: String = "",
    val profileId: String = "default",
    val date: String = "",
    val description: String = "",
    val category: String = "Other",
    val itrHead: String = "business", // business, salary, depreciation, notDeductible
    val amount: Double = 0.0,
    val gstAmount: Double = 0.0,
    val gstPercent: Double = 0.0,
    val interstate: Boolean = false,
    val vendorName: String = "",
    val vendorGstin: String = "",
    val invoiceNo: String = "",
    val paymentMode: String = "Bank Transfer",
    val paymentStatus: String = "paid", // paid, partial, unpaid
    val paidAmount: Double = 0.0,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class ReceiptRecord(
    val id: String = "",
    val profileId: String = "default",
    val receiptNo: String = "",
    val date: String = "",
    val clientName: String = "",
    val clientPhone: String = "",
    val clientAddress: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val amount: Double = 0.0,
    val paymentMode: String = "bank-transfer",
    val referenceNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class CashBookEntry(
    val id: String = "",
    val profileId: String = "default",
    val date: String = "",
    val type: String = "in", // "in" | "out"
    val amount: Double = 0.0,
    val name: String = "",
    val category: String = "",
    val note: String = "",
    val source: String = "manual", // manual, invoice, receipt, expense, purchase
    val account: String = "cash",  // cash | bank
    val readOnly: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class RecurringTemplate(
    val id: String = "",
    val profileId: String = "default",
    val clientName: String = "",
    val clientState: String = "",
    val clientGstin: String = "",
    val clientAddress: String = "",
    val invoiceType: String = InvoiceType.TAX_INVOICE.key,
    val frequency: String = "monthly", // weekly, monthly, quarterly, yearly
    val interval: Int = 1,
    val nextDate: String = "",
    val active: Boolean = true,
    val items: List<InvoiceLineItem> = emptyList(),
    val notes: String = "",
    val totalAmount: Double = 0.0,
    val occurrencesGenerated: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class InvoiceNumberSettings(
    val format: String = "branded", // branded | sequential
    val brandPrefix: String = "",
    val nonGstPrefix: String = "NGST",
    val separator: String = "/",    // / | - | #
    val showFinYear: Boolean = true,
    val startNumber: Int = 1,
    val padDigits: Int = 4
)

@Serializable
data class StockAlertSettings(
    val enabled: Boolean = true,
    val threshold: Int = 5
)

@Serializable
data class PackingBoxItem(
    val id: String = "",
    val boxNumber: String = "",          // e.g. "Box 1", "Bag 1-5", "Carton #01"
    val packageType: String = "Box",     // Box | Bag | Carton | Pallet | Crate | Drum
    val itemDescription: String = "",
    val quantity: Double = 1.0,
    val unit: String = "Pcs",
    val netWeightKg: Double = 0.0,
    val grossWeightKg: Double = 0.0,
    val dimensions: String = ""          // optional L x W x H cm
)

@Serializable
enum class UserRole(val label: String) {
    ADMIN("Admin / Owner"),
    MANAGER("Manager"),
    USER("Staff User")
}

@Serializable
data class UserPermissions(
    val canCreateBills: Boolean = true,
    val canEditBills: Boolean = true,
    val canDeleteBills: Boolean = false,
    val canViewExportInvoices: Boolean = true,
    val canManageClientsProducts: Boolean = true,
    val canManagePurchasesExpenses: Boolean = true,
    val canViewCashAndBank: Boolean = false,
    val canViewProfitAndLoss: Boolean = false,
    val canViewGstAndReports: Boolean = true,
    val canManageSettings: Boolean = false
) {
    companion object {
        fun fullAdmin() = UserPermissions(
            canCreateBills = true,
            canEditBills = true,
            canDeleteBills = true,
            canViewExportInvoices = true,
            canManageClientsProducts = true,
            canManagePurchasesExpenses = true,
            canViewCashAndBank = true,
            canViewProfitAndLoss = true,
            canViewGstAndReports = true,
            canManageSettings = true
        )

        fun defaultManager() = UserPermissions(
            canCreateBills = true,
            canEditBills = true,
            canDeleteBills = true,
            canViewExportInvoices = true,
            canManageClientsProducts = true,
            canManagePurchasesExpenses = true,
            canViewCashAndBank = true,
            canViewProfitAndLoss = false,
            canViewGstAndReports = true,
            canManageSettings = false
        )

        fun defaultStaff() = UserPermissions(
            canCreateBills = true,
            canEditBills = true,
            canDeleteBills = false,
            canViewExportInvoices = true,
            canManageClientsProducts = true,
            canManagePurchasesExpenses = true,
            canViewCashAndBank = false,
            canViewProfitAndLoss = false,
            canViewGstAndReports = true,
            canManageSettings = false
        )
    }
}

@Serializable
data class CommissionSlab(
    val id: String = "",
    val minAmount: Double = 0.0,
    val maxAmount: Double? = null, // null = no upper cap
    val percent: Double = 0.0
)

@Serializable
data class AppUser(
    val id: String = "",
    val displayName: String = "",
    val username: String = "",
    val aadharNumber: String = "", // Aadhaar card number
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val role: UserRole = UserRole.USER,
    val permissions: UserPermissions = UserPermissions.defaultStaff(),
    val commissionSlabs: List<CommissionSlab> = emptyList(),
    val commissionMode: String = "flat_slab", // "flat_slab" | "progressive"
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectivePermissions: UserPermissions
        get() = when (role) {
            UserRole.ADMIN -> UserPermissions.fullAdmin()
            UserRole.MANAGER -> permissions.copy(
                canCreateBills = true,
                canEditBills = true,
                canDeleteBills = true,
                canViewCashAndBank = true
            )
            UserRole.USER -> permissions
        }
}

@Serializable
data class CloudSyncSettings(
    val enabled: Boolean = false,
    val serverUrl: String = "",
    val workspaceId: String = "default-workspace",
    val apiKey: String = "",
    val autoSyncOnChanges: Boolean = true,
    val lastSyncedAt: Long = 0L,
    val lastSyncedRevision: Long = 0L,
    val lastSyncMessage: String = ""
)

@Serializable
data class BackupBundle(
    val version: String = "2.0.0-crm-android",
    val revision: Long = 0L,
    val exportedAt: Long = System.currentTimeMillis(),
    val lastModifiedBy: String = "",
    val profiles: List<BusinessProfile> = emptyList(),
    val bills: List<BillDocument> = emptyList(),
    val clients: List<ClientRecord> = emptyList(),
    val products: List<ProductRecord> = emptyList(),
    val purchases: List<PurchaseRecord> = emptyList(),
    val expenses: List<ExpenseRecord> = emptyList(),
    val receipts: List<ReceiptRecord> = emptyList(),
    val cashEntries: List<CashBookEntry> = emptyList(),
    val recurring: List<RecurringTemplate> = emptyList(),
    val users: List<AppUser> = emptyList(),
    val rawMaterials: List<RawMaterialItem> = emptyList(),
    val deletedIds: Map<String, Long> = emptyMap(),
    val numberSettings: InvoiceNumberSettings = InvoiceNumberSettings(),
    val stockAlertSettings: StockAlertSettings = StockAlertSettings()
)

