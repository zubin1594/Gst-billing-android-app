package com.example.gstbilling.utils

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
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

        val primaryColor = Color.parseColor("#1E40AF")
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

        var y = 34f
        val docType = InvoiceType.fromKey(bill.invoiceType)

        // Left: Business Name & Details
        canvas.drawText(profile.businessName.ifBlank { "Your Business" }, MARGIN, y, titlePaint)
        // Right: Document Title
        val docTitlePaint = Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT; textSize = 15f }
        canvas.drawText(docType.documentTitle, PAGE_WIDTH - MARGIN, y, docTitlePaint)
        y += 16f

        if (profile.address.isNotBlank()) {
            canvas.drawText(profile.address.take(65), MARGIN, y, mutedPaint)
            y += 12f
        }
        val sellerMeta = buildList {
            if (profile.gstin.isNotBlank()) add("GSTIN: ${profile.gstin}")
            if (profile.state.isNotBlank()) add("State: ${profile.state} (${GstEngine.getStateCode(profile.state)})")
            if (profile.phone.isNotBlank()) add("Ph: ${profile.phone}")
        }.joinToString("  |  ")
        if (sellerMeta.isNotBlank()) {
            canvas.drawText(sellerMeta, MARGIN, y, mutedPaint)
            y += 12f
        }
        if (profile.email.isNotBlank()) {
            canvas.drawText("Email: ${profile.email}", MARGIN, y, mutedPaint)
            y += 12f
        }

        // Invoice metadata on right
        var metaY = 50f
        canvas.drawText("Invoice No: ${bill.invoiceNumber}", PAGE_WIDTH - MARGIN, metaY, rightBoldPaint)
        metaY += 13f
        canvas.drawText("Date: ${GstEngine.formatDisplayDate(bill.invoiceDate)}", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
        metaY += 13f
        if (bill.dueDate.isNotBlank()) {
            canvas.drawText("Due Date: ${GstEngine.formatDisplayDate(bill.dueDate)}", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
            metaY += 13f
        }
        val pos = bill.orderDetails.placeOfSupply.ifBlank { bill.clientState }
        if (pos.isNotBlank()) {
            canvas.drawText("Place of Supply: $pos", PAGE_WIDTH - MARGIN, metaY, rightRegularPaint)
            metaY += 13f
        }

        y = maxOf(y, metaY) + 8f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 12f

        // Bill To Box
        val boxTop = y
        canvas.drawRect(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxTop + 56f, boxFillPaint)
        canvas.drawLine(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxTop, linePaint)
        canvas.drawLine(MARGIN, boxTop + 56f, PAGE_WIDTH - MARGIN, boxTop + 56f, linePaint)

        y = boxTop + 14f
        canvas.drawText("BILL TO", MARGIN + 8f, y, mutedPaint)
        if (bill.status == "cancelled") {
            val cancelPaint = Paint(rightBoldPaint).apply { color = Color.RED; textSize = 12f }
            canvas.drawText("CANCELLED", PAGE_WIDTH - MARGIN - 8f, y, cancelPaint)
        } else if (bill.options.reverseCharge) {
            canvas.drawText("Reverse Charge: Yes", PAGE_WIDTH - MARGIN - 8f, y, rightBoldPaint)
        }
        y += 14f
        canvas.drawText(bill.clientName.ifBlank { "Walk-in Customer" }, MARGIN + 8f, y, boldPaint)
        y += 12f
        if (bill.clientAddress.isNotBlank()) {
            canvas.drawText(bill.clientAddress.take(75), MARGIN + 8f, y, mutedPaint)
            y += 11f
        }
        val buyerMeta = buildList {
            if (bill.clientGstin.isNotBlank()) add("GSTIN: ${bill.clientGstin}")
            if (bill.clientState.isNotBlank()) add("State: ${bill.clientState}")
            if (bill.clientPhone.isNotBlank()) add("Ph: ${bill.clientPhone}")
        }.joinToString("  |  ")
        if (buyerMeta.isNotBlank()) {
            canvas.drawText(buyerMeta, MARGIN + 8f, y, mutedPaint)
        }

        y = boxTop + 70f

        // Line Items Table Header
        val colName = MARGIN + 4f
        val colHsn = 250f
        val colQty = 325f
        val colRate = 395f
        val colGst = 460f
        val colAmt = PAGE_WIDTH - MARGIN - 4f

        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, accentBarPaint)
        val headerPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9f }
        val headerRight = Paint(headerPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("#  Item & Description", colName, y + 13.5f, headerPaint)
        canvas.drawText("HSN/SAC", colHsn, y + 13.5f, headerPaint)
        canvas.drawText("Qty", colQty, y + 13.5f, headerRight)
        canvas.drawText("Rate", colRate, y + 13.5f, headerRight)
        canvas.drawText("GST%", colGst, y + 13.5f, headerRight)
        canvas.drawText("Amount", colAmt, y + 13.5f, headerRight)
        y += 26f

        val maxItems = minOf(bill.items.size, 18)
        for (i in 0 until maxItems) {
            val item = bill.items[i]
            val comp = bill.totals.lines.getOrNull(i)
            val lineTotal = (comp?.taxable ?: (item.quantity * item.rate)) + (comp?.tax ?: 0.0) + (comp?.cess ?: 0.0)
            if (i % 2 == 1) {
                canvas.drawRect(MARGIN, y - 11f, PAGE_WIDTH - MARGIN, y + 6f, boxFillPaint)
            }
            canvas.drawText("${i + 1}. ${item.name.take(32)}", colName, y, regularPaint)
            canvas.drawText(item.hsn.take(10), colHsn, y, mutedPaint)
            canvas.drawText("${trimZero(item.quantity)} ${item.unit}", colQty, y, rightRegularPaint)
            canvas.drawText(fmt(item.rate), colRate, y, rightRegularPaint)
            canvas.drawText("${trimZero(item.taxPercent)}%", colGst, y, rightRegularPaint)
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

        drawTotalRow("Taxable Value", fmt(totals.taxableAmount))
        if (totals.totalDiscount > 0.0) drawTotalRow("Discount", "-${fmt(totals.totalDiscount)}")
        if (totals.cgst > 0.0) drawTotalRow("CGST", fmt(totals.cgst))
        if (totals.sgst > 0.0) drawTotalRow("SGST", fmt(totals.sgst))
        if (totals.utgst > 0.0) drawTotalRow("UTGST", fmt(totals.utgst))
        if (totals.igst > 0.0) drawTotalRow("IGST", fmt(totals.igst))
        if (totals.cess > 0.0) drawTotalRow("Cess", fmt(totals.cess))
        if (totals.tcsAmount > 0.0) drawTotalRow("TCS (${bill.options.tcsSection})", fmt(totals.tcsAmount))
        if (totals.invoiceDiscountAmount > 0.0) drawTotalRow("Bill Discount", "-${fmt(totals.invoiceDiscountAmount)}")
        if (totals.roundOff != 0.0) drawTotalRow("Round Off", fmt(totals.roundOff))

        // Grand Total Pill
        canvas.drawRect(labelX - 8f, y - 10f, PAGE_WIDTH - MARGIN, y + 10f, accentBarPaint)
        val grandLeft = Paint(boldPaint).apply { color = Color.WHITE; textSize = 11f }
        val grandRight = Paint(grandLeft).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("TOTAL", labelX, y + 4f, grandLeft)
        canvas.drawText(fmt(totals.total), valX, y + 4f, grandRight)
        y += 22f

        if (totals.tdsAmount > 0.0) {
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
        if (bill.options.showBankDetails && (profile.bankName.isNotBlank() || profile.accountNumber.isNotBlank() || profile.upiId.isNotBlank())) {
            canvas.drawText("Bank & Payment Details", MARGIN, leftY, boldPaint)
            leftY += 12f
            if (profile.bankName.isNotBlank()) {
                canvas.drawText("Bank: ${profile.bankName}", MARGIN, leftY, mutedPaint); leftY += 11f
            }
            if (profile.accountNumber.isNotBlank()) {
                canvas.drawText("A/c No: ${profile.accountNumber}   IFSC: ${profile.ifsc}", MARGIN, leftY, mutedPaint); leftY += 11f
            }
            if (profile.upiId.isNotBlank()) {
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
            canvas.drawText("Generated offline by GST Billing", MARGIN, PAGE_HEIGHT - 24f, mutedPaint)
        }

        doc.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = bill.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Invoice_${safeName}.pdf")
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

        val primaryColor = Color.parseColor("#1E40AF")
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
        canvas.drawText(profile.businessName.ifBlank { "Your Business" }, MARGIN, y, titlePaint)
        canvas.drawText("PAYMENT RECEIPT", PAGE_WIDTH - MARGIN, y, Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT })
        y += 22f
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
