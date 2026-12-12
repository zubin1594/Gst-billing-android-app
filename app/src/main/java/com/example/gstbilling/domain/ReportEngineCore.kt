package com.example.gstbilling.domain

import com.example.gstbilling.utils.ReportExportPayload
import com.example.gstbilling.utils.ReportSheet
import kotlin.math.abs

object ReportEngine {

    fun buildReport(id: ReportId, input: ReportInput): ReportExportPayload {
        return when (id.category) {
            ReportCategory.STOCK -> ReportEngineStock.buildStockReport(id, input)
            else -> when (id) {
                ReportId.GSTR1_MONTHLY -> buildGstr1Report(input)
                ReportId.SALE_REPORT -> buildSaleReport(input)
                ReportId.PURCHASE_REPORT -> buildPurchaseReport(input)
                ReportId.DAY_BOOK -> buildDayBookReport(input)
                ReportId.ALL_TRANSACTIONS -> buildAllTransactionsReport(input)
                ReportId.PROFIT_LOSS -> buildProfitLossReport(input)
                ReportId.BALANCE_SHEET -> buildBalanceSheetReport(input)
                ReportId.PARTY_STATEMENT -> buildPartyStatement(input)
                ReportId.PARTY_PROFIT_LOSS -> buildPartyProfitLoss(input)
                ReportId.ALL_PARTIES -> buildAllPartiesReport(input)
                ReportId.SALE_PURCHASE_BY_PARTY -> buildSalePurchaseByParty(input)
                ReportId.BANK_STATEMENT -> buildBankStatement(input)
                ReportId.DISCOUNT_REPORT -> buildDiscountReport(input)
                ReportId.GST_REPORT -> buildGstReport(input)
                ReportId.GST_RATE_REPORT -> buildGstRateReport(input)
                ReportId.FORM_27EQ -> buildForm27EqReport(input)
                ReportId.TCS_RECEIVABLE -> buildTcsReceivableReport(input)
                ReportId.TDS_PAYABLE -> buildTdsPayableReport(input)
                ReportId.TDS_RECEIVABLE -> buildTdsReceivableReport(input)
                else -> buildSaleReport(input)
            }
        }
    }

    internal fun inRange(date: String, from: String, to: String): Boolean {
        if (date.isBlank()) return false
        val d = date.take(10)
        return (from.isBlank() || d >= from) && (to.isBlank() || d <= to)
    }

    internal fun fmt(v: Double): String = GstEngine.formatCurrency(v)
    internal fun num(v: Double): String = String.format("%.2f", GstEngine.r2(v))
    internal fun inrAmount(b: BillDocument, raw: Double): Double {
        val fx = if (b.options.currency != "INR" && b.options.exchangeRate > 0) b.options.exchangeRate else 1.0
        return GstEngine.r2(raw * fx)
    }

