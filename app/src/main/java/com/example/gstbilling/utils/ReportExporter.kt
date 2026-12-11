package com.example.gstbilling.utils

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.gstbilling.domain.BusinessProfile
import java.io.File
import java.io.FileOutputStream

data class ReportSheet(
    val sheetName: String,
    val columns: List<String>,
    val rows: List<List<String>>,
    val footerRow: List<String>? = null
)

data class ReportExportPayload(
    val title: String,
    val subtitle: String = "",
    val periodLabel: String,
    val fileBaseName: String,
    val summaryMetrics: List<Pair<String, String>> = emptyList(),
    val columns: List<String>,
    val rows: List<List<String>>,
    val footerRow: List<String>? = null,
    val extraSheets: List<ReportSheet> = emptyList()
)

object ReportExporter {

    /**
     * Generates a styled, multi-page A4 Landscape (for wide tables) or Portrait PDF
     * including the Business Logo, Business Name/GSTIN, Period Range, Summary KPIs,
     * and full paginated data table.
     */
    fun exportToPdf(
        context: Context,
        profile: BusinessProfile,
        report: ReportExportPayload
    ): File {
        val landscape = report.columns.size >= 6
        val pageWidth = if (landscape) 842 else 595
        val pageHeight = if (landscape) 595 else 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2

        val primaryColor = Color.parseColor("#1E40AF")
        val headerBgColor = Color.parseColor("#1E3A8A")
        val zebraBgColor = Color.parseColor("#F8FAFC")
        val footerBgColor = Color.parseColor("#EFF6FF")
        val darkText = Color.parseColor("#0F172A")
        val mutedText = Color.parseColor("#475569")
        val borderColor = Color.parseColor("#CBD5E1")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.5f
        }
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (report.columns.size > 8) 7.5f else 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = if (report.columns.size > 8) 7.5f else 8.5f
        }
        val tdBoldPaint = Paint(tdPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val accentPaint = Paint().apply { color = primaryColor }
        val thBgPaint = Paint().apply { color = headerBgColor }
        val zebraPaint = Paint().apply { color = zebraBgColor }
        val footerPaint = Paint().apply { color = footerBgColor }
        val borderPaint = Paint().apply {
            color = borderColor
            strokeWidth = 0.75f
        }

        val logoBitmap = LogoUtils.decodeBase64ToBitmap(profile.logoBase64)
        val doc = PdfDocument()
        var pageNum = 1

        // Build list of all sections to print: main table + any extra sheets (e.g. GSTR-1 tabs)
        val allSheets = buildList {
            add(ReportSheet(report.title, report.columns, report.rows, report.footerRow))
            addAll(report.extraSheets)
        }

        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawHeader(sheetTitle: String, isFirstPage: Boolean): Float {
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 6f, accentPaint)
            var leftX = margin
            val topY = 20f
            if (isFirstPage && logoBitmap != null) {
                val logoH = 36f
                val aspect = logoBitmap.width.toFloat() / logoBitmap.height.coerceAtLeast(1)
                val logoW = (logoH * aspect).coerceIn(24f, 64f)
                canvas.drawBitmap(logoBitmap, null, RectF(margin, topY, margin + logoW, topY + logoH), null)
                leftX = margin + logoW + 10f
            }
            canvas.drawText(profile.businessName.ifBlank { "GST Billing" }, leftX, topY + 13f, titlePaint)
            val meta = buildList {
                if (profile.gstin.isNotBlank()) add("GSTIN: ${profile.gstin}")
                if (profile.state.isNotBlank()) add(profile.state)
            }.joinToString("  |  ")
            if (meta.isNotBlank()) {
                canvas.drawText(meta, leftX, topY + 25f, mutedPaint)
            }

            val rightTitle = Paint(subtitlePaint).apply { textAlign = Paint.Align.RIGHT }
            val rightMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(sheetTitle, pageWidth - margin, topY + 13f, rightTitle)
            canvas.drawText("Period: ${report.periodLabel}  •  Page $pageNum", pageWidth - margin, topY + 25f, rightMuted)

            var y = topY + 38f
            canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
            y += 10f

            if (isFirstPage && report.summaryMetrics.isNotEmpty()) {
                val metrics = report.summaryMetrics.take(5)
                val boxW = (contentWidth - (metrics.size - 1) * 6f) / metrics.size
                metrics.forEachIndexed { i, (label, value) ->
                    val x = margin + i * (boxW + 6f)
                    canvas.drawRect(x, y, x + boxW, y + 32f, zebraPaint)
                    canvas.drawRect(x, y, x + 2.5f, y + 32f, accentPaint)
                    canvas.drawText(ellipsize(label, mutedPaint, boxW - 10f), x + 7f, y + 11f, mutedPaint)
                    canvas.drawText(ellipsize(value, tdBoldPaint, boxW - 10f), x + 7f, y + 25f, tdBoldPaint)
                }
                y += 40f
            }
            return y
        }

        fun drawTableHeader(cols: List<String>, colWidths: List<Float>, y: Float): Float {
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, thBgPaint)
            var x = margin
            cols.forEachIndexed { idx, col ->
                val w = colWidths[idx]
                canvas.drawText(ellipsize(col, thPaint, w - 6f), x + 3f, y + 13f, thPaint)
                x += w
            }
            return y + 20f
        }

        var y = drawHeader(report.title, isFirstPage = true)

        allSheets.forEachIndexed { sheetIdx, sheet ->
            if (sheetIdx > 0) {
                if (sheet.rows.isEmpty()) return@forEachIndexed
                if (y > pageHeight - 100f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = drawHeader(sheet.sheetName, isFirstPage = false)
                } else {
                    y += 14f
                    canvas.drawText(sheet.sheetName, margin, y, subtitlePaint)
                    y += 8f
                }
            }

            if (sheet.columns.isEmpty()) return@forEachIndexed
            val colCount = sheet.columns.size
            val colWidths = computeColumnWidths(sheet.columns, sheet.rows, contentWidth)
            y = drawTableHeader(sheet.columns, colWidths, y)

            val rowH = 16.5f
            if (sheet.rows.isEmpty()) {
                canvas.drawText("No records found for this date range.", margin + 6f, y + 14f, mutedPaint)
                y += 22f
            } else {
                sheet.rows.forEachIndexed { rowIdx, row ->
                    if (y + rowH > pageHeight - 36f) {
                        canvas.drawText("Generated by GST Billing", margin, pageHeight - 14f, mutedPaint)
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                        canvas = page.canvas
                        y = drawHeader(sheet.sheetName, isFirstPage = false)
                        y = drawTableHeader(sheet.columns, colWidths, y)
                    }
                    if (rowIdx % 2 == 1) {
                        canvas.drawRect(margin, y, pageWidth - margin, y + rowH, zebraPaint)
                    }
                    var x = margin
                    for (c in 0 until colCount) {
                        val cell = row.getOrElse(c) { "" }
                        val w = colWidths[c]
                        canvas.drawText(ellipsize(cell, tdPaint, w - 6f), x + 3f, y + 11.5f, tdPaint)
                        x += w
                    }
                    canvas.drawLine(margin, y + rowH, pageWidth - margin, y + rowH, borderPaint)
                    y += rowH
                }
            }

            sheet.footerRow?.let { footer ->
                if (y + 20f > pageHeight - 30f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = drawHeader(sheet.sheetName, isFirstPage = false)
                }
                canvas.drawRect(margin, y, pageWidth - margin, y + 19f, footerPaint)
                var x = margin
                for (c in 0 until colCount) {
                    val cell = footer.getOrElse(c) { "" }
                    val w = colWidths[c]
                    canvas.drawText(ellipsize(cell, tdBoldPaint, w - 6f), x + 3f, y + 13f, tdBoldPaint)
                    x += w
                }
                canvas.drawLine(margin, y + 19f, pageWidth - margin, y + 19f, borderPaint)
                y += 22f
            }
        }

        canvas.drawText("Generated offline by GST Billing  •  ${report.periodLabel}", margin, pageHeight - 14f, mutedPaint)
        doc.finishPage(page)
        logoBitmap?.recycle()

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = report.fileBaseName.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates a genuine Microsoft Excel XML Spreadsheet (.xls) workbook supporting
     * styled headers, summary KPI block, currency/number cells, totals row, and
     * multiple worksheets (e.g. GSTR-1 with Summary, B2B, B2CL, B2CS, Exports, CDNR, HSN).
     */
    fun exportToXls(
        context: Context,
        profile: BusinessProfile,
        report: ReportExportPayload
    ): File {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet"""")
        sb.appendLine(""" xmlns:o="urn:schemas-microsoft-com:office:office"""")
        sb.appendLine(""" xmlns:x="urn:schemas-microsoft-com:office:excel"""")
        sb.appendLine(""" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
        sb.appendLine("""<Styles>""")
        sb.appendLine(""" <Style ss:ID="Title"><Font ss:Bold="1" ss:Size="13" ss:Color="#1E40AF"/></Style>""")
        sb.appendLine(""" <Style ss:ID="Sub"><Font ss:Size="10" ss:Color="#475569"/></Style>""")
        sb.appendLine(""" <Style ss:ID="Header"><Font ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#1E40AF" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1"/></Borders></Style>""")
        sb.appendLine(""" <Style ss:ID="Cell"><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>""")
        sb.appendLine(""" <Style ss:ID="Total"><Font ss:Bold="1" ss:Color="#0F172A"/><Interior ss:Color="#EFF6FF" ss:Pattern="Solid"/><Borders><Border ss:Position="Top" ss:LineStyle="Continuous" ss:Weight="1"/><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="2"/></Borders></Style>""")
        sb.appendLine("""</Styles>""")

        val allSheets = buildList {
            add(ReportSheet(sanitizeSheetName(report.title), report.columns, report.rows, report.footerRow))
            report.extraSheets.forEach { s ->
                add(s.copy(sheetName = sanitizeSheetName(s.sheetName)))
            }
        }
        val usedNames = mutableSetOf<String>()

        allSheets.forEachIndexed { idx, sheet ->
            var name = sheet.sheetName
            var suffix = 2
            while (!usedNames.add(name)) {
                name = "${sheet.sheetName.take(27)}_$suffix"
                suffix++
            }
            sb.appendLine("""<Worksheet ss:Name="${xmlEsc(name)}"><Table>""")
            if (idx == 0) {
                sb.appendLine("""<Row><Cell ss:StyleID="Title"><Data ss:Type="String">${xmlEsc(profile.businessName.ifBlank { "GST Billing" })} — ${xmlEsc(report.title)}</Data></Cell></Row>""")
                val meta = buildList {
                    if (profile.gstin.isNotBlank()) add("GSTIN: ${profile.gstin}")
                    add("Period: ${report.periodLabel}")
                }.joinToString(" | ")
                sb.appendLine("""<Row><Cell ss:StyleID="Sub"><Data ss:Type="String">${xmlEsc(meta)}</Data></Cell></Row>""")
                if (report.summaryMetrics.isNotEmpty()) {
                    sb.append("<Row>")
                    report.summaryMetrics.forEach { (k, v) ->
                        sb.append("""<Cell ss:StyleID="Total"><Data ss:Type="String">${xmlEsc("$k: $v")}</Data></Cell>""")
                    }
                    sb.appendLine("</Row>")
                }
                sb.appendLine("<Row/>")
            }

            // Column headers
            sb.append("<Row>")
            sheet.columns.forEach { col ->
                sb.append("""<Cell ss:StyleID="Header"><Data ss:Type="String">${xmlEsc(col)}</Data></Cell>""")
            }
            sb.appendLine("</Row>")

            // Data rows
            sheet.rows.forEach { row ->
                sb.append("<Row>")
                for (c in sheet.columns.indices) {
                    val v = row.getOrElse(c) { "" }
                    val numVal = parseCleanNumeric(v)
                    if (numVal != null) {
                        sb.append("""<Cell ss:StyleID="Cell"><Data ss:Type="Number">$numVal</Data></Cell>""")
                    } else {
                        sb.append("""<Cell ss:StyleID="Cell"><Data ss:Type="String">${xmlEsc(v)}</Data></Cell>""")
                    }
                }
                sb.appendLine("</Row>")
            }

            // Footer total row
            sheet.footerRow?.let { footer ->
                sb.append("<Row>")
                for (c in sheet.columns.indices) {
                    val v = footer.getOrElse(c) { "" }
                    val numVal = parseCleanNumeric(v)
                    if (numVal != null) {
                        sb.append("""<Cell ss:StyleID="Total"><Data ss:Type="Number">$numVal</Data></Cell>""")
                    } else {
                        sb.append("""<Cell ss:StyleID="Total"><Data ss:Type="String">${xmlEsc(v)}</Data></Cell>""")
                    }
                }
                sb.appendLine("</Row>")
            }
            sb.appendLine("</Table></Worksheet>")
        }
        sb.appendLine("</Workbook>")

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = report.fileBaseName.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "${safeName}.xls")
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun exportAndSharePdf(context: Context, profile: BusinessProfile, report: ReportExportPayload) {
        val file = exportToPdf(context, profile, report)
        InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Export ${report.title} (PDF)")
    }

    fun exportAndShareXls(context: Context, profile: BusinessProfile, report: ReportExportPayload) {
        val file = exportToXls(context, profile, report)
        InvoicePdfGenerator.shareFile(context, file, "application/vnd.ms-excel", "Export ${report.title} (XLS)")
    }

    private fun computeColumnWidths(columns: List<String>, rows: List<List<String>>, totalWidth: Float): List<Float> {
        val weights = columns.mapIndexed { idx, col ->
            val maxData = rows.take(40).maxOfOrNull { it.getOrElse(idx) { "" }.length } ?: 6
            maxOf(col.length, minOf(maxData, 28)).coerceIn(6, 28).toFloat()
        }
        val sum = weights.sum().coerceAtLeast(1f)
        return weights.map { totalWidth * (it / sum) }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end.coerceAtLeast(1)) + "…"
    }

    private fun sanitizeSheetName(raw: String): String =
        raw.replace(Regex("[\\\\/*?:\\[\\]]"), " ").trim().take(30).ifBlank { "Report" }

    private fun parseCleanNumeric(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        // Only treat plain numbers or formatted rupee amounts without alpha text as numeric
        if (trimmed.startsWith("0") && trimmed.length > 1 && !trimmed.startsWith("0.")) return null // keep HSN/codes/dates as text
        if (trimmed.contains("/") || trimmed.contains("%") || trimmed.any { it.isLetter() && it != 'R' && it != 's' }) return null
        val cleaned = trimmed.replace("₹", "").replace("Rs.", "").replace(",", "").trim()
        return cleaned.toDoubleOrNull()
    }

    private fun xmlEsc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
