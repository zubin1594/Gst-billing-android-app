package com.example.gstbilling.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.gstbilling.domain.BillDocument
import com.example.gstbilling.domain.BillThemeColor
import com.example.gstbilling.domain.BusinessProfile
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.InvoiceType
import com.example.gstbilling.domain.ReceiptRecord
import java.io.File
import java.io.FileOutputStream

object InvoicePdfGenerator {

    private const val PAGE_WIDTH = 595 // A4 @ 72 DPI
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    private fun drawHeaderWaveBanner(
        canvas: Canvas,
        bannerHeight: Float,
        theme: BillThemeColor
    ) {
        val primaryInt = Color.parseColor(theme.primaryHex)
        // Clean solid themed header background with 100% sharp contrast (removed top right diagonal lines)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryInt }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), bannerHeight, bgPaint)
        // Crisp bottom border line
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(theme.tintHex)
            strokeWidth = 1.2f
        }
        canvas.drawLine(0f, bannerHeight, PAGE_WIDTH.toFloat(), bannerHeight, highlightPaint)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int = 3): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        for (paragraph in clean.lines()) {
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var line = ""
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) {
                        result.add(line)
                        if (result.size >= maxLines) return result
                    }
                    line = word
                }
            }
            if (line.isNotEmpty()) {
                result.add(line)
                if (result.size >= maxLines) return result
            }
        }
        return result.take(maxLines)
    }

    private fun drawOwnerSignatureBlock(
        canvas: Canvas,
        sigBitmap: Bitmap?,
        businessName: String,
        rightEdge: Float,
        lineY: Float,
        linePaint: Paint,
        mutedCenterPaint: Paint,
        boldCenterPaint: Paint
    ) {
        val blockWidth = 152f
        val leftX = rightEdge - blockWidth
        val centerX = leftX + blockWidth / 2f

        if (sigBitmap != null) {
            val maxW = 132f
            val maxH = 48f
            val aspect = sigBitmap.width.toFloat() / sigBitmap.height.coerceAtLeast(1)
            var drawW = maxW
            var drawH = drawW / aspect
            if (drawH > maxH) {
                drawH = maxH
                drawW = drawH * aspect
            }
            val dst = RectF(
                centerX - drawW / 2f,
                lineY - drawH - 6f,
                centerX + drawW / 2f,
                lineY - 6f
            )
            canvas.drawBitmap(sigBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawText(
                "For ${businessName.ifBlank { "Authorized Signatory" }.take(24)}",
                centerX,
                lineY - 12f,
                boldCenterPaint
            )
        }
        canvas.drawLine(leftX, lineY, rightEdge, lineY, linePaint)
        canvas.drawText("Authorized Signatory", centerX, lineY + 13f, mutedCenterPaint)
    }

    fun generateInvoicePdf(
        context: Context,
        bill: BillDocument,
        profile: BusinessProfile
    ): File {
        val doc = PdfDocument()
        val theme = BillThemeColor.fromKey(profile.billThemeColor)
        val primaryColor = Color.parseColor(theme.primaryHex)
        val tintBg = Color.parseColor(theme.tintHex)
        val darkText = Color.parseColor("#0F172A")
        val bodyText = Color.parseColor("#334155")
        val mutedText = Color.parseColor("#64748B")
        val borderColor = Color.parseColor("#CBD5E1")
        val subtleRule = Color.parseColor("#E2E8F0")

        val docType = InvoiceType.fromKey(bill.invoiceType)
        val isExportInvoice = docType == InvoiceType.EXPORT_INVOICE
        val isNonGst = docType == InvoiceType.NON_GST_SALE || !bill.options.showGst
        val showGstCols = !isExportInvoice && !isNonGst
        val currency = bill.options.currency.ifBlank { "INR" }
        val fmt = { v: Double -> GstEngine.formatCurrency(v, currency, useRsPrefix = true) }

        val whiteTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val whiteRightBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.8f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val whiteRightMeta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.8f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sectionHeadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bodyText
            textSize = 9.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.2f
        }
        val rightBoldPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightRegularPaint = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightMutedPaint = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
        val centerMutedPaint = Paint(mutedPaint).apply { textAlign = Paint.Align.CENTER }
        val centerBoldPaint = Paint(boldPaint).apply { textAlign = Paint.Align.CENTER; textSize = 8.8f }
        val rulePaint = Paint().apply { color = borderColor; strokeWidth = 0.9f }
        val lightRulePaint = Paint().apply { color = subtleRule; strokeWidth = 0.7f }
        val primaryFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor }
        val tintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintBg }
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        val logoBitmap = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        val sigBitmap = LogoUtils.decodeBase64ToBitmap(profile.signatureBase64)

        // Generate UPI QR synced to remaining amount due (or total if already paid/estimate)
        val totalDue = GstEngine.amountDue(bill)
        val balanceDue = GstEngine.r2((totalDue - bill.paidAmount).coerceAtLeast(0.0))
        val qrAmount = if (balanceDue > 0.01) balanceDue else totalDue
        val upiQrBitmap = if (!isExportInvoice && currency == "INR" && profile.upiId.isNotBlank() && qrAmount > 0.0) {
            UpiQrGenerator.generateUpiQrBitmap(
                upiId = profile.upiId,
                payeeName = profile.businessName,
                amount = qrAmount,
                note = "Bill ${bill.invoiceNumber}",
                sizePx = 220,
                darkColor = primaryColor
            )
        } else null

        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        // ---- 1. Executive Curved-Wave Header Banner ----
        val bannerHeight = 152f
        drawHeaderWaveBanner(canvas, bannerHeight, theme)

        // Top-Left: Logo + Business Name
        var brandTextX = MARGIN
        if (logoBitmap != null) {
            val badgeSize = 42f
            val aspect = logoBitmap.width.toFloat() / logoBitmap.height.coerceAtLeast(1)
            val drawW = (badgeSize * aspect).coerceIn(30f, 64f)
            val badgeRect = RectF(MARGIN, 24f, MARGIN + drawW + 8f, 24f + badgeSize + 6f)
            canvas.drawRoundRect(badgeRect, 7f, 7f, whiteFill)
            canvas.drawBitmap(
                logoBitmap,
                null,
                RectF(badgeRect.left + 4f, badgeRect.top + 3f, badgeRect.right - 4f, badgeRect.bottom - 3f),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            brandTextX = badgeRect.right + 10f
        }

        val bizName = profile.businessName.ifBlank { "Your Business" }
        canvas.drawText(bizName.take(30), brandTextX, 44f, whiteTitlePaint)
        val subTag = when {
            isExportInvoice -> "EXPORT & INTERNATIONAL TRADE"
            docType == InvoiceType.NON_GST_SALE -> "NON-GST COMMERCIAL BILLING"
            profile.gstin.isNotBlank() -> "GSTIN: ${profile.gstin}"
            else -> "COMMERCIAL BILLING"
        }
        canvas.drawText(subTag, brandTextX, 58f, whiteSubPaint)

        // Seller Contact Stack (Bottom-Left inside header)
        var sellerY = 92f
        val sellerAddressLines = wrapText(profile.address, whiteSubPaint, 245f, maxLines = 2)
        sellerAddressLines.forEach { ln ->
            canvas.drawText(ln, MARGIN, sellerY, whiteSubPaint)
            sellerY += 12f
        }
        val sellerLine2 = buildList {
            if (!isExportInvoice && !isNonGst && profile.state.isNotBlank()) {
                add("State: ${profile.state} (${GstEngine.getStateCode(profile.state)})")
            }
            if (isExportInvoice) {
                val iec = bill.orderDetails.iecCode.ifBlank { profile.iecCode }
                if (iec.isNotBlank()) add("IEC: $iec")
            }
            if (profile.phone.isNotBlank()) add("Tel: ${profile.phone}")
        }.joinToString("  |  ")
        if (sellerLine2.isNotBlank()) {
            canvas.drawText(sellerLine2.take(54), MARGIN, sellerY, whiteSubPaint)
            sellerY += 12f
        }
        if (profile.email.isNotBlank()) {
            canvas.drawText("Email: ${profile.email}", MARGIN, sellerY, whiteSubPaint)
        }

        // Top-Right: Big Document Title + Ref No + Date grid
        val headerTitle = when (docType) {
            InvoiceType.TAX_INVOICE -> "INVOICE"
            InvoiceType.PROFORMA -> "PROFORMA INVOICE"
            InvoiceType.QUOTATION -> "ESTIMATE"
            InvoiceType.SALES_ORDER -> "SALES ORDER"
            InvoiceType.DELIVERY_CHALLAN -> "DELIVERY CHALLAN"
            InvoiceType.EXPORT_INVOICE -> "EXPORT INVOICE"
            InvoiceType.NON_GST_SALE -> "CASH MEMO"
            InvoiceType.BILL_OF_SUPPLY -> "BILL OF SUPPLY"
            InvoiceType.CREDIT_NOTE -> "CREDIT NOTE"
            InvoiceType.DEBIT_NOTE -> "DEBIT NOTE"
            InvoiceType.COMPOSITION -> "BILL OF SUPPLY"
        }
        val docTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (headerTitle.length <= 10) 26f else 19f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.03f
        }
        canvas.drawText(headerTitle, PAGE_WIDTH - MARGIN, 52f, docTitlePaint)
        canvas.drawText("Ref No. ${bill.invoiceNumber}", PAGE_WIDTH - MARGIN, 70f, whiteRightBold)

        // Date key-value rows aligned right
        val dateLabelX = PAGE_WIDTH - MARGIN - 96f
        val dateLabelPaint = Paint(whiteRightBold).apply { textSize = 8.4f; textAlign = Paint.Align.LEFT }
        var metaY = 98f
        canvas.drawText("Invoice Date", dateLabelX, metaY, dateLabelPaint)
        canvas.drawText(GstEngine.formatDisplayDate(bill.invoiceDate), PAGE_WIDTH - MARGIN, metaY, whiteRightMeta)
        metaY += 14f
        if (bill.dueDate.isNotBlank()) {
            canvas.drawText("Due Date", dateLabelX, metaY, dateLabelPaint)
            canvas.drawText(GstEngine.formatDisplayDate(bill.dueDate), PAGE_WIDTH - MARGIN, metaY, whiteRightMeta)
            metaY += 14f
        }
        if (isExportInvoice && bill.orderDetails.incoterms.isNotBlank()) {
            canvas.drawText("Incoterms", dateLabelX, metaY, dateLabelPaint)
            canvas.drawText("${bill.orderDetails.incoterms} ($currency)", PAGE_WIDTH - MARGIN, metaY, whiteRightMeta)
        } else if (!isExportInvoice && bill.status == "cancelled") {
            val cancelBadge = Paint(whiteRightBold).apply { color = Color.parseColor("#FCA5A5") }
            canvas.drawText("STATUS: CANCELLED", PAGE_WIDTH - MARGIN, metaY, cancelBadge)
        } else if (bill.createdByUserName.isNotBlank()) {
            canvas.drawText("Prepared By", dateLabelX, metaY, dateLabelPaint)
            canvas.drawText(bill.createdByUserName.take(18), PAGE_WIDTH - MARGIN, metaY, whiteRightMeta)
        }

        // ---- 2. Two-Column "Billed To:" and "Ship To:" / Order Details ----
        var y = bannerHeight + 28f
        val colGap = 28f
        val halfColW = (CONTENT_WIDTH - colGap) / 2f
        val rightColX = MARGIN + halfColW + colGap

        canvas.drawText(if (isExportInvoice) "Billed To (Consignee):" else "Billed To:", MARGIN, y, sectionHeadingPaint)
        canvas.drawText(if (isExportInvoice) "Export & Shipment:" else "Ship To / Order Info:", rightColX, y, sectionHeadingPaint)
        y += 7f
        canvas.drawLine(MARGIN, y, MARGIN + halfColW, y, rulePaint)
        canvas.drawLine(rightColX, y, PAGE_WIDTH - MARGIN, y, rulePaint)
        y += 15f

        var leftY = y
        val buyerName = bill.clientName.ifBlank { if (isExportInvoice) "Overseas Buyer" else "Walk-in Customer" }
        canvas.drawText(buyerName.take(36), MARGIN, leftY, boldPaint)
        leftY += 13f
        wrapText(bill.clientAddress, regularPaint, halfColW, maxLines = 2).forEach { ln ->
            canvas.drawText(ln, MARGIN, leftY, regularPaint)
            leftY += 12f
        }
        val buyerMetaLines = buildList {
            if (showGstCols && bill.clientGstin.isNotBlank()) add("GSTIN: ${bill.clientGstin}")
            if (!isExportInvoice && bill.clientState.isNotBlank()) add("State: ${bill.clientState}")
            val dest = bill.orderDetails.countryOfDestination.ifBlank { bill.clientCountry }
            if (isExportInvoice && dest.isNotBlank()) add("Country: $dest")
            if (bill.clientPhone.isNotBlank()) add("Tel: ${bill.clientPhone}")
        }
        buyerMetaLines.take(3).forEach { ln ->
            canvas.drawText(ln.take(40), MARGIN, leftY, mutedPaint)
            leftY += 11.5f
        }

        var rightY = y
        val od = bill.orderDetails
        val rightLines = if (isExportInvoice) {
            val pkgCount = if (bill.packingList.isNotEmpty()) "${bill.packingList.size} Pkg(s)" else od.totalPackages
            val grossWt = if (bill.packingList.isNotEmpty()) "${trimZero(bill.packingList.sumOf { it.grossWeightKg })} kg" else od.grossWeight
            buildList {
                if (od.countryOfDestination.isNotBlank()) add("Destination: ${od.countryOfDestination}")
                if (od.portOfLoading.isNotBlank() || od.portOfDischarge.isNotBlank()) {
                    add("Ports: ${od.portOfLoading.ifBlank { "—" }} → ${od.portOfDischarge.ifBlank { "—" }}")
                }
                if (od.shippingBillNo.isNotBlank()) add("Shipping Bill: ${od.shippingBillNo}")
                if (od.blAwbNo.isNotBlank() || od.vesselFlightNo.isNotBlank()) {
                    add("BL/Vessel: ${listOf(od.blAwbNo, od.vesselFlightNo).filter { it.isNotBlank() }.joinToString(" / ")}")
                }
                if (pkgCount.isNotBlank() || grossWt.isNotBlank()) {
                    add("Cargo: ${listOf(pkgCount, grossWt).filter { it.isNotBlank() }.joinToString(" • ")}")
                }
                if (currency != "INR" && bill.options.exchangeRate > 0) {
                    add("FX Rate: 1 $currency = Rs. ${bill.options.exchangeRate}")
                }
            }
        } else {
            buildList {
                add(buyerName.take(36))
                val pos = od.placeOfSupply.ifBlank { bill.clientState }
                if (pos.isNotBlank()) add("Place of Supply: $pos")
                if (od.buyerOrderNo.isNotBlank()) add("PO / Order No: ${od.buyerOrderNo}")
                if (od.vehicleNo.isNotBlank()) add("Vehicle / Dispatch: ${od.vehicleNo}")
                if (od.dispatchDocNo.isNotBlank()) add("Dispatch Doc: ${od.dispatchDocNo}")
                if (showGstCols && bill.options.reverseCharge) add("Reverse Charge: Applicable")
                if (docType == InvoiceType.NON_GST_SALE) add("Tax Regime: Non-GST Supply")
            }
        }
        rightLines.take(5).forEachIndexed { idx, ln ->
            canvas.drawText(ln.take(40), rightColX, rightY, if (idx == 0) boldPaint else regularPaint)
            rightY += 12.5f
        }

        y = maxOf(leftY, rightY) + 18f

        // ---- 3. Structured Line Items Table ----
        val colNo = MARGIN + 10f
        val colDesc = MARGIN + 36f
        val colQty = if (showGstCols) MARGIN + 278f else MARGIN + 318f
        val colRate = if (showGstCols) MARGIN + 365f else MARGIN + 412f
        val colGst = MARGIN + 422f
        val colAmt = PAGE_WIDTH - MARGIN - 10f

        val headerH = 26f
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + headerH, primaryFill)
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.0f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
        val thCenter = Paint(thPaint).apply { textAlign = Paint.Align.CENTER }

        val thBaseline = y + 16.5f
        canvas.drawText("No.", colNo, thBaseline, thPaint)
        canvas.drawText("Description", colDesc, thBaseline, thPaint)
        canvas.drawText("Quantity", colQty, thBaseline, thCenter)
        canvas.drawText("Unit Price", colRate, thBaseline, thRight)
        if (showGstCols) {
            canvas.drawText("GST", colGst, thBaseline, thRight)
        }
        canvas.drawText("Amount", colAmt, thBaseline, thRight)
        y += headerH

        val maxItemsOnPage = 12
        val itemsToDraw = bill.items.take(maxItemsOnPage)
        itemsToDraw.forEachIndexed { i, item ->
            val comp = bill.totals.lines.getOrNull(i)
            val lineTotal = if (showGstCols) {
                (comp?.taxable ?: (item.quantity * item.rate)) + (comp?.tax ?: 0.0) + (comp?.cess ?: 0.0)
            } else {
                comp?.taxable ?: (item.quantity * item.rate)
            }
            val hasSubline = item.hsn.isNotBlank() || item.description.isNotBlank()
            val rowH = if (hasSubline) 28f else 22f

            if (i % 2 == 0) {
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, tintFill)
            }
            val textY = y + 14.5f
            canvas.drawText("${i + 1}", colNo + 2f, textY, regularPaint)
            val nameMaxChars = if (showGstCols) 34 else 40
            canvas.drawText(item.name.ifBlank { "Item ${i + 1}" }.take(nameMaxChars), colDesc, textY, boldPaint)
            if (hasSubline) {
                val sub = buildList {
                    if (item.hsn.isNotBlank()) add(if (isExportInvoice) "HS: ${item.hsn}" else "HSN: ${item.hsn}")
                    if (item.description.isNotBlank()) add(item.description.take(28))
                }.joinToString(" • ")
                canvas.drawText(sub.take(42), colDesc, textY + 10f, mutedPaint)
            }
            canvas.drawText("${trimZero(item.quantity)} ${item.unit}".trim(), colQty, textY, Paint(regularPaint).apply { textAlign = Paint.Align.CENTER })
            canvas.drawText(fmt(item.rate), colRate, textY, rightRegularPaint)
            if (showGstCols) {
                canvas.drawText("${trimZero(item.taxPercent)}%", colGst, textY, rightMutedPaint)
            }
            canvas.drawText(fmt(lineTotal), colAmt, textY, rightBoldPaint)

            y += rowH
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, lightRulePaint)
        }
        if (bill.items.size > maxItemsOnPage) {
            canvas.drawText("+ ${bill.items.size - maxItemsOnPage} additional item(s)", colDesc, y + 13f, mutedPaint)
            y += 18f
        }

        // ---- 4. Totals Summary (Right) + Amount in Words (Left) ----
        y += 16f
        val totalsStartY = y
        val labelX = MARGIN + 275f
        val valX = PAGE_WIDTH - MARGIN - 10f
        val totals = bill.totals

        fun drawSummaryLine(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, labelX, y, if (bold) boldPaint else regularPaint)
            canvas.drawText(value, valX, y, if (bold) rightBoldPaint else rightRegularPaint)
            y += 16f
        }

        drawSummaryLine(if (showGstCols) "Subtotal (Taxable)" else "Subtotal", fmt(totals.taxableAmount))
        if (totals.totalDiscount > 0.0) drawSummaryLine("Item Discount", "-${fmt(totals.totalDiscount)}")
        if (totals.invoiceDiscountAmount > 0.0) drawSummaryLine("Bill Discount", "-${fmt(totals.invoiceDiscountAmount)}")
        if (totals.shippingCharges > 0.0) drawSummaryLine("Shipping / Freight", fmt(totals.shippingCharges))
        if (showGstCols) {
            if (totals.cgst > 0.0) drawSummaryLine("CGST", fmt(totals.cgst))
            if (totals.sgst > 0.0) drawSummaryLine("SGST", fmt(totals.sgst))
            if (totals.utgst > 0.0) drawSummaryLine("UTGST", fmt(totals.utgst))
            if (totals.igst > 0.0) drawSummaryLine("IGST", fmt(totals.igst))
            if (totals.cess > 0.0) drawSummaryLine("Cess", fmt(totals.cess))
            if (totals.tcsAmount > 0.0) drawSummaryLine("TCS (${bill.options.tcsSection})", fmt(totals.tcsAmount))
        }
        if (totals.roundOff != 0.0) drawSummaryLine("Round Off", fmt(totals.roundOff))

        // Highlighted "Amount Due" Box matching reference design
        y += 4f
        val dueBoxTop = y - 13f
        val dueBoxBottom = y + 13f
        val dueBoxRect = RectF(PAGE_WIDTH - MARGIN - 132f, dueBoxTop, PAGE_WIDTH - MARGIN, dueBoxBottom)
        canvas.drawRoundRect(dueBoxRect, 4f, 4f, tintFill)
        val dueLabelPaint = Paint(boldPaint).apply { textSize = 10.5f; color = darkText }
        val dueValPaint = Paint(rightBoldPaint).apply { textSize = 12.5f; color = primaryColor }
        val finalLabel = if (bill.paidAmount > 0.01 && balanceDue > 0.01) "Balance Due" else "Amount Due"
        val finalAmountToHighlight = if (bill.paidAmount > 0.01 && balanceDue > 0.01) balanceDue else totals.total
        canvas.drawText(finalLabel, labelX, y + 4f, dueLabelPaint)
        canvas.drawText(fmt(finalAmountToHighlight), valX, y + 4.5f, dueValPaint)
        y += 24f

        if (bill.paidAmount > 0.01) {
            drawSummaryLine("Grand Total", fmt(totals.total))
            drawSummaryLine("Received (${if (balanceDue <= 0.01) "Paid" else "Partial"})", fmt(bill.paidAmount))
        }
        if (isExportInvoice && currency != "INR" && bill.options.exchangeRate > 0) {
            val inrEq = GstEngine.r2(totals.total * bill.options.exchangeRate)
            drawSummaryLine("INR Equivalent", GstEngine.formatCurrency(inrEq, "INR", useRsPrefix = true), bold = true)
        }
        if (showGstCols && totals.tdsAmount > 0.0) {
            drawSummaryLine("Less TDS (${bill.options.tdsSection})", "-${fmt(totals.tdsAmount)}")
            drawSummaryLine("Net Receivable", fmt(totals.netReceivable), bold = true)
        }

        // Amount in Words on Left beside totals
        if (bill.options.showAmountWords && currency == "INR") {
            var wordsY = totalsStartY
            canvas.drawText("Amount in Words:", MARGIN, wordsY, mutedPaint)
            wordsY += 12f
            wrapText(GstEngine.numberToWords(totals.total), boldPaint, 248f, maxLines = 3).forEach { ln ->
                canvas.drawText(ln, MARGIN, wordsY, Paint(boldPaint).apply { textSize = 8.4f })
                wordsY += 11f
            }
        }

        // ---- 5. Bottom Section: Payment Info + Dynamic UPI QR (Left/Center) & Owner Signature (Right) ----
        // Ensure bottomSectionY is ALWAYS safely below the totals and Amount Due box
        val bottomSectionY = maxOf(y + 24f, 620f).coerceAtMost(PAGE_HEIGHT - 170f)
        var payY = bottomSectionY

        val showQr = upiQrBitmap != null
        val leftColMaxW = if (showQr) 180f else 280f

        val swift = bill.orderDetails.swiftCode.ifBlank { profile.swiftCode }
        val hasBank = bill.options.showBankDetails && (
            profile.bankName.isNotBlank() || profile.accountNumber.isNotBlank() ||
                profile.upiId.isNotBlank() || swift.isNotBlank()
            )

        if (hasBank) {
            canvas.drawText("Payment Info", MARGIN, payY, sectionHeadingPaint)
            payY += 13f
            if (profile.bankName.isNotBlank()) {
                canvas.drawText("Bank: ${profile.bankName.take(24)}", MARGIN, payY, regularPaint)
                payY += 11.5f
            }
            if (profile.accountNumber.isNotBlank()) {
                canvas.drawText("A/c No: ${profile.accountNumber}", MARGIN, payY, regularPaint)
                payY += 11.5f
            }
            if (profile.ifsc.isNotBlank() || swift.isNotBlank()) {
                val codes = listOfNotNull(
                    profile.ifsc.takeIf { it.isNotBlank() }?.let { "IFSC: $it" },
                    swift.takeIf { it.isNotBlank() }?.let { "SWIFT: $it" }
                ).joinToString(" | ")
                canvas.drawText(codes.take(28), MARGIN, payY, mutedPaint)
                payY += 11.5f
            }
            if (!isExportInvoice && profile.upiId.isNotBlank()) {
                canvas.drawText("UPI: ${profile.upiId.take(26)}", MARGIN, payY, boldPaint)
                payY += 11.5f
            }
        }

        // Draw Auto-Synced UPI QR Code in its dedicated card with generous padding & border
        if (showQr && upiQrBitmap != null) {
            val qrLeft = MARGIN + leftColMaxW + 18f
            val qrTop = bottomSectionY + 2f
            val qrBoxSize = 64f
            val qrCardW = qrBoxSize + 18f
            val qrCardH = qrBoxSize + 26f
            val qrCard = RectF(qrLeft, qrTop, qrLeft + qrCardW, qrTop + qrCardH)

            // Clean white card background with themed border
            canvas.drawRoundRect(qrCard, 8f, 8f, whiteFill)
            val qrBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColor
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            canvas.drawRoundRect(qrCard, 8f, 8f, qrBorder)
            // QR bitmap centered with 9pt inner padding
            canvas.drawBitmap(
                upiQrBitmap,
                null,
                RectF(qrLeft + 9f, qrTop + 6f, qrLeft + 9f + qrBoxSize, qrTop + 6f + qrBoxSize),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            val qrCap = Paint(boldPaint).apply { textSize = 7.0f; textAlign = Paint.Align.CENTER; color = primaryColor }
            val qrAmtCap = Paint(boldPaint).apply { textSize = 7.4f; textAlign = Paint.Align.CENTER; color = darkText }
            canvas.drawText("SCAN & PAY UPI", qrLeft + qrCardW / 2f, qrTop + qrBoxSize + 13f, qrCap)
            canvas.drawText(fmt(qrAmount), qrLeft + qrCardW / 2f, qrTop + qrBoxSize + 22f, qrAmtCap)
        }

        // Notes / Terms strictly quarantined in left column so it NEVER overlaps the QR card
        val notesText = bill.notes.ifBlank { bill.terms }
        if (notesText.isNotBlank()) {
            val noteStartY = if (hasBank) payY + 8f else bottomSectionY
            val noteMaxW = if (showQr) leftColMaxW else (PAGE_WIDTH - MARGIN - 170f)
            canvas.drawText("Notes", MARGIN, noteStartY, sectionHeadingPaint)
            var ny = noteStartY + 11.5f
            wrapText(notesText, mutedPaint, noteMaxW, maxLines = 3).forEach { ln ->
                if (ny < PAGE_HEIGHT - 46f) {
                    canvas.drawText(ln, MARGIN, ny, mutedPaint)
                    ny += 10.5f
                }
            }
        }

        // Owner Signature on Right
        drawOwnerSignatureBlock(
            canvas = canvas,
            sigBitmap = sigBitmap,
            businessName = bizName,
            rightEdge = PAGE_WIDTH - MARGIN,
            lineY = minOf(bottomSectionY + 84f, PAGE_HEIGHT - 64f),
            linePaint = rulePaint,
            mutedCenterPaint = centerMutedPaint,
            boldCenterPaint = centerBoldPaint
        )

        // ---- 6. Clean Footer Bar ----
        val footerRuleY = PAGE_HEIGHT - 42f
        canvas.drawLine(MARGIN, footerRuleY, PAGE_WIDTH - MARGIN, footerRuleY, lightRulePaint)
        val footerLeft = when (docType) {
            InvoiceType.COMPOSITION -> "Composition taxable person — not eligible to collect tax (Rule 46A)"
            InvoiceType.EXPORT_INVOICE -> "Thank you for your international business"
            else -> "Thank you for choosing ${bizName.take(28)}"
        }
        canvas.drawText(footerLeft, MARGIN, PAGE_HEIGHT - 24f, Paint(boldPaint).apply { textSize = 8.2f })
        val footerContact = listOfNotNull(
            profile.email.takeIf { it.isNotBlank() }?.let { "Email: $it" },
            profile.phone.takeIf { it.isNotBlank() }?.let { "Tel: $it" }
        ).joinToString("  |  ")
        if (footerContact.isNotBlank()) {
            canvas.drawText(footerContact.take(52), PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 24f, rightMutedPaint)
        }

        doc.finishPage(page)
        logoBitmap?.recycle()
        sigBitmap?.recycle()
        upiQrBitmap?.recycle()

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = bill.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Invoice_${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates a dedicated commercial Export Packing List PDF with Box / Bag numbers,
     * package types, contents, quantity, individual Net & Gross weights, theme color & owner signature.
     */
    fun generatePackingListPdf(
        context: Context,
        bill: BillDocument,
        profile: BusinessProfile
    ): File {
        val doc = PdfDocument()
        val theme = BillThemeColor.fromKey(profile.billThemeColor)
        val primaryColor = Color.parseColor(theme.primaryHex)
        val tintBg = Color.parseColor(theme.tintHex)
        val darkText = Color.parseColor("#0F172A")
        val mutedText = Color.parseColor("#64748B")
        val borderColor = Color.parseColor("#CBD5E1")

        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText; textSize = 9.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkText; textSize = 9f }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; textSize = 8.2f }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightRegular = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT }
        val centerMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.CENTER }
        val centerBold = Paint(boldPaint).apply { textAlign = Paint.Align.CENTER; textSize = 8.8f }
        val linePaint = Paint().apply { color = borderColor; strokeWidth = 0.9f }
        val accentPaint = Paint().apply { color = primaryColor }
        val boxFill = Paint().apply { color = tintBg }
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        val logoBitmap = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        val sigBitmap = LogoUtils.decodeBase64ToBitmap(profile.signatureBase64)
        val rows = bill.packingList
        val rowsPerPage = 20
        val totalPages = maxOf(1, (rows.size + rowsPerPage - 1) / rowsPerPage)

        val totalQty = rows.sumOf { it.quantity }
        val totalNet = rows.sumOf { it.netWeightKg }
        val totalGross = rows.sumOf { it.grossWeightKg }

        for (pageIdx in 0 until totalPages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create())
            val canvas = page.canvas

            val bannerH = 122f
            drawHeaderWaveBanner(canvas, bannerH, theme)

            var sellerX = MARGIN
            if (logoBitmap != null) {
                val badgeH = 38f
                val lw = (badgeH * logoBitmap.width.toFloat() / logoBitmap.height.coerceAtLeast(1)).coerceIn(28f, 60f)
                val rect = RectF(MARGIN, 22f, MARGIN + lw + 8f, 22f + badgeH + 6f)
                canvas.drawRoundRect(rect, 6f, 6f, whiteFill)
                canvas.drawBitmap(logoBitmap, null, RectF(rect.left + 4f, rect.top + 3f, rect.right - 4f, rect.bottom - 3f), Paint(Paint.FILTER_BITMAP_FLAG))
                sellerX = rect.right + 10f
            }

            val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 15f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0"); textSize = 8.4f }
            val whiteRight = Paint(whiteTitle).apply { textAlign = Paint.Align.RIGHT; textSize = 20f }
            val whiteRightSub = Paint(whiteSub).apply { textAlign = Paint.Align.RIGHT }

            canvas.drawText(profile.businessName.ifBlank { "Exporter" }.take(30), sellerX, 42f, whiteTitle)
            canvas.drawText("PACKING LIST", PAGE_WIDTH - MARGIN, 46f, whiteRight)
            canvas.drawText("Invoice Ref: ${bill.invoiceNumber}", PAGE_WIDTH - MARGIN, 64f, Paint(whiteRightSub).apply { typeface = Typeface.DEFAULT_BOLD; color = Color.WHITE })
            canvas.drawText("Date: ${GstEngine.formatDisplayDate(bill.invoiceDate)}  •  Page ${pageIdx + 1}/$totalPages", PAGE_WIDTH - MARGIN, 80f, whiteRightSub)

            if (profile.address.isNotBlank()) {
                canvas.drawText(profile.address.take(56), MARGIN, 82f, whiteSub)
            }
            val expInfo = listOfNotNull(
                profile.phone.takeIf { it.isNotBlank() }?.let { "Tel: $it" },
                profile.email.takeIf { it.isNotBlank() }?.let { "Email: $it" },
                bill.orderDetails.iecCode.ifBlank { profile.iecCode }.takeIf { it.isNotBlank() }?.let { "IEC: $it" }
            ).joinToString("  |  ")
            if (expInfo.isNotBlank()) {
                canvas.drawText(expInfo.take(62), MARGIN, 97f, whiteSub)
            }

            var y = bannerH + 24f
            val od = bill.orderDetails
            val colW = (CONTENT_WIDTH - 24f) / 2f
            val rightX = MARGIN + colW + 24f

            canvas.drawText("Consignee / Buyer:", MARGIN, y, boldPaint)
            canvas.drawText("Shipment Details:", rightX, y, boldPaint)
            y += 6f
            canvas.drawLine(MARGIN, y, MARGIN + colW, y, linePaint)
            canvas.drawLine(rightX, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 14f

            val destCountry = od.countryOfDestination.ifBlank { bill.clientCountry }
            canvas.drawText(bill.clientName.ifBlank { "Overseas Buyer" }.take(36), MARGIN, y, boldPaint)
            if (bill.clientAddress.isNotBlank()) canvas.drawText(bill.clientAddress.take(44), MARGIN, y + 13f, regularPaint)
            val buyerFoot = listOfNotNull(
                destCountry.takeIf { it.isNotBlank() }?.let { "Country: $it" },
                bill.clientPhone.takeIf { it.isNotBlank() }?.let { "Tel: $it" }
            ).joinToString("  |  ")
            if (buyerFoot.isNotBlank()) canvas.drawText(buyerFoot, MARGIN, y + 26f, mutedPaint)

            val s1 = listOfNotNull(od.portOfLoading.takeIf { it.isNotBlank() }?.let { "POL: $it" }, od.portOfDischarge.takeIf { it.isNotBlank() }?.let { "POD: $it" }).joinToString(" | ")
            val s2 = listOfNotNull(od.vesselFlightNo.takeIf { it.isNotBlank() }?.let { "Vessel: $it" }, od.containerNo.takeIf { it.isNotBlank() }?.let { "Cont: $it" }).joinToString(" | ")
            val s3 = listOfNotNull(od.blAwbNo.takeIf { it.isNotBlank() }?.let { "BL/AWB: $it" }, od.incoterms.takeIf { it.isNotBlank() }?.let { "Terms: $it" }).joinToString(" | ")
            if (s1.isNotBlank()) canvas.drawText(s1.take(38), rightX, y, regularPaint)
            if (s2.isNotBlank()) canvas.drawText(s2.take(38), rightX, y + 13f, mutedPaint)
            if (s3.isNotBlank()) canvas.drawText(s3.take(38), rightX, y + 26f, mutedPaint)

            y += 46f

            val cBox = MARGIN + 8f
            val cType = MARGIN + 84f
            val cDesc = MARGIN + 140f
            val cQty = MARGIN + 318f
            val cNet = MARGIN + 382f
            val cGross = MARGIN + 446f
            val cDim = PAGE_WIDTH - MARGIN - 8f

            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f, accentPaint)
            val hPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 8.4f }
            val hRight = Paint(hPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("Box / Bag No", cBox, y + 15.5f, hPaint)
            canvas.drawText("Type", cType, y + 15.5f, hPaint)
            canvas.drawText("Contents", cDesc, y + 15.5f, hPaint)
            canvas.drawText("Qty", cQty, y + 15.5f, hRight)
            canvas.drawText("Net (kg)", cNet, y + 15.5f, hRight)
            canvas.drawText("Gross (kg)", cGross, y + 15.5f, hRight)
            canvas.drawText("Dim", cDim, y + 15.5f, hRight)
            y += 24f

            val pageRows = rows.drop(pageIdx * rowsPerPage).take(rowsPerPage)
            if (pageRows.isEmpty()) {
                canvas.drawText("No packing boxes or bags added yet.", cBox, y + 16f, mutedPaint)
                y += 24f
            } else {
                pageRows.forEachIndexed { idx, box ->
                    val rH = 22f
                    if (idx % 2 == 0) canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rH, boxFill)
                    val ty = y + 14.5f
                    canvas.drawText(box.boxNumber.ifBlank { "#${pageIdx * rowsPerPage + idx + 1}" }.take(12), cBox, ty, boldPaint)
                    canvas.drawText(box.packageType.take(9), cType, ty, regularPaint)
                    canvas.drawText(box.itemDescription.take(28), cDesc, ty, regularPaint)
                    canvas.drawText("${trimZero(box.quantity)} ${box.unit}".take(11), cQty, ty, rightRegular)
                    canvas.drawText(trimZero(box.netWeightKg), cNet, ty, rightRegular)
                    canvas.drawText(trimZero(box.grossWeightKg), cGross, ty, rightBold)
                    canvas.drawText(box.dimensions.take(10), cDim, ty, Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT })
                    y += rH
                }
            }

            if (pageIdx == totalPages - 1) {
                y += 8f
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f, accentPaint)
                val tLeft = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9.2f }
                val tRight = Paint(tLeft).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText("TOTAL: ${rows.size} Package(s)", cBox, y + 15.5f, tLeft)
                canvas.drawText(trimZero(totalQty), cQty, y + 15.5f, tRight)
                canvas.drawText("${trimZero(totalNet)} kg", cNet, y + 15.5f, tRight)
                canvas.drawText("${trimZero(totalGross)} kg", cGross, y + 15.5f, tRight)
                y += 36f

                if (od.shippingMarks.isNotBlank()) {
                    canvas.drawText("Shipping Marks: ${od.shippingMarks.take(78)}", MARGIN, y, mutedPaint)
                }

                drawOwnerSignatureBlock(
                    canvas = canvas,
                    sigBitmap = sigBitmap,
                    businessName = profile.businessName,
                    rightEdge = PAGE_WIDTH - MARGIN,
                    lineY = maxOf(y + 52f, PAGE_HEIGHT - 68f).coerceAtMost(PAGE_HEIGHT - 62f),
                    linePaint = linePaint,
                    mutedCenterPaint = centerMuted,
                    boldCenterPaint = centerBold
                )
            }

            doc.finishPage(page)
        }
        logoBitmap?.recycle()
        sigBitmap?.recycle()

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
        val theme = BillThemeColor.fromKey(profile.billThemeColor)
        val primaryColor = Color.parseColor(theme.primaryHex)
        val tintBg = Color.parseColor(theme.tintHex)

        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, 450, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val bannerH = 96f
        drawHeaderWaveBanner(canvas, bannerH, theme)

        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 15.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val whiteRight = Paint(whiteTitle).apply { textAlign = Paint.Align.RIGHT; textSize = 18f }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0"); textSize = 8.5f }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textSize = 10.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155"); textSize = 9.5f }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); textSize = 8.5f }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val centerMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.CENTER }
        val centerBold = Paint(boldPaint).apply { textAlign = Paint.Align.CENTER; textSize = 8.8f }
        val rulePaint = Paint().apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.9f }

        val rLogo = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        val rSig = LogoUtils.decodeBase64ToBitmap(profile.signatureBase64)

        var titleX = MARGIN
        if (rLogo != null) {
            val lh = 34f
            val lw = (lh * rLogo.width.toFloat() / rLogo.height.coerceAtLeast(1)).coerceIn(24f, 56f)
            val rect = RectF(MARGIN, 24f, MARGIN + lw + 8f, 24f + lh + 6f)
            canvas.drawRoundRect(rect, 6f, 6f, Paint().apply { color = Color.WHITE })
            canvas.drawBitmap(rLogo, null, RectF(rect.left + 4f, rect.top + 3f, rect.right - 4f, rect.bottom - 3f), Paint(Paint.FILTER_BITMAP_FLAG))
            titleX = rect.right + 10f
        }
        canvas.drawText(profile.businessName.ifBlank { "Your Business" }.take(28), titleX, 46f, whiteTitle)
        if (profile.phone.isNotBlank() || profile.email.isNotBlank()) {
            canvas.drawText(listOf(profile.phone, profile.email).filter { it.isNotBlank() }.joinToString(" | ").take(48), titleX, 62f, whiteSub)
        }
        canvas.drawText("PAYMENT RECEIPT", PAGE_WIDTH - MARGIN, 46f, whiteRight)
        canvas.drawText("Receipt No: ${receipt.receiptNo}", PAGE_WIDTH - MARGIN, 64f, Paint(whiteSub).apply { textAlign = Paint.Align.RIGHT; color = Color.WHITE })

        var y = bannerH + 28f
        canvas.drawText("Received With Thanks From:", MARGIN, y, mutedPaint)
        canvas.drawText("Date: ${GstEngine.formatDisplayDate(receipt.date)}", PAGE_WIDTH - MARGIN, y, rightBold)
        y += 16f
        canvas.drawText(receipt.clientName.ifBlank { "Client" }, MARGIN, y, Paint(boldPaint).apply { textSize = 13f })
        y += 24f

        val amtRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 48f)
        canvas.drawRoundRect(amtRect, 8f, 8f, Paint().apply { color = tintBg })
        canvas.drawText("Amount Received", MARGIN + 14f, y + 18f, mutedPaint)
        canvas.drawText(
            GstEngine.formatCurrency(receipt.amount, useRsPrefix = true),
            MARGIN + 14f,
            y + 38f,
            Paint(boldPaint).apply { textSize = 16f; color = primaryColor }
        )
        canvas.drawText(
            "Mode: ${GstEngine.paymentModeLabel(receipt.paymentMode)}",
            PAGE_WIDTH - MARGIN - 14f,
            y + 32f,
            rightBold
        )
        y += 66f

        canvas.drawText("In Words: ${GstEngine.numberToWords(receipt.amount).take(82)}", MARGIN, y, regularPaint)
        y += 18f
        if (receipt.invoiceNumber.isNotBlank()) {
            canvas.drawText("Against Invoice: ${receipt.invoiceNumber}", MARGIN, y, boldPaint)
            y += 16f
        }
        if (receipt.referenceNote.isNotBlank()) {
            canvas.drawText("Ref / Note: ${receipt.referenceNote.take(70)}", MARGIN, y, regularPaint)
        }

        drawOwnerSignatureBlock(
            canvas = canvas,
            sigBitmap = rSig,
            businessName = profile.businessName,
            rightEdge = PAGE_WIDTH - MARGIN,
            lineY = 408f,
            linePaint = rulePaint,
            mutedCenterPaint = centerMuted,
            boldCenterPaint = centerBold
        )

        doc.finishPage(page)
        rLogo?.recycle()
        rSig?.recycle()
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