    // 1. GSTR-1 Monthly / Period Report (Multi-sheet XLS + PDF)
    fun buildGstr1Report(input: ReportInput): ReportExportPayload {
        val scopedBills = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) }
        val g1 = GstEngine.buildGstr1Summary(scopedBills)
        val totalTax = GstEngine.r2(g1.totalIgst + g1.totalCgst + g1.totalSgst + g1.totalCess)

        val summaryRows = listOf(
            listOf("4A, 4B, 6B, 6C — B2B Invoices", g1.b2bBills.size.toString(), num(g1.b2bBills.sumOf { inrAmount(it, it.totals.taxableAmount) }), num(g1.b2bBills.sumOf { inrAmount(it, it.totals.igst) }), num(g1.b2bBills.sumOf { inrAmount(it, it.totals.cgst) }), num(g1.b2bBills.sumOf { inrAmount(it, it.totals.sgst + it.totals.utgst) }), num(g1.b2bBills.sumOf { inrAmount(it, it.totals.total) })),
            listOf("5A — B2CL (> ₹1L Inter-state)", g1.b2clBills.size.toString(), num(g1.b2clBills.sumOf { inrAmount(it, it.totals.taxableAmount) }), num(g1.b2clBills.sumOf { inrAmount(it, it.totals.igst) }), "0.00", "0.00", num(g1.b2clBills.sumOf { inrAmount(it, it.totals.total) })),
            listOf("7 — B2CS (Small / Unregistered)", g1.b2csBills.size.toString(), num(g1.b2csBills.sumOf { inrAmount(it, it.totals.taxableAmount) }), num(g1.b2csBills.sumOf { inrAmount(it, it.totals.igst) }), num(g1.b2csBills.sumOf { inrAmount(it, it.totals.cgst) }), num(g1.b2csBills.sumOf { inrAmount(it, it.totals.sgst + it.totals.utgst) }), num(g1.b2csBills.sumOf { inrAmount(it, it.totals.total) })),
            listOf("6A — Exports (WPAY / LUT WOPAY)", g1.exportBills.size.toString(), num(g1.exportBills.sumOf { inrAmount(it, it.totals.taxableAmount) }), num(g1.exportBills.sumOf { inrAmount(it, it.totals.igst) }), "0.00", "0.00", num(g1.exportBills.sumOf { inrAmount(it, it.totals.total) })),
            listOf("9B — Credit Notes (CDNR/CDNUR)", g1.creditNotes.size.toString(), num(-g1.creditNotes.sumOf { inrAmount(it, it.totals.taxableAmount) }), num(-g1.creditNotes.sumOf { inrAmount(it, it.totals.igst) }), num(-g1.creditNotes.sumOf { inrAmount(it, it.totals.cgst) }), num(-g1.creditNotes.sumOf { inrAmount(it, it.totals.sgst + it.totals.utgst) }), num(-g1.creditNotes.sumOf { inrAmount(it, it.totals.total) }))
        )

        val b2bSheet = ReportSheet(
            sheetName = "B2B",
            columns = listOf("GSTIN", "Party Name", "Invoice No", "Date", "Place of Supply", "Taxable", "IGST", "CGST", "SGST", "Total"),
            rows = g1.b2bBills.map { b ->
                listOf(b.clientGstin, b.clientName, b.invoiceNumber, b.invoiceDate, b.orderDetails.placeOfSupply.ifBlank { b.clientState }, num(inrAmount(b, b.totals.taxableAmount)), num(inrAmount(b, b.totals.igst)), num(inrAmount(b, b.totals.cgst)), num(inrAmount(b, b.totals.sgst + b.totals.utgst)), num(inrAmount(b, b.totals.total)))
            }
        )
        val b2csSheet = ReportSheet(
            sheetName = "B2CS_B2CL",
            columns = listOf("Table", "Party Name", "Invoice No", "Date", "State", "Taxable", "IGST", "CGST", "SGST", "Total"),
            rows = (g1.b2clBills.map { "B2CL" to it } + g1.b2csBills.map { "B2CS" to it }).map { (tbl, b) ->
                listOf(tbl, b.clientName.ifBlank { "Walk-in" }, b.invoiceNumber, b.invoiceDate, b.orderDetails.placeOfSupply.ifBlank { b.clientState }, num(inrAmount(b, b.totals.taxableAmount)), num(inrAmount(b, b.totals.igst)), num(inrAmount(b, b.totals.cgst)), num(inrAmount(b, b.totals.sgst + b.totals.utgst)), num(inrAmount(b, b.totals.total)))
            }
        )
        val expSheet = ReportSheet(
            sheetName = "Exports_6A",
            columns = listOf("Export Type", "Invoice No", "Date", "Buyer", "Country", "Port Code", "Shipping Bill", "Currency", "Taxable (INR)", "IGST (INR)", "Total (INR)"),
            rows = g1.exportBills.map { b ->
                val expType = if (b.options.isLut || b.orderDetails.exportType == "WOPAY") "WOPAY" else "WPAY"
                listOf(expType, b.invoiceNumber, b.invoiceDate, b.clientName, b.orderDetails.countryOfDestination.ifBlank { b.clientCountry }, b.orderDetails.portCode, b.orderDetails.shippingBillNo, b.options.currency, num(inrAmount(b, b.totals.taxableAmount)), num(inrAmount(b, b.totals.igst)), num(inrAmount(b, b.totals.total)))
            }
        )
        val hsnSheet = ReportSheet(
            sheetName = "HSN_Table12",
            columns = listOf("HSN/SAC", "Description", "UQC", "Rate%", "Qty", "Taxable", "IGST", "CGST", "SGST", "Cess", "Total"),
            rows = g1.hsnRows.map { h ->
                listOf(h.hsn, h.description, h.uqc, num(h.rate), num(h.qty), num(h.taxable), num(h.igst), num(h.cgst), num(h.sgst), num(h.cess), num(h.totalValue))
            }
        )

        return ReportExportPayload(
            title = "GSTR-1 Summary",
            subtitle = "Outward Supplies Return",
            periodLabel = input.periodLabel,
            fileBaseName = "GSTR1_${input.periodLabel}",
            summaryMetrics = listOf(
                "Total Taxable" to fmt(g1.totalTaxable),
                "Output GST" to fmt(totalTax),
                "B2B Bills" to g1.b2bBills.size.toString(),
                "Exports" to g1.exportBills.size.toString()
            ),
            columns = listOf("GSTR-1 Section", "Count", "Taxable", "IGST", "CGST", "SGST", "Invoice Value"),
            rows = summaryRows,
            footerRow = listOf("NET TOTAL", (g1.b2bBills.size + g1.b2clBills.size + g1.b2csBills.size + g1.exportBills.size + g1.creditNotes.size).toString(), num(g1.totalTaxable), num(g1.totalIgst), num(g1.totalCgst), num(g1.totalSgst), num(g1.totalTaxable + totalTax)),
            extraSheets = listOf(b2bSheet, b2csSheet, expSheet, hsnSheet)
        )
    }

    // 2. Sale Report
    private fun buildSaleReport(input: ReportInput): ReportExportPayload {
        val sales = input.bills
            .filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }
            .sortedByDescending { it.invoiceDate }
        val totalTaxable = sales.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.taxableAmount) }
        val totalGst = sales.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.totalTaxAmount) }
        val totalNet = sales.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.total) }
        val totalPaid = sales.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.paidAmount) }

        return ReportExportPayload(
            title = "Sale Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Sale_Report_${input.periodLabel}",
            summaryMetrics = listOf("Bills" to sales.size.toString(), "Taxable" to fmt(totalTaxable), "GST" to fmt(totalGst), "Net Sales" to fmt(totalNet)),
            columns = listOf("Date", "Invoice No", "Type", "Party", "Taxable", "GST", "Total", "Paid", "Status"),
            rows = sales.map { b ->
                val s = GstEngine.salesSign(b)
                listOf(b.invoiceDate, b.invoiceNumber, InvoiceType.fromKey(b.invoiceType).label, b.clientName.ifBlank { "Walk-in" }, num(s * inrAmount(b, b.totals.taxableAmount)), num(s * inrAmount(b, b.totals.totalTaxAmount)), num(s * inrAmount(b, b.totals.total)), num(s * inrAmount(b, b.paidAmount)), b.status.uppercase())
            },
            footerRow = listOf("TOTAL", "${sales.size} bills", "", "", num(totalTaxable), num(totalGst), num(totalNet), num(totalPaid), "")
        )
    }

    // 3. Purchase Report
    private fun buildPurchaseReport(input: ReportInput): ReportExportPayload {
        val list = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.sortedByDescending { it.date }
        val taxable = list.sumOf { it.taxableAmount }
        val gst = list.sumOf { it.totalTax + it.cessAmount }
        val total = list.sumOf { it.totalAmount }
        val paid = list.sumOf { it.paidAmount }

        return ReportExportPayload(
            title = "Purchase Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Purchase_Report_${input.periodLabel}",
            summaryMetrics = listOf("Bills" to list.size.toString(), "Taxable" to fmt(taxable), "Input ITC" to fmt(gst), "Total" to fmt(total)),
            columns = listOf("Date", "Bill No", "Mode", "Supplier", "GSTIN", "Taxable", "GST/ITC", "Total", "Status"),
            rows = list.map { p ->
                listOf(p.date, p.invoiceNumber.ifBlank { "—" }, if (p.isPartyPurchase) "Party" else "Non-Party", p.supplierName, p.supplierGstin.ifBlank { "—" }, num(p.taxableAmount), num(p.totalTax + p.cessAmount), num(p.totalAmount), p.paymentStatus)
            },
            footerRow = listOf("TOTAL", "${list.size} bills", "", "", "", num(taxable), num(gst), num(total), "Paid ${fmt(paid)}")
        )
    }

    // 4. Day Book Report
    private fun buildDayBookReport(input: ReportInput): ReportExportPayload {
        data class Entry(val date: String, val type: String, val ref: String, val party: String, val moneyIn: Double, val moneyOut: Double, val mode: String)
        val entries = mutableListOf<Entry>()

        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" }.forEach { b ->
            val amt = inrAmount(b, b.totals.total)
            if (b.invoiceType == InvoiceType.CREDIT_NOTE.key) {
                entries += Entry(b.invoiceDate, "Credit Note", b.invoiceNumber, b.clientName, 0.0, amt, "Ledger")
            } else if (InvoiceType.fromKey(b.invoiceType).countsAsSale) {
                entries += Entry(b.invoiceDate, InvoiceType.fromKey(b.invoiceType).label, b.invoiceNumber, b.clientName, amt, 0.0, b.status)
            }
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            entries += Entry(p.date, if (p.isPartyPurchase) "Purchase" else "Non-Party Purchase", p.invoiceNumber, p.supplierName, 0.0, p.totalAmount, GstEngine.paymentModeLabel(p.paymentMode))
        }
        input.expenses.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { e ->
            entries += Entry(e.date, "Expense (${e.category})", e.invoiceNo, e.vendorName.ifBlank { e.description }, 0.0, e.amount, e.paymentMode)
        }
        input.receipts.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { r ->
            entries += Entry(r.date, "Receipt", r.receiptNo, r.clientName, r.amount, 0.0, GstEngine.paymentModeLabel(r.paymentMode))
        }
        input.cashEntries.filter { !it.readOnly && inRange(it.date, input.fromDate, input.toDate) }.forEach { c ->
            entries += Entry(c.date, "Cash ${c.type.uppercase()}", c.category, c.name, if (c.type == "in") c.amount else 0.0, if (c.type == "out") c.amount else 0.0, "Cash")
        }

        val sorted = entries.sortedByDescending { it.date }
        val totalIn = sorted.sumOf { it.moneyIn }
        val totalOut = sorted.sumOf { it.moneyOut }
        return ReportExportPayload(
            title = "Day Book Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Day_Book_${input.periodLabel}",
            summaryMetrics = listOf("Entries" to sorted.size.toString(), "Total In / Sales" to fmt(totalIn), "Total Out / Costs" to fmt(totalOut), "Net Flow" to fmt(totalIn - totalOut)),
            columns = listOf("Date", "Type", "Ref No", "Party / Details", "In / Credit", "Out / Debit", "Mode/Status"),
            rows = sorted.map { listOf(it.date, it.type, it.ref.ifBlank { "—" }, it.party.ifBlank { "—" }, num(it.moneyIn), num(it.moneyOut), it.mode) },
            footerRow = listOf("TOTAL", "${sorted.size} rows", "", "", num(totalIn), num(totalOut), fmt(totalIn - totalOut))
        )
    }

    // 5. All Transactions
    private fun buildAllTransactionsReport(input: ReportInput): ReportExportPayload {
        val base = buildDayBookReport(input)
        return base.copy(
            title = "All Transactions",
            fileBaseName = "All_Transactions_${input.periodLabel}"
        )
    }

    // 6. Profit & Loss
    private fun buildProfitLossReport(input: ReportInput): ReportExportPayload {
        val scopedBills = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }
        val scopedPurchases = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }
        val scopedExpenses = input.expenses.filter { inRange(it.date, input.fromDate, input.toDate) }

        val salesRev = GstEngine.r2(scopedBills.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.taxableAmount) })
        val totalDiscounts = GstEngine.r2(scopedBills.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.totalDiscount + it.totals.invoiceDiscountAmount) })
        val purchaseCost = GstEngine.r2(scopedPurchases.sumOf { it.taxableAmount })
        val grossProfit = GstEngine.r2(salesRev - purchaseCost)
        val expByCat = scopedExpenses.groupBy { it.category.ifBlank { "Other" } }
            .mapValues { (_, list) -> GstEngine.r2(list.sumOf { (it.amount - it.gstAmount).coerceAtLeast(0.0) }) }
        val totalExp = GstEngine.r2(expByCat.values.sum())
        val netProfit = GstEngine.r2(grossProfit - totalExp)
        val stockVal = GstEngine.r2(input.products.filter { it.kind != "service" && it.stock != null }.sumOf { (it.stock ?: 0.0) * (if (it.purchasePrice > 0) it.purchasePrice else it.sellingPrice) })

        val rows = buildList {
            add(listOf("Income", "Sales Revenue (Excl. GST)", num(salesRev)))
            add(listOf("Income", "Discounts Allowed (Memo)", num(totalDiscounts)))
            add(listOf("Direct Cost", "Purchases (Excl. GST)", num(-purchaseCost)))
            add(listOf("Summary", "Gross Profit", num(grossProfit)))
            expByCat.forEach { (cat, amt) -> add(listOf("Operating Expense", cat, num(-amt))) }
            add(listOf("Summary", "Total Operating Expenses", num(-totalExp)))
            add(listOf("Inventory Memo", "Closing Stock Valuation", num(stockVal)))
        }
        return ReportExportPayload(
            title = "Profit & Loss Statement",
            periodLabel = input.periodLabel,
            fileBaseName = "Profit_Loss_${input.periodLabel}",
            summaryMetrics = listOf("Sales Revenue" to fmt(salesRev), "Purchases" to fmt(purchaseCost), "Expenses" to fmt(totalExp), "Net Profit" to fmt(netProfit)),
            columns = listOf("Head", "Particulars", "Amount (INR)"),
            rows = rows,
            footerRow = listOf("NET RESULT", if (netProfit >= 0) "NET PROFIT" else "NET LOSS", num(netProfit))
        )
    }

    // 7. Balance Sheet
    private fun buildBalanceSheetReport(input: ReportInput): ReportExportPayload {
        val billsUpTo = input.bills.filter { (input.toDate.isBlank() || it.invoiceDate <= input.toDate) && it.status != "cancelled" }
        val purchasesUpTo = input.purchases.filter { input.toDate.isBlank() || it.date <= input.toDate }
        val expensesUpTo = input.expenses.filter { input.toDate.isBlank() || it.date <= input.toDate }

        val receivables = GstEngine.r2(billsUpTo.filter { GstEngine.salesSign(it) > 0 }.sumOf { (inrAmount(it, GstEngine.amountDue(it)) - inrAmount(it, it.paidAmount)).coerceAtLeast(0.0) })
        val payables = GstEngine.r2(purchasesUpTo.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0.0) } + expensesUpTo.filter { it.paymentStatus != "paid" }.sumOf { (it.amount - it.paidAmount).coerceAtLeast(0.0) })
        val closingStock = GstEngine.r2(input.products.filter { it.kind != "service" && it.stock != null }.sumOf { (it.stock ?: 0.0) * (if (it.purchasePrice > 0) it.purchasePrice else it.sellingPrice) })
        val cashBal = GstEngine.r2(input.cashEntries.filter { it.account != "bank" && (input.toDate.isBlank() || it.date <= input.toDate) }.sumOf { if (it.type == "in") it.amount else -it.amount })
        val manualBankNet = input.cashEntries.filter { !it.readOnly && it.account == "bank" && (input.toDate.isBlank() || it.date <= input.toDate) }.sumOf { if (it.type == "in") it.amount else -it.amount }
        val bankIn = billsUpTo.flatMap { b -> b.payments.filter { GstEngine.isBankMode(it.mode) }.map { inrAmount(b, it.amount) } }.sum()
        val bankOut = purchasesUpTo.filter { GstEngine.isBankMode(it.paymentMode) }.sumOf { it.paidAmount } + expensesUpTo.filter { GstEngine.isBankMode(it.paymentMode) && it.paymentStatus != "unpaid" }.sumOf { if (it.paymentStatus == "partial" && it.paidAmount > 0) it.paidAmount else it.amount }
        val bankBal = GstEngine.r2(input.profile.bankOpeningBalance + manualBankNet + bankIn - bankOut)
        val tdsReceivable = GstEngine.r2(billsUpTo.sumOf { inrAmount(it, it.totals.tdsAmount) })
        val tcsReceivable = GstEngine.r2(purchasesUpTo.sumOf { it.tcsAmount })
        val outputGst = GstEngine.r2(billsUpTo.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.totalTaxAmount) })
        val inputItc = GstEngine.r2(purchasesUpTo.sumOf { it.totalTax + it.cessAmount } + expensesUpTo.sumOf { it.gstAmount })
        val netGstLiability = GstEngine.r2((outputGst - inputItc).coerceAtLeast(0.0))
        val inputGstAsset = GstEngine.r2((inputItc - outputGst).coerceAtLeast(0.0))
        val tdsPayable = GstEngine.r2(purchasesUpTo.sumOf { it.tdsAmount })
        val tcsPayable = GstEngine.r2(billsUpTo.sumOf { inrAmount(it, it.totals.tcsAmount) })

        val totalAssets = GstEngine.r2(cashBal + bankBal + receivables + closingStock + tdsReceivable + tcsReceivable + inputGstAsset)
        val totalLiabilities = GstEngine.r2(payables + netGstLiability + tdsPayable + tcsPayable)
        val ownerEquity = GstEngine.r2(totalAssets - totalLiabilities)

        val rows = listOf(
            listOf("Asset", "Cash in Hand", num(cashBal)),
            listOf("Asset", "Bank Balances (Net)", num(bankBal)),
            listOf("Asset", "Accounts Receivable (Sundry Debtors)", num(receivables)),
            listOf("Asset", "Closing Inventory / Stock", num(closingStock)),
            listOf("Asset", "Input GST Credit (Excess ITC)", num(inputGstAsset)),
            listOf("Asset", "TDS & TCS Receivable", num(tdsReceivable + tcsReceivable)),
            listOf("Liability", "Accounts Payable (Sundry Creditors)", num(payables)),
            listOf("Liability", "Net GST Payable", num(netGstLiability)),
            listOf("Liability", "TDS Payable & TCS Payable", num(tdsPayable + tcsPayable)),
            listOf("Equity", "Owner's Capital & Retained Earnings", num(ownerEquity))
        )
        return ReportExportPayload(
            title = "Balance Sheet",
            periodLabel = "As of ${input.toDate.ifBlank { GstEngine.localToday() }}",
            fileBaseName = "Balance_Sheet_${input.periodLabel}",
            summaryMetrics = listOf("Total Assets" to fmt(totalAssets), "Total Liabilities" to fmt(totalLiabilities), "Net Worth / Equity" to fmt(ownerEquity)),
            columns = listOf("Section", "Account Head", "Amount (INR)"),
            rows = rows,
            footerRow = listOf("BALANCE", "Assets = Liabilities + Equity", num(totalAssets))
        )
    }

    // 8. Party Statement
    private fun buildPartyStatement(input: ReportInput): ReportExportPayload {
        val partyName = input.selectedParty.trim()
        data class LedgerRow(val date: String, val ref: String, val type: String, val party: String, val debit: Double, val credit: Double)
        val list = mutableListOf<LedgerRow>()

        val matchParty = { name: String -> partyName.isBlank() || name.equals(partyName, ignoreCase = true) }

        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" && matchParty(it.clientName) }.forEach { b ->
            val amt = inrAmount(b, b.totals.total)
            if (b.invoiceType == InvoiceType.CREDIT_NOTE.key) {
                list += LedgerRow(b.invoiceDate, b.invoiceNumber, "Credit Note", b.clientName, 0.0, amt)
            } else if (InvoiceType.fromKey(b.invoiceType).countsAsSale) {
                list += LedgerRow(b.invoiceDate, b.invoiceNumber, "Sale Invoice", b.clientName, amt, 0.0)
            }
            b.payments.filter { inRange(it.date.ifBlank { b.invoiceDate }, input.fromDate, input.toDate) }.forEach { p ->
                list += LedgerRow(p.date.ifBlank { b.invoiceDate }, p.receiptNo.ifBlank { b.invoiceNumber }, "Payment Received (${GstEngine.paymentModeLabel(p.mode)})", b.clientName, 0.0, inrAmount(b, p.amount))
            }
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) && matchParty(it.supplierName) }.forEach { p ->
            list += LedgerRow(p.date, p.invoiceNumber.ifBlank { "PUR" }, "Purchase Bill", p.supplierName, 0.0, p.totalAmount)
            if (p.paidAmount > 0) {
                list += LedgerRow(p.date, p.invoiceNumber.ifBlank { "PUR" }, "Purchase Payment", p.supplierName, p.paidAmount, 0.0)
            }
        }

        val sorted = list.sortedBy { it.date }
        var running = if (partyName.isNotBlank()) input.clients.firstOrNull { it.name.equals(partyName, true) }?.openingBalance ?: 0.0 else 0.0
        val rows = sorted.map { r ->
            running = GstEngine.r2(running + r.debit - r.credit)
            listOf(r.date, r.ref, r.type, r.party, num(r.debit), num(r.credit), num(running))
        }
        val totDr = sorted.sumOf { it.debit }
        val totCr = sorted.sumOf { it.credit }
        return ReportExportPayload(
            title = if (partyName.isBlank()) "Party Statement (All)" else "Party Statement: $partyName",
            periodLabel = input.periodLabel,
            fileBaseName = "Party_Statement_${partyName.ifBlank { "All" }}_${input.periodLabel}",
            summaryMetrics = listOf("Total Debit" to fmt(totDr), "Total Credit" to fmt(totCr), "Closing Balance" to fmt(running)),
            columns = listOf("Date", "Ref No", "Particulars", "Party", "Debit", "Credit", "Balance"),
            rows = rows,
            footerRow = listOf("TOTAL", "", "${sorted.size} entries", partyName.ifBlank { "All" }, num(totDr), num(totCr), num(running))
        )
    }

    // 9. Party Profit & Loss
    private fun buildPartyProfitLoss(input: ReportInput): ReportExportPayload {
        val prodCostMap = input.products.associate { it.id to it.purchasePrice }
        val prodNameCostMap = input.products.associate { it.name.lowercase() to it.purchasePrice }
        val scopedBills = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }

        val byParty = scopedBills.groupBy { it.clientName.ifBlank { "Walk-in Customer" } }
        val rows = byParty.map { (party, list) ->
            val sales = GstEngine.r2(list.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.taxableAmount) })
            val estCost = GstEngine.r2(list.sumOf { b ->
                val sign = GstEngine.salesSign(b)
                b.items.sumOf { it ->
                    val unitCost = prodCostMap[it.productId] ?: prodNameCostMap[it.name.lowercase()] ?: 0.0
                    sign * it.quantity * unitCost
                }
            })
            val profit = GstEngine.r2(sales - estCost)
            val margin = if (sales > 0) GstEngine.r2(profit * 100.0 / sales) else 0.0
            Triple(party, listOf(party, list.size.toString(), num(sales), num(estCost), num(profit), "${num(margin)}%"), profit)
        }.sortedByDescending { it.third }

        val totSales = scopedBills.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.taxableAmount) }
        val totProfit = rows.sumOf { it.third }
        return ReportExportPayload(
            title = "Party Profit & Loss",
            periodLabel = input.periodLabel,
            fileBaseName = "Party_Profit_Loss_${input.periodLabel}",
            summaryMetrics = listOf("Parties" to rows.size.toString(), "Total Sales" to fmt(totSales), "Est. Profit" to fmt(totProfit)),
            columns = listOf("Party Name", "Invoices", "Sale Value", "Est. Cost", "Profit / Loss", "Margin %"),
            rows = rows.map { it.second },
            footerRow = listOf("TOTAL", scopedBills.size.toString(), num(totSales), num(totSales - totProfit), num(totProfit), "")
        )
    }

    // 10. All Parties Report
    private fun buildAllPartiesReport(input: ReportInput): ReportExportPayload {
        val partyNames = (input.clients.map { it.name } + input.bills.map { it.clientName } + input.purchases.map { it.supplierName })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()

        var totRec = 0.0; var totPay = 0.0
        val rows = partyNames.map { name ->
            val cli = input.clients.firstOrNull { it.name.equals(name, true) }
            val rec = GstEngine.r2(input.bills.filter { it.clientName.equals(name, true) && GstEngine.salesSign(it) > 0 }.sumOf { (inrAmount(it, GstEngine.amountDue(it)) - inrAmount(it, it.paidAmount)).coerceAtLeast(0.0) })
            val pay = GstEngine.r2(input.purchases.filter { it.supplierName.equals(name, true) }.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0.0) })
            val net = GstEngine.r2((cli?.openingBalance ?: 0.0) + rec - pay)
            totRec += rec; totPay += pay
            listOf(name, cli?.gstin.orEmpty().ifBlank { "—" }, cli?.phone.orEmpty().ifBlank { "—" }, cli?.state.orEmpty().ifBlank { "—" }, num(rec), num(pay), num(net))
        }
        return ReportExportPayload(
            title = "All Parties Report",
            periodLabel = input.periodLabel,
            fileBaseName = "All_Parties_${input.periodLabel}",
            summaryMetrics = listOf("Total Parties" to rows.size.toString(), "Total Receivable" to fmt(totRec), "Total Payable" to fmt(totPay)),
            columns = listOf("Party Name", "GSTIN", "Phone", "State", "Receivable", "Payable", "Net Balance"),
            rows = rows,
            footerRow = listOf("TOTAL", "${rows.size} parties", "", "", num(totRec), num(totPay), num(totRec - totPay))
        )
    }

    // 11. Sale / Purchase by Party
    private fun buildSalePurchaseByParty(input: ReportInput): ReportExportPayload {
        val scopedBills = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }
        val scopedPurchases = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }
        val parties = (scopedBills.map { it.clientName.ifBlank { "Walk-in" } } + scopedPurchases.map { it.supplierName.ifBlank { "Non-Party" } }).distinct().sorted()

        var totSale = 0.0; var totPur = 0.0
        val rows = parties.map { p ->
            val sBills = scopedBills.filter { it.clientName.ifBlank { "Walk-in" }.equals(p, true) }
            val pBills = scopedPurchases.filter { it.supplierName.ifBlank { "Non-Party" }.equals(p, true) }
            val saleAmt = GstEngine.r2(sBills.sumOf { GstEngine.salesSign(it) * inrAmount(it, it.totals.total) })
            val purAmt = GstEngine.r2(pBills.sumOf { it.totalAmount })
            totSale += saleAmt; totPur += purAmt
            listOf(p, sBills.size.toString(), num(saleAmt), pBills.size.toString(), num(purAmt), num(saleAmt - purAmt))
        }
        return ReportExportPayload(
            title = "Sale / Purchase by Party",
            periodLabel = input.periodLabel,
            fileBaseName = "Sale_Purchase_By_Party_${input.periodLabel}",
            summaryMetrics = listOf("Parties" to rows.size.toString(), "Total Sale" to fmt(totSale), "Total Purchase" to fmt(totPur)),
            columns = listOf("Party Name", "Sale Bills", "Sale Amount", "Purchase Bills", "Purchase Amount", "Net"),
            rows = rows,
            footerRow = listOf("TOTAL", scopedBills.size.toString(), num(totSale), scopedPurchases.size.toString(), num(totPur), num(totSale - totPur))
        )
    }

    // 25. Bank Statement
    private fun buildBankStatement(input: ReportInput): ReportExportPayload {
        data class BankRow(val date: String, val mode: String, val ref: String, val party: String, val credit: Double, val debit: Double)
        val rowsRaw = mutableListOf<BankRow>()

        input.bills.filter { it.status != "cancelled" }.forEach { b ->
            b.payments.filter { GstEngine.isBankMode(it.mode) && inRange(it.date.ifBlank { b.invoiceDate }, input.fromDate, input.toDate) }.forEach { p ->
                rowsRaw += BankRow(p.date.ifBlank { b.invoiceDate }, GstEngine.paymentModeLabel(p.mode), p.receiptNo.ifBlank { b.invoiceNumber }, b.clientName, inrAmount(b, p.amount), 0.0)
            }
        }
        input.purchases.filter { GstEngine.isBankMode(it.paymentMode) && it.paidAmount > 0 && inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            rowsRaw += BankRow(p.date, GstEngine.paymentModeLabel(p.paymentMode), p.invoiceNumber.ifBlank { "PUR" }, p.supplierName, 0.0, p.paidAmount)
        }
        input.expenses.filter { GstEngine.isBankMode(it.paymentMode) && it.paymentStatus != "unpaid" && inRange(it.date, input.fromDate, input.toDate) }.forEach { e ->
            val amt = if (e.paymentStatus == "partial" && e.paidAmount > 0) e.paidAmount else e.amount
            rowsRaw += BankRow(e.date, e.paymentMode, e.invoiceNo.ifBlank { e.category }, e.vendorName.ifBlank { e.description }, 0.0, amt)
        }
        input.cashEntries.filter { !it.readOnly && it.account == "bank" && inRange(it.date, input.fromDate, input.toDate) }.forEach { c ->
            rowsRaw += BankRow(c.date, "Bank Entry", c.category.ifBlank { "Manual" }, c.name.ifBlank { c.note }, if (c.type == "in") c.amount else 0.0, if (c.type == "out") c.amount else 0.0)
        }

        val sorted = rowsRaw.sortedBy { it.date }
        var bal = GstEngine.r2(input.profile.bankOpeningBalance)
        val rows = buildList {
            if (input.profile.bankOpeningBalance != 0.0) {
                add(listOf(input.fromDate.ifBlank { "Opening" }, "Opening", "—", "Bank Opening Balance", num(if (bal > 0) bal else 0.0), num(if (bal < 0) abs(bal) else 0.0), num(bal)))
            }
            sorted.forEach { r ->
                bal = GstEngine.r2(bal + r.credit - r.debit)
                add(listOf(r.date, r.mode, r.ref, r.party.ifBlank { "—" }, num(r.credit), num(r.debit), num(bal)))
            }
        }
        val totIn = sorted.sumOf { it.credit }
        val totOut = sorted.sumOf { it.debit }
        return ReportExportPayload(
            title = "Bank Statement",
            subtitle = input.profile.bankName.ifBlank { "All Non-Cash Bank / UPI / Card Transactions" },
            periodLabel = input.periodLabel,
            fileBaseName = "Bank_Statement_${input.periodLabel}",
            summaryMetrics = listOf("Bank Inflows" to fmt(totIn), "Bank Outflows" to fmt(totOut), "Closing Balance" to fmt(bal)),
            columns = listOf("Date", "Mode", "Ref No", "Party / Particulars", "Deposit (In)", "Withdrawal (Out)", "Balance"),
            rows = rows,
            footerRow = listOf("TOTAL", "${sorted.size} txns", "", "", num(totIn), num(totOut), num(bal))
        )
    }

    // 26. Discount Report
    private fun buildDiscountReport(input: ReportInput): ReportExportPayload {
        val rows = mutableListOf<List<String>>()
        var saleDisc = 0.0; var purDisc = 0.0

        input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && GstEngine.salesSign(it) != 0 }.forEach { b ->
            val d = GstEngine.r2(inrAmount(b, b.totals.totalDiscount + b.totals.invoiceDiscountAmount))
            if (d > 0) {
                saleDisc += d
                rows += listOf(b.invoiceDate, "Sale", b.invoiceNumber, b.clientName.ifBlank { "Walk-in" }, num(inrAmount(b, b.totals.totalDiscount)), num(inrAmount(b, b.totals.invoiceDiscountAmount)), num(d))
            }
        }
        input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }.forEach { p ->
            val d = GstEngine.r2(p.items.sumOf { if (it.discountType == "percent") it.quantity * it.rate * it.discount / 100.0 else it.discount })
            if (d > 0) {
                purDisc += d
                rows += listOf(p.date, "Purchase", p.invoiceNumber.ifBlank { "PUR" }, p.supplierName, num(d), "0.00", num(d))
            }
        }
        return ReportExportPayload(
            title = "Discount Report",
            periodLabel = input.periodLabel,
            fileBaseName = "Discount_Report_${input.periodLabel}",
            summaryMetrics = listOf("Sale Discounts Given" to fmt(saleDisc), "Purchase Discounts Received" to fmt(purDisc), "Records" to rows.size.toString()),
            columns = listOf("Date", "Type", "Bill No", "Party", "Item Discount", "Bill Discount", "Total Discount"),
            rows = rows,
            footerRow = listOf("TOTAL", "${rows.size} bills", "", "", "", "", num(saleDisc + purDisc))
        )
    }

    // 27. GST Report
    private fun buildGstReport(input: ReportInput): ReportExportPayload {
        val scopedBills = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) }
        val scopedPurchases = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }
        val scopedExpenses = input.expenses.filter { inRange(it.date, input.fromDate, input.toDate) }
        val g1 = GstEngine.buildGstr1Summary(scopedBills)

        var inIgst = 0.0; var inCgst = 0.0; var inSgst = 0.0; var inCess = 0.0
        scopedPurchases.forEach { p ->
            if (p.interstate) inIgst += p.totalTax else { val h = GstEngine.r2(p.totalTax / 2.0); inCgst += h; inSgst += GstEngine.r2(p.totalTax - h) }
            inCess += p.cessAmount
        }
        scopedExpenses.forEach { e ->
            if (e.gstAmount > 0) {
                if (e.interstate) inIgst += e.gstAmount else { val h = GstEngine.r2(e.gstAmount / 2.0); inCgst += h; inSgst += GstEngine.r2(e.gstAmount - h) }
            }
        }
        val setOff = GstEngine.setOffItc(
            GstEngine.TaxBucket(g1.totalIgst, g1.totalCgst, g1.totalSgst),
            GstEngine.TaxBucket(GstEngine.r2(inIgst), GstEngine.r2(inCgst), GstEngine.r2(inSgst))
        )
        val outTotal = GstEngine.r2(g1.totalIgst + g1.totalCgst + g1.totalSgst + g1.totalCess)
        val inTotal = GstEngine.r2(inIgst + inCgst + inSgst + inCess)
        val netCash = GstEngine.r2(setOff.payable.igst + setOff.payable.cgst + setOff.payable.sgst + (g1.totalCess - inCess).coerceAtLeast(0.0))

        return ReportExportPayload(
            title = "GST Report",
            periodLabel = input.periodLabel,
            fileBaseName = "GST_Report_${input.periodLabel}",
            summaryMetrics = listOf("Output GST" to fmt(outTotal), "Input ITC" to fmt(inTotal), "Net Cash Payable" to fmt(netCash)),
            columns = listOf("Tax Head", "Output GST (Sales)", "Input ITC (Purchases/Exp)", "ITC Utilized", "Cash Payable", "ITC Carry Forward"),
            rows = listOf(
                listOf("IGST", num(g1.totalIgst), num(inIgst), num(setOff.used.igst), num(setOff.payable.igst), num(setOff.carry.igst)),
                listOf("CGST", num(g1.totalCgst), num(inCgst), num(setOff.used.cgst), num(setOff.payable.cgst), num(setOff.carry.cgst)),
                listOf("SGST / UTGST", num(g1.totalSgst), num(inSgst), num(setOff.used.sgst), num(setOff.payable.sgst), num(setOff.carry.sgst)),
                listOf("Cess", num(g1.totalCess), num(inCess), num(minOf(g1.totalCess, inCess)), num((g1.totalCess - inCess).coerceAtLeast(0.0)), num((inCess - g1.totalCess).coerceAtLeast(0.0)))
            ),
            footerRow = listOf("TOTAL", num(outTotal), num(inTotal), num(setOff.used.igst + setOff.used.cgst + setOff.used.sgst), num(netCash), num(setOff.carry.igst + setOff.carry.cgst + setOff.carry.sgst))
        )
    }

    // 28. GST Rate Report (strictly excludes Non-GST sales)
    private fun buildGstRateReport(input: ReportInput): ReportExportPayload {
        val scopedBills = input.bills.filter {
            inRange(it.invoiceDate, input.fromDate, input.toDate) &&
                GstEngine.salesSign(it) != 0 &&
                it.invoiceType != InvoiceType.NON_GST_SALE.key &&
                it.options.showGst
        }
        val scopedPurchases = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) }
        val rates = (GstEngine.GST_RATES + scopedBills.flatMap { b -> b.items.map { it.taxPercent } } + scopedPurchases.flatMap { p -> p.items.map { it.taxPercent } }).distinct().sorted()

        var totSaleTaxable = 0.0; var totOutGst = 0.0; var totPurTaxable = 0.0; var totInGst = 0.0
        val rows = rates.mapNotNull { rate ->
            var sTaxable = 0.0; var sGst = 0.0
            scopedBills.forEach { b ->
                val sign = GstEngine.salesSign(b)
                b.items.forEachIndexed { idx, it ->
                    if (abs(it.taxPercent - rate) < 0.01) {
                        val c = b.totals.lines.getOrNull(idx)
                        sTaxable += sign * inrAmount(b, c?.taxable ?: (it.quantity * it.rate))
                        sGst += sign * inrAmount(b, c?.tax ?: 0.0)
                    }
                }
            }
            var pTaxable = 0.0; var pGst = 0.0
            scopedPurchases.forEach { p ->
                p.items.forEach { it ->
                    if (abs(it.taxPercent - rate) < 0.01) {
                        val gross = it.quantity * it.rate
                        val disc = if (it.discountType == "percent") gross * it.discount / 100.0 else it.discount
                        val tx = (gross - disc).coerceAtLeast(0.0)
                        pTaxable += tx
                        pGst += GstEngine.r2(tx * rate / 100.0)
                    }
                }
            }
            if (sTaxable == 0.0 && pTaxable == 0.0) null
            else {
                totSaleTaxable += sTaxable; totOutGst += sGst; totPurTaxable += pTaxable; totInGst += pGst
                listOf("${if (rate == rate.toInt().toDouble()) rate.toInt() else rate}%", num(sTaxable), num(sGst), num(pTaxable), num(pGst), num(sGst - pGst))
            }
        }
        return ReportExportPayload(
            title = "GST Rate Report",
            periodLabel = input.periodLabel,
            fileBaseName = "GST_Rate_Report_${input.periodLabel}",
            summaryMetrics = listOf("Output GST" to fmt(totOutGst), "Input GST" to fmt(totInGst), "Net GST" to fmt(totOutGst - totInGst)),
            columns = listOf("GST Slab", "Sale Taxable", "Output GST", "Purchase Taxable", "Input GST", "Net GST"),
            rows = rows,
            footerRow = listOf("TOTAL", num(totSaleTaxable), num(totOutGst), num(totPurTaxable), num(totInGst), num(totOutGst - totInGst))
        )
    }

    // 29. Form No. 27EQ (TCS Collected Statement)
    private fun buildForm27EqReport(input: ReportInput): ReportExportPayload {
        val list = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" && it.totals.tcsAmount > 0 }
        val totBase = list.sumOf { inrAmount(it, it.totals.taxableAmount + it.totals.totalTaxAmount) }
        val totTcs = list.sumOf { inrAmount(it, it.totals.tcsAmount) }
        return ReportExportPayload(
            title = "Form No. 27EQ (TCS Statement)",
            periodLabel = input.periodLabel,
            fileBaseName = "Form_27EQ_${input.periodLabel}",
            summaryMetrics = listOf("Entries" to list.size.toString(), "Gross Value" to fmt(totBase), "TCS Collected" to fmt(totTcs)),
            columns = listOf("Date", "Invoice No", "Collectee Name", "GSTIN / PAN", "Section", "Rate %", "Gross Value", "TCS Collected"),
            rows = list.map { b ->
                val pan = GstEngine.decodeGstin(b.clientGstin).pan.ifBlank { b.clientGstin.ifBlank { "—" } }
                listOf(b.invoiceDate, b.invoiceNumber, b.clientName, pan, b.options.tcsSection.ifBlank { "206C(1H)" }, num(b.options.tcsRate), num(inrAmount(b, b.totals.taxableAmount + b.totals.totalTaxAmount)), num(inrAmount(b, b.totals.tcsAmount)))
            },
            footerRow = listOf("TOTAL", "${list.size} bills", "", "", "", "", num(totBase), num(totTcs))
        )
    }

    // 30. TCS Receivable (TCS paid on Purchases)
    private fun buildTcsReceivableReport(input: ReportInput): ReportExportPayload {
        val list = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) && it.tcsAmount > 0 }
        val totBase = list.sumOf { it.totalAmount - it.tcsAmount }
        val totTcs = list.sumOf { it.tcsAmount }
        return ReportExportPayload(
            title = "TCS Receivable",
            periodLabel = input.periodLabel,
            fileBaseName = "TCS_Receivable_${input.periodLabel}",
            summaryMetrics = listOf("Bills" to list.size.toString(), "Purchase Value" to fmt(totBase), "TCS Receivable" to fmt(totTcs)),
            columns = listOf("Date", "Bill No", "Supplier Name", "Supplier GSTIN", "Purchase Value", "TCS Receivable"),
            rows = list.map { p ->
                listOf(p.date, p.invoiceNumber.ifBlank { "—" }, p.supplierName, p.supplierGstin.ifBlank { "—" }, num(p.totalAmount - p.tcsAmount), num(p.tcsAmount))
            },
            footerRow = listOf("TOTAL", "${list.size} bills", "", "", num(totBase), num(totTcs))
        )
    }

    // 31. TDS Payable (TDS deducted on Purchases)
    private fun buildTdsPayableReport(input: ReportInput): ReportExportPayload {
        val list = input.purchases.filter { inRange(it.date, input.fromDate, input.toDate) && it.tdsAmount > 0 }
        val totBase = list.sumOf { it.taxableAmount }
        val totTds = list.sumOf { it.tdsAmount }
        return ReportExportPayload(
            title = "TDS Payable",
            periodLabel = input.periodLabel,
            fileBaseName = "TDS_Payable_${input.periodLabel}",
            summaryMetrics = listOf("Bills" to list.size.toString(), "Taxable Base" to fmt(totBase), "TDS Payable" to fmt(totTds)),
            columns = listOf("Date", "Bill No", "Supplier", "GSTIN", "Section", "Rate %", "Taxable Base", "TDS Payable"),
            rows = list.map { p ->
                listOf(p.date, p.invoiceNumber.ifBlank { "—" }, p.supplierName, p.supplierGstin.ifBlank { "—" }, p.tdsSection.ifBlank { "194C" }, num(p.tdsRate), num(p.taxableAmount), num(p.tdsAmount))
            },
            footerRow = listOf("TOTAL", "${list.size} bills", "", "", "", "", num(totBase), num(totTds))
        )
    }

    // 32. TDS Receivable (TDS deducted by clients on Sales Invoices)
    private fun buildTdsReceivableReport(input: ReportInput): ReportExportPayload {
        val list = input.bills.filter { inRange(it.invoiceDate, input.fromDate, input.toDate) && it.status != "cancelled" && it.totals.tdsAmount > 0 }
        val totBase = list.sumOf { inrAmount(it, it.totals.taxableAmount) }
        val totTds = list.sumOf { inrAmount(it, it.totals.tdsAmount) }
        return ReportExportPayload(
            title = "TDS Receivable (Form 26AS)",
            periodLabel = input.periodLabel,
            fileBaseName = "TDS_Receivable_${input.periodLabel}",
            summaryMetrics = listOf("Invoices" to list.size.toString(), "Taxable Value" to fmt(totBase), "TDS Receivable" to fmt(totTds)),
            columns = listOf("Date", "Invoice No", "Customer", "GSTIN", "Section", "Rate %", "Taxable", "TDS Receivable"),
            rows = list.map { b ->
                listOf(b.invoiceDate, b.invoiceNumber, b.clientName, b.clientGstin.ifBlank { "—" }, b.options.tdsSection, num(b.options.tdsRate), num(inrAmount(b, b.totals.taxableAmount)), num(inrAmount(b, b.totals.tdsAmount)))
            },
            footerRow = listOf("TOTAL", "${list.size} bills", "", "", "", "", num(totBase), num(totTds))
        )
    }
}
