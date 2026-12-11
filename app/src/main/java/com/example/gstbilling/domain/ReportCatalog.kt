package com.example.gstbilling.domain

enum class ReportCategory(val label: String) {
    TRANSACTIONS("Transactions & Financial"),
    PARTY("Party Reports"),
    STOCK("Stock / Item Reports"),
    STATUS("Business Status"),
    TAXES("Taxes & GST")
}

enum class ReportId(
    val title: String,
    val subtitle: String,
    val category: ReportCategory,
    val supportsPartyFilter: Boolean = false,
    val supportsItemFilter: Boolean = false,
    val supportsJsonExport: Boolean = false
) {
    // Transactions & Financial
    GSTR1_MONTHLY("GSTR-1 Report", "Monthly/period B2B, B2CL, B2CS, Exports, CDNR & HSN", ReportCategory.TRANSACTIONS, supportsJsonExport = true),
    SALE_REPORT("Sale Report", "All sales invoices, taxable value, GST & totals", ReportCategory.TRANSACTIONS),
    PURCHASE_REPORT("Purchase Report", "Party & non-party purchases with ITC & payment status", ReportCategory.TRANSACTIONS),
    DAY_BOOK("Day Book Report", "Chronological daily register of all inflows & outflows", ReportCategory.TRANSACTIONS),
    ALL_TRANSACTIONS("All Transactions", "Unified register of sales, purchases, expenses, receipts & cash", ReportCategory.TRANSACTIONS),
    PROFIT_LOSS("Profit & Loss", "Revenue, COGS/Purchases, operating expenses & net profit", ReportCategory.TRANSACTIONS),
    BALANCE_SHEET("Balance Sheet", "Assets, liabilities, receivables, payables, stock & equity", ReportCategory.TRANSACTIONS),

    // Party Reports
    PARTY_STATEMENT("Party Statement", "Date-wise ledger with debit, credit & running balance", ReportCategory.PARTY, supportsPartyFilter = true),
    PARTY_PROFIT_LOSS("Party Profit & Loss", "Sales, cost & estimated margin per party", ReportCategory.PARTY),
    ALL_PARTIES("All Parties Report", "All customers & suppliers with receivable/payable balances", ReportCategory.PARTY),
    SALE_PURCHASE_BY_PARTY("Sale / Purchase by Party", "Combined sales & purchase volume by party", ReportCategory.PARTY),

    // Stock / Item Reports
    STOCK_SUMMARY("Stock Summary Report", "Current stock quantity, purchase/sale price & stock value", ReportCategory.STOCK),
    ITEM_BY_PARTY("Item Report by Party", "Item-wise quantity & amount sold/purchased per party", ReportCategory.STOCK, supportsPartyFilter = true),
    ITEM_PROFIT_LOSS("Item Wise Profit & Loss", "Sales value vs purchase cost & margin per item", ReportCategory.STOCK),
    LOW_STOCK_SUMMARY("Low Stock Summary Report", "Items at or below your low-stock alert threshold", ReportCategory.STOCK),
    ITEM_DETAIL("Item Detail Report", "Date-wise inward & outward transaction log for items", ReportCategory.STOCK, supportsItemFilter = true),
    STOCK_DETAIL("Stock Detail Report", "Opening, inward, outward & closing quantity and valuation", ReportCategory.STOCK),
    SALE_PURCHASE_BY_CATEGORY("Sale/Purchase By Item Category", "Sales & purchase totals grouped by item category", ReportCategory.STOCK),
    STOCK_SUMMARY_BY_CATEGORY("Stock Summary By Item Category", "Total stock quantity & valuation by item category", ReportCategory.STOCK),
    ITEM_BATCH("Item Batch Report", "Batch numbers, manufacturing & expiry dates with stock", ReportCategory.STOCK),
    ITEM_SERIAL("Item Serial Report", "Serial numbers tracked across catalog, purchases & sales", ReportCategory.STOCK),
    ITEM_WISE_DISCOUNT("Item Wise Discount", "Total line-item discounts given across invoices", ReportCategory.STOCK),
    MANUFACTURING_REPORT("Manufacturing Report", "Manufactured / finished goods output & BOM summary", ReportCategory.STOCK),
    CONSUMPTION_REPORT("Consumption Report", "Raw material purchases & stock consumption tracking", ReportCategory.STOCK),

    // Business Status
    BANK_STATEMENT("Bank Statement", "Bank, UPI, cheque & card inflows/outflows with running balance", ReportCategory.STATUS),
    DISCOUNT_REPORT("Discount Report", "Invoice-level & item-level discounts across sales & purchases", ReportCategory.STATUS),

    // Taxes
    GST_REPORT("GST Report", "Output GST vs Input ITC & net GST payable summary", ReportCategory.TAXES),
    GST_RATE_REPORT("GST Rate Report", "Tax slab breakdown (0%, 5%, 12%, 18%, 28%, 40%)", ReportCategory.TAXES),
    FORM_27EQ("Form No. 27EQ", "TCS collected statement with buyer GSTIN/PAN & section", ReportCategory.TAXES),
    TCS_RECEIVABLE("TCS Receivable", "TCS paid on purchases eligible for credit", ReportCategory.TAXES),
    TDS_PAYABLE("TDS Payable", "TDS deducted on purchase bills payable to government", ReportCategory.TAXES),
    TDS_RECEIVABLE("TDS Receivable", "TDS deducted by customers on sales invoices (Form 26AS)", ReportCategory.TAXES)
}

data class ReportInput(
    val profile: BusinessProfile,
    val bills: List<BillDocument>,
    val purchases: List<PurchaseRecord>,
    val expenses: List<ExpenseRecord>,
    val receipts: List<ReceiptRecord>,
    val cashEntries: List<CashBookEntry>,
    val clients: List<ClientRecord>,
    val products: List<ProductRecord>,
    val stockAlertThreshold: Int,
    val fromDate: String,
    val toDate: String,
    val periodLabel: String,
    val selectedParty: String = "",
    val selectedItem: String = ""
)
