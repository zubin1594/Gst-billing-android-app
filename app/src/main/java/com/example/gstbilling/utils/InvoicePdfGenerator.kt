package com.example.gstbilling.utils

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.gstbilling.domain.BillDocument
import com.example.gstbilling.domain.BusinessProfile
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.InvoiceType
import com.example.gstbilling.domain.ReceiptRecord
import java.io.File
import java.io.FileOutputStream

object InvoicePdfGenerator {

    private const val PAGE_WIDTH = 595 // A4 @ 72 DPI
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    fun generateInvoicePdf(
        context: Context,
        bill: BillDocument,
        profile: BusinessProfile
    ): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val primaryColor = Color.parseColor("#4F46E5")
        val darkText = Color.parseColor("#0F172A")
        val mutedText = Color.parseColor("#475569")
        val lightBg = Color.parseColor("#F8FAFC")
        val borderColor = Color.parseColor("#CBD5E1")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.5f
        }
        val rightBoldPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightRegularPaint = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = borderColor
            strokeWidth = 1f
        }
        val accentBarPaint = Paint().apply { color = primaryColor }
        val boxFillPaint = Paint().apply { color = lightBg }

        val currency = bill.options.currency.ifBlank { "INR" }
        val fmt = { v: Double -> GstEngine.formatCurrency(v, currency, useRsPrefix = true) }

        // Top accent stripe
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 8f, accentBarPaint)

        var y = 32f
        val docType = InvoiceType.fromKey(bill.invoiceType)
        val isExportInvoice = docType == InvoiceType.EXPORT_INVOICE

        // Left: Optional Business Logo + Business Name & Details
        val logoBitmap = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        var sellerX = MARGIN
        var logoBottomY = y
        if (logoBitmap != null) {
            val logoH = 44f
            val aspect = logoBitmap.width.toFloat() / logoBitmap.height.coerceAtLeast(1)
            val logoW = (logoH * aspect).coerceIn(28f, 76f)
            canvas.drawBitmap(logoBitmap, null, RectF(MARGIN, 18f, MARGIN + logoW, 18f + logoH), null)
            sellerX = MARGIN + logoW + 10f
            logoBottomY = 18f + logoH + 6f
        }

        canvas.drawText(profile.businessName.ifBlank { "Your Business" }, sellerX, y, titlePaint)
        // Right: Document Title
        val docTitlePaint = Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT; textSize = 15f }
        canvas.drawText(if (isExportInvoice) "COMMERCIAL / EXPORT INVOICE" else docType.documentTitle, PAGE_WIDTH - MARGIN, y, docTitlePaint)
        y += 15f

        if (profile.address.isNotBlank()) {
            canvas.drawText(profile.address.take(55), sellerX, y, mutedPaint)
            y += 11f
        }
        val sellerMeta = buildList {
            // Exclude GSTIN from Export Invoices
            if (!isExportInvoice && profile.gstin.isNotBlank()) add("GSTIN: ${profile.gstin}")
            if (!isExportInvoice && profile.state.isNotBlank()) add("State: ${profile.state} (${GstEngine.getStateCode(profile.state)})")
            if (isExportInvoice && profile.country.isNotBlank()) add("Country: ${profile.country}")
            if (profile.phone.isNotBlank()) add("Ph: ${profile.phone}")
        }.joinToString(" | ")
        if (sellerMeta.isNotBlank()) {
            canvas.drawText(sellerMeta.take(62), sellerX, y, mutedPaint)
            y += 11f
        }
        if (profile.email.isNotBlank()) {
            canvas.drawText("Email: ${profile.email}", sellerX, y, mutedPaint)
            y += 11f
        }
        if (isExportInvoice) {
            val expCodes = buildList {
                val iec = bill.orderDetails.iecCode.ifBlank { profile.iecCode }
                val ad = bill.orderDetails.adCode.ifBlank { profile.adCode }
                if (iec.isNotBlank()) add("IEC: $iec")
                if (ad.isNotBlank()) add("AD Code: $ad")
            }.joinToString(" | ")
            if (expCodes.isNotBlank()) {
                canvas.drawText(expCodes.take(65), sellerX, y, mutedPaint)
                y += 11f
            }
        }

        // Invoice metadata on right
        var metaY = 48f
        canvas.drawText("Invoice No: ${bill.invoiceNumber}", PAGE_WIDTH - MARGIN, metaY, rightBoldPaint)
        metaY += 12f
        canvas.drawText("Date: ${GstEngine.formatDisplayDate(bill.invoiceDate)}", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
        metaY += 12f
        if (bill.dueDate.isNotBlank()) {
            canvas.drawText("Due Date: ${GstEngine.formatDisplayDate(bill.dueDate)}", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
            metaY += 12f
        }
        if (isExportInvoice) {
            if (currency != "INR" && bill.options.exchangeRate > 0) {
                canvas.drawText("Currency: $currency (1 $currency = Rs. ${bill.options.exchangeRate})", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
                metaY += 12f
            } else {
                canvas.drawText("Currency: $currency", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
                metaY += 12f
            }
            if (bill.orderDetails.incoterms.isNotBlank()) {
                canvas.drawText("Incoterms: ${bill.orderDetails.incoterms}", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
                metaY += 12f
            }
        } else {
            val pos = bill.orderDetails.placeOfSupply.ifBlank { bill.clientState }
            if (pos.isNotBlank()) {
                canvas.drawText("Place of Supply: $pos", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
                metaY += 12f
            }
        }

        y = maxOf(y, metaY, logoBottomY) + 6f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 10f

        // Bill To Box
        val boxTop = y
        canvas.drawRect(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxTop + 56f, boxFillPaint)
        canvas.drawLine(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxTop, linePaint)
        canvas.drawLine(MARGIN, boxTop + 56f, PAGE_WIDTH - MARGIN, boxTop + 56f, linePaint)

        y = boxTop + 14f
        canvas.drawText(if (isExportInvoice) "CONSIGNEE / BUYER" else "BILL TO", MARGIN + 8f, y, mutedPaint)
        if (bill.status == "cancelled") {
            val cancelPaint = Paint(rightBoldPaint).apply { color = Color.RED; textSize = 12f }
            canvas.drawText("CANCELLED", PAGE_WIDTH - MARGIN - 8f, y, cancelPaint)
        } else if (!isExportInvoice && bill.options.reverseCharge) {
            canvas.drawText("Reverse Charge: Yes", PAGE_WIDTH - MARGIN - 8f, y, rightBoldPaint)
        }
        y += 14f
        canvas.drawText(bill.clientName.ifBlank { if (isExportInvoice) "Overseas Buyer" else "Walk-in Customer" }, MARGIN + 8f, y, boldPaint)
        y += 12f
        if (bill.clientAddress.isNotBlank()) {
            canvas.drawText(bill.clientAddress.take(78), MARGIN + 8f, y, mutedPaint)
            y += 11f
        }
        val buyerMeta = buildList {
            if (!isExportInvoice && bill.clientGstin.isNotBlank()) add("GSTIN: ${bill.clientGstin}")
            if (!isExportInvoice && bill.clientState.isNotBlank()) add("State: ${bill.clientState}")
            val destCountry = bill.orderDetails.countryOfDestination.ifBlank { bill.clientCountry }
            if (isExportInvoice && destCountry.isNotBlank()) add("Country: $destCountry")
            if (bill.clientPhone.isNotBlank()) add("Ph: ${bill.clientPhone}")
        }.joinToString("  |  ")
        if (buyerMeta.isNotBlank()) {
            canvas.drawText(buyerMeta, MARGIN + 8f, y, mutedPaint)
        }

        y = boxTop + 64f

        // Export & Shipping Details Box (when Export Invoice)
        if (isExportInvoice) {
            val od = bill.orderDetails
            val totalBoxes = if (bill.packingList.isNotEmpty()) "${bill.packingList.size} Pkg(s)" else od.totalPackages
            val calcNet = if (bill.packingList.isNotEmpty()) "${trimZero(bill.packingList.sumOf { it.netWeightKg })} kg" else od.netWeight
            val calcGross = if (bill.packingList.isNotEmpty()) "${trimZero(bill.packingList.sumOf { it.grossWeightKg })} kg" else od.grossWeight

            val expRow1 = buildList {
                if (od.shippingBillNo.isNotBlank()) add("Shipping Bill: ${od.shippingBillNo}")
                if (od.shippingBillDate.isNotBlank()) add("SB Date: ${GstEngine.formatDisplayDate(od.shippingBillDate)}")
                if (od.portCode.isNotBlank()) add("Port Code: ${od.portCode}")
                if (od.incoterms.isNotBlank()) add("Terms: ${od.incoterms}")
            }.joinToString("  |  ")
            val expRow2 = buildList {
                if (od.portOfLoading.isNotBlank()) add("Loading: ${od.portOfLoading}")
                if (od.portOfDischarge.isNotBlank()) add("Discharge: ${od.portOfDischarge}")
                if (od.countryOfDestination.isNotBlank()) add("Destination: ${od.countryOfDestination}")
                if (od.vesselFlightNo.isNotBlank()) add("Vessel/Flight: ${od.vesselFlightNo}")
            }.joinToString("  |  ")
            val expRow3 = buildList {
                if (od.blAwbNo.isNotBlank()) add("BL/AWB: ${od.blAwbNo}")
                if (od.containerNo.isNotBlank()) add("Container: ${od.containerNo}")
                if (totalBoxes.isNotBlank()) add("Packages: $totalBoxes")
                if (calcNet.isNotBlank()) add("Net Wt: $calcNet")
                if (calcGross.isNotBlank()) add("Gross Wt: $calcGross")
            }.joinToString("  |  ")
            val expLines = listOf(expRow1, expRow2, expRow3).filter { it.isNotBlank() }
            if (expLines.isNotEmpty()) {
                val expBoxH = 14f + expLines.size * 11f + 6f
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + expBoxH, boxFillPaint)
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                canvas.drawLine(MARGIN, y + expBoxH, PAGE_WIDTH - MARGIN, y + expBoxH, linePaint)
                var ey = y + 12f
                canvas.drawText("EXPORT & SHIPPING DETAILS (Origin: ${od.countryOfOrigin.ifBlank { "India" }})", MARGIN + 8f, ey, boldPaint)
                ey += 12f
                expLines.forEach { ln ->
                    canvas.drawText(ln.take(92), MARGIN + 8f, ey, mutedPaint)
                    ey += 11f
                }
                y += expBoxH + 8f
            }
        }

        // Line Items Table Header
        val colName = MARGIN + 4f
        val colHsn = if (isExportInvoice) 275f else 250f
        val colQty = if (isExportInvoice) 365f else 325f
        val colRate = if (isExportInvoice) 455f else 395f
        val colGst = 460f
        val colAmt = PAGE_WIDTH - MARGIN - 4f

        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, accentBarPaint)
        val headerPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9f }
        val headerRight = Paint(headerPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("#  Item & Description", colName, y + 13.5f, headerPaint)
        canvas.drawText(if (isExportInvoice) "HS Code" else "HSN/SAC", colHsn, y + 13.5f, headerPaint)
        canvas.drawText("Qty", colQty, y + 13.5f, headerRight)
        canvas.drawText("Rate", colRate, y + 13.5f, headerRight)
        if (!isExportInvoice) {
            canvas.drawText("GST%", colGst, y + 13.5f, headerRight)
        }
        canvas.drawText("Amount", colAmt, y + 13.5f, headerRight)
        y += 26f

        val maxItems = minOf(bill.items.size, 18)
        for (i in 0 until maxItems) {
            val item = bill.items[i]
            val comp = bill.totals.lines.getOrNull(i)
            val lineTotal = if (isExportInvoice) {
                comp?.taxable ?: (item.quantity * item.rate)
            } else {
                (comp?.taxable ?: (item.quantity * item.rate)) + (comp?.tax ?: 0.0) + (comp?.cess ?: 0.0)
            }
            if (i % 2 == 1) {
                canvas.drawRect(MARGIN, y - 11f, PAGE_WIDTH - MARGIN, y + 6f, boxFillPaint)
            }
            canvas.drawText("${i + 1}. ${item.name.take(if (isExportInvoice) 38 else 32)}", colName, y, regularPaint)
            canvas.drawText(item.hsn.take(10), colHsn, y, mutedPaint)
            canvas.drawText("${trimZero(item.quantity)} ${item.unit}", colQty, y, rightRegularPaint)
            canvas.drawText(fmt(item.rate), colRate, y, rightRegularPaint)
            if (!isExportInvoice) {
                canvas.drawText("${trimZero(item.taxPercent)}%", colGst, y, rightRegularPaint)
            }
            canvas.drawText(fmt(lineTotal), colAmt, y, rightBoldPaint)
            y += 18f
            if (y > 600f) break
        }

        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 16f

        // Totals Block on Right
        val labelX = 350f
        val valX = PAGE_WIDTH - MARGIN - 4f
        val totals = bill.totals

        fun drawTotalRow(label: String, amountStr: String, highlight: Boolean = false) {
            val lp = if (highlight) boldPaint else mutedPaint
            val vp = if (highlight) rightBoldPaint else rightRegularPaint
            canvas.drawText(label, labelX, y, lp)
            canvas.drawText(amountStr, valX, y, vp)
            y += 15f
        }

        drawTotalRow(if (isExportInvoice) "Subtotal" else "Taxable Value", fmt(totals.taxableAmount))
        if (totals.totalDiscount > 0.0) drawTotalRow("Discount", "-${fmt(totals.totalDiscount)}")
        if (!isExportInvoice) {
            if (totals.cgst > 0.0) drawTotalRow("CGST", fmt(totals.cgst))
            if (totals.sgst > 0.0) drawTotalRow("SGST", fmt(totals.sgst))
            if (totals.utgst > 0.0) drawTotalRow("UTGST", fmt(totals.utgst))
            if (totals.igst > 0.0) drawTotalRow("IGST", fmt(totals.igst))
            if (totals.cess > 0.0) drawTotalRow("Cess", fmt(totals.cess))
            if (totals.tcsAmount > 0.0) drawTotalRow("TCS (${bill.options.tcsSection})", fmt(totals.tcsAmount))
        }
        if (totals.invoiceDiscountAmount > 0.0) drawTotalRow("Bill Discount", "-${fmt(totals.invoiceDiscountAmount)}")
        if (totals.roundOff != 0.0) drawTotalRow("Round Off", fmt(totals.roundOff))

        // Grand Total Pill
        canvas.drawRect(labelX - 8f, y - 10f, PAGE_WIDTH - MARGIN, y + 10f, accentBarPaint)
        val grandLeft = Paint(boldPaint).apply { color = Color.WHITE; textSize = 11f }
        val grandRight = Paint(grandLeft).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("TOTAL", labelX, y + 4f, grandLeft)
        canvas.drawText(fmt(totals.total), valX, y + 4f, grandRight)
        y += 22f

        if (isExportInvoice && currency != "INR" && bill.options.exchangeRate > 0) {
            val inrTotal = GstEngine.r2(totals.total * bill.options.exchangeRate)
            drawTotalRow("INR Equivalent (@ ${bill.options.exchangeRate})", GstEngine.formatCurrency(inrTotal, "INR", useRsPrefix = true), highlight = true)
        }

        if (!isExportInvoice && totals.tdsAmount > 0.0) {
            drawTotalRow("Less TDS (${bill.options.tdsSection})", "-${fmt(totals.tdsAmount)}")
            drawTotalRow("Net Receivable", fmt(totals.netReceivable), highlight = true)
        }

        // Amount in words
        if (bill.options.showAmountWords && currency == "INR") {
            canvas.drawText("Amount in Words:", MARGIN, y, mutedPaint)
            y += 12f
            canvas.drawText(GstEngine.numberToWords(totals.total).take(85), MARGIN, y, boldPaint)
            y += 18f
        }

        // Bank Details & Signatory
        val footerY = maxOf(y + 8f, 690f)
        canvas.drawLine(MARGIN, footerY, PAGE_WIDTH - MARGIN, footerY, linePaint)
        var leftY = footerY + 14f
        val swift = bill.orderDetails.swiftCode.ifBlank { profile.swiftCode }
        if (bill.options.showBankDetails && (profile.bankName.isNotBlank() || profile.accountNumber.isNotBlank() || profile.upiId.isNotBlank() || swift.isNotBlank())) {
            canvas.drawText("Bank & Payment Details", MARGIN, leftY, boldPaint)
            leftY += 12f
            if (profile.bankName.isNotBlank()) {
                canvas.drawText("Bank: ${profile.bankName}", MARGIN, leftY, mutedPaint); leftY += 11f
            }
            if (profile.accountNumber.isNotBlank()) {
                canvas.drawText("A/c No: ${profile.accountNumber}   IFSC: ${profile.ifsc}${if (swift.isNotBlank()) "   SWIFT: $swift" else ""}", MARGIN, leftY, mutedPaint); leftY += 11f
            }
            if (profile.upiId.isNotBlank() && !isExportInvoice) {
                canvas.drawText("UPI ID: ${profile.upiId}", MARGIN, leftY, mutedPaint); leftY += 11f
            }
        }
        if (bill.terms.isNotBlank()) {
            leftY += 4f
            canvas.drawText("Terms & Conditions:", MARGIN, leftY, boldPaint)
            leftY += 11f
            bill.terms.lines().take(3).forEach { line ->
                canvas.drawText(line.take(65), MARGIN, leftY, mutedPaint)
                leftY += 10f
            }
        }

        // Signatory on right
        canvas.drawText("For ${profile.businessName.ifBlank { "Authorized Signatory" }}", PAGE_WIDTH - MARGIN, footerY + 18f, rightBoldPaint)
        canvas.drawLine(PAGE_WIDTH - MARGIN - 130f, footerY + 62f, PAGE_WIDTH - MARGIN, footerY + 62f, linePaint)
        canvas.drawText("Authorized Signatory", PAGE_WIDTH - MARGIN, footerY + 74f, Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT })

        if (docType == InvoiceType.COMPOSITION) {
            canvas.drawText("Composition taxable person, not eligible to collect tax on supplies (Rule 46A).", MARGIN, PAGE_HEIGHT - 24f, mutedPaint)
        } else {
            canvas.drawText(if (isExportInvoice) "Export Commercial Invoice" else "Generated by GST Billing CRM", MARGIN, PAGE_HEIGHT - 24f, mutedPaint)
        }

        doc.finishPage(page)
        logoBitmap?.recycle()

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = bill.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Invoice_${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates a dedicated commercial Export Packing List PDF with Box / Bag numbers,
     * package types, contents, quantity, individual Net & Gross weights, and totals.
     */
    fun generatePackingListPdf(
        context: Context,
        bill: BillDocument,
        profile: BusinessProfile
    ): File {
        val doc = PdfDocument()
        val primaryColor = Color.parseColor("#4F46E5")
        val darkText = Color.parseColor("#0F172A")
        val mutedText = Color.parseColor("#475569")
        val lightBg = Color.parseColor("#F8FAFC")
        val borderColor = Color.parseColor("#CBD5E1")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 9f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.5f
        }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightRegular = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply { color = borderColor; strokeWidth = 1f }
        val accentPaint = Paint().apply { color = primaryColor }
        val boxFill = Paint().apply { color = lightBg }

        val logoBitmap = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        val rows = bill.packingList
        val rowsPerPage = 24
        val totalPages = maxOf(1, (rows.size + rowsPerPage - 1) / rowsPerPage)

        val totalQty = rows.sumOf { it.quantity }
        val totalNet = rows.sumOf { it.netWeightKg }
        val totalGross = rows.sumOf { it.grossWeightKg }

        for (pageIdx in 0 until totalPages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create())
            val canvas = page.canvas
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 8f, accentPaint)

            var y = 32f
            var sellerX = MARGIN
            var logoBottom = y
            if (logoBitmap != null) {
                val lh = 42f
                val lw = (lh * logoBitmap.width.toFloat() / logoBitmap.height.coerceAtLeast(1)).coerceIn(28f, 72f)
                canvas.drawBitmap(logoBitmap, null, RectF(MARGIN, 18f, MARGIN + lw, 18f + lh), null)
                sellerX = MARGIN + lw + 10f
                logoBottom = 18f + lh + 6f
            }

            canvas.drawText(profile.businessName.ifBlank { "Exporter" }, sellerX, y, titlePaint)
            canvas.drawText("PACKING LIST", PAGE_WIDTH - MARGIN, y, Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT; textSize = 16f })
            y += 15f
            if (profile.address.isNotBlank()) {
                canvas.drawText(profile.address.take(58), sellerX, y, mutedPaint); y += 11f
            }
            val expInfo = listOf(
                profile.phone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
                profile.email.takeIf { it.isNotBlank() }?.let { "Email: $it" },
                bill.orderDetails.iecCode.ifBlank { profile.iecCode }.takeIf { it.isNotBlank() }?.let { "IEC: $it" }
            ).filterNotNull().joinToString(" | ")
            if (expInfo.isNotBlank()) {
                canvas.drawText(expInfo.take(66), sellerX, y, mutedPaint); y += 11f
            }

            var metaY = 48f
            canvas.drawText("Invoice Ref: ${bill.invoiceNumber}", PAGE_WIDTH - MARGIN, metaY, rightBold); metaY += 12f
            canvas.drawText("Date: ${GstEngine.formatDisplayDate(bill.invoiceDate)}", PAGE_WIDTH - MARGIN, metaY, rightRegular); metaY += 12f
            canvas.drawText("Page ${pageIdx + 1} of $totalPages", PAGE_WIDTH - MARGIN, metaY, Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }); metaY += 12f

            y = maxOf(y, metaY, logoBottom) + 6f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 10f

            // Consignee & Shipping Summary
            val od = bill.orderDetails
            val boxH = 54f
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH, boxFill)
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            canvas.drawLine(MARGIN, y + boxH, PAGE_WIDTH - MARGIN, y + boxH, linePaint)

            val destCountry = od.countryOfDestination.ifBlank { bill.clientCountry }
            canvas.drawText("CONSIGNEE / BUYER", MARGIN + 8f, y + 13f, mutedPaint)
            canvas.drawText(bill.clientName.ifBlank { "Overseas Buyer" }, MARGIN + 8f, y + 26f, boldPaint)
            if (bill.clientAddress.isNotBlank()) {
                canvas.drawText(bill.clientAddress.take(52), MARGIN + 8f, y + 38f, mutedPaint)
            }
            val buyerFoot = listOf(
                destCountry.takeIf { it.isNotBlank() }?.let { "Country: $it" },
                bill.clientPhone.takeIf { it.isNotBlank() }?.let { "Ph: $it" }
            ).filterNotNull().joinToString(" | ")
            if (buyerFoot.isNotBlank()) canvas.drawText(buyerFoot, MARGIN + 8f, y + 49f, mutedPaint)

            val rightInfoX = 340f
            canvas.drawText("SHIPMENT DETAILS", rightInfoX, y + 13f, mutedPaint)
            val s1 = listOfNotNull(
                od.portOfLoading.takeIf { it.isNotBlank() }?.let { "POL: $it" },
                od.portOfDischarge.takeIf { it.isNotBlank() }?.let { "POD: $it" }
            ).joinToString(" | ")
            val s2 = listOfNotNull(
                od.vesselFlightNo.takeIf { it.isNotBlank() }?.let { "Vessel: $it" },
                od.containerNo.takeIf { it.isNotBlank() }?.let { "Cont: $it" }
            ).joinToString(" | ")
            val s3 = listOfNotNull(
                od.blAwbNo.takeIf { it.isNotBlank() }?.let { "BL/AWB: $it" },
                od.incoterms.takeIf { it.isNotBlank() }?.let { "Terms: $it" }
            ).joinToString(" | ")
            if (s1.isNotBlank()) canvas.drawText(s1.take(38), rightInfoX, y + 26f, regularPaint)
            if (s2.isNotBlank()) canvas.drawText(s2.take(38), rightInfoX, y + 38f, mutedPaint)
            if (s3.isNotBlank()) canvas.drawText(s3.take(38), rightInfoX, y + 49f, mutedPaint)

            y += boxH + 12f

            // Packing Table Header
            val cBox = MARGIN + 4f
            val cType = 115f
            val cDesc = 175f
            val cQty = 355f
            val cNet = 425f
            val cGross = 495f
            val cDim = PAGE_WIDTH - MARGIN - 4f

            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, accentPaint)
            val hPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 8.5f }
            val hRight = Paint(hPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("Box / Bag No", cBox, y + 13.5f, hPaint)
            canvas.drawText("Type", cType, y + 13.5f, hPaint)
            canvas.drawText("Contents / Description", cDesc, y + 13.5f, hPaint)
            canvas.drawText("Qty", cQty, y + 13.5f, hRight)
            canvas.drawText("Net Wt (kg)", cNet, y + 13.5f, hRight)
            canvas.drawText("Gross Wt (kg)", cGross, y + 13.5f, hRight)
            canvas.drawText("Dim (cm)", cDim, y + 13.5f, hRight)
            y += 26f

            val pageRows = rows.drop(pageIdx * rowsPerPage).take(rowsPerPage)
            if (pageRows.isEmpty()) {
                canvas.drawText("No packing boxes or bags added yet.", cBox, y, mutedPaint)
                y += 20f
            } else {
                pageRows.forEachIndexed { idx, box ->
                    if (idx % 2 == 1) {
                        canvas.drawRect(MARGIN, y - 11f, PAGE_WIDTH - MARGIN, y + 6f, boxFill)
                    }
                    canvas.drawText(box.boxNumber.ifBlank { "#${pageIdx * rowsPerPage + idx + 1}" }.take(14), cBox, y, boldPaint)
                    canvas.drawText(box.packageType.take(10), cType, y, regularPaint)
                    canvas.drawText(box.itemDescription.take(30), cDesc, y, regularPaint)
                    canvas.drawText("${trimZero(box.quantity)} ${box.unit}".take(12), cQty, y, rightRegular)
                    canvas.drawText(trimZero(box.netWeightKg), cNet, y, rightRegular)
                    canvas.drawText(trimZero(box.grossWeightKg), cGross, y, rightBold)
                    canvas.drawText(box.dimensions.take(11), cDim, y, Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT })
                    y += 18f
                }
            }

            // Totals Row on Last Page
            if (pageIdx == totalPages - 1) {
                y += 4f
                canvas.drawRect(MARGIN, y - 11f, PAGE_WIDTH - MARGIN, y + 10f, accentPaint)
                val tLeft = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9.5f }
                val tRight = Paint(tLeft).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText("TOTAL: ${rows.size} Package(s)", cBox, y + 3f, tLeft)
                canvas.drawText(trimZero(totalQty), cQty, y + 3f, tRight)
                canvas.drawText("${trimZero(totalNet)} kg", cNet, y + 3f, tRight)
                canvas.drawText("${trimZero(totalGross)} kg", cGross, y + 3f, tRight)
                y += 24f

                if (od.shippingMarks.isNotBlank()) {
                    canvas.drawText("Shipping Marks: ${od.shippingMarks.take(80)}", MARGIN, y, mutedPaint)
                    y += 16f
                }

                val sigY = maxOf(y + 18f, 740f)
                canvas.drawText("For ${profile.businessName.ifBlank { "Exporter" }}", PAGE_WIDTH - MARGIN, sigY, rightBold)
                canvas.drawLine(PAGE_WIDTH - MARGIN - 130f, sigY + 38f, PAGE_WIDTH - MARGIN, sigY + 38f, linePaint)
                canvas.drawText("Authorized Signatory", PAGE_WIDTH - MARGIN, sigY + 50f, Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT })
            }

            doc.finishPage(page)
        }
        logoBitmap?.recycle()

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = bill.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "PackingList_${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateReceiptPdf(
        context: Context,
        receipt: ReceiptRecord,
        profile: BusinessProfile
    ): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, 420, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val primaryColor = Color.parseColor("#4F46E5")
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 10f
        }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }

        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 8f, Paint().apply { color = primaryColor })
        var y = 38f
        val rLogo = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        var titleX = MARGIN
        if (rLogo != null) {
            val lh = 34f
            val lw = (lh * rLogo.width.toFloat() / rLogo.height.coerceAtLeast(1)).coerceIn(24f, 64f)
            canvas.drawBitmap(rLogo, null, RectF(MARGIN, 18f, MARGIN + lw, 18f + lh), null)
            titleX = MARGIN + lw + 10f
        }
        canvas.drawText(profile.businessName.ifBlank { "Your Business" }, titleX, y, titlePaint)
        canvas.drawText("PAYMENT RECEIPT", PAGE_WIDTH - MARGIN, y, Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT })
        y += 28f
        canvas.drawText("Receipt No: ${receipt.receiptNo}", MARGIN, y, boldPaint)
        canvas.drawText("Date: ${GstEngine.formatDisplayDate(receipt.date)}", PAGE_WIDTH - MARGIN, y, rightBold)
        y += 24f
        canvas.drawText("Received with thanks from:", MARGIN, y, regularPaint)
        y += 16f
        canvas.drawText(receipt.clientName.ifBlank { "Client" }, MARGIN, y, boldPaint)
        y += 24f
        canvas.drawText("Amount Received: ${GstEngine.formatCurrency(receipt.amount, useRsPrefix = true)}", MARGIN, y, titlePaint)
        y += 18f
        canvas.drawText("In Words: ${GstEngine.numberToWords(receipt.amount)}", MARGIN, y, regularPaint)
        y += 22f
        canvas.drawText("Payment Mode: ${GstEngine.paymentModeLabel(receipt.paymentMode)}", MARGIN, y, regularPaint)
        if (receipt.invoiceNumber.isNotBlank()) {
            y += 16f
            canvas.drawText("Against Invoice: ${receipt.invoiceNumber}", MARGIN, y, regularPaint)
        }
        if (receipt.referenceNote.isNotBlank()) {
            y += 16f
            canvas.drawText("Ref / Note: ${receipt.referenceNote}", MARGIN, y, regularPaint)
        }
        y += 46f
        canvas.drawText("Authorized Signatory", PAGE_WIDTH - MARGIN, y, rightBold)

        doc.finishPage(page)
        rLogo?.recycle()
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = receipt.receiptNo.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Receipt_${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun writeAndShareTextFile(context: Context, fileName: String, content: String, mimeType: String = "application/json") {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content)
        shareFile(context, file, mimeType, "Export $fileName")
    }

    private fun trimZero(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format("%.2f", v)
}
