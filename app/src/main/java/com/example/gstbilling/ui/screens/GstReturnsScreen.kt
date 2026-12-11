package com.example.gstbilling.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.ReportEngine
import com.example.gstbilling.domain.ReportInput
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.InvoicePdfGenerator
import com.example.gstbilling.utils.ReportExportPayload
import com.example.gstbilling.utils.ReportExporter

@Composable
fun GstReturnsScreen(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val receipts by viewModel.receipts.collectAsStateWithLifecycle()
    val cashEntries by viewModel.cashBookEntries.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val stockCfg by viewModel.stockAlertSettings.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }

    // Period Mode: Monthly | Quarterly | Financial Year | Custom
    var periodMode by remember { mutableStateOf("monthly") }
    val monthOptions = remember { GstEngine.getMonthOptions(24) }
    val quarterOptions = remember { GstEngine.getQuarterOptions() }
    val fyOptions = remember { GstEngine.getFyOptions(4) }

    var selectedMonthVal by remember { mutableStateOf(monthOptions.first().value) }
    var selectedQuarterVal by remember { mutableStateOf(quarterOptions.first().value) }
    var selectedFyVal by remember { mutableStateOf(fyOptions.first().value) }
    var customFrom by remember { mutableStateOf(monthOptions.first().from) }
    var customTo by remember { mutableStateOf(GstEngine.localToday()) }

    val activeMonth = monthOptions.firstOrNull { it.value == selectedMonthVal } ?: monthOptions.first()
    val activeQuarter = quarterOptions.firstOrNull { it.value == selectedQuarterVal } ?: quarterOptions.first()
    val activeFy = fyOptions.firstOrNull { it.value == selectedFyVal } ?: fyOptions.first()

    val (fromDate, toDate, periodLabel, fpCode) = when (periodMode) {
        "monthly" -> Quad(activeMonth.from, activeMonth.to, activeMonth.label, activeMonth.fp)
        "quarterly" -> Quad(activeQuarter.from, activeQuarter.to, activeQuarter.label, activeMonth.fp)
        "custom" -> Quad(customFrom, customTo, "$customFrom to $customTo", activeMonth.fp)
        else -> Quad(activeFy.from, activeFy.to, activeFy.label, activeMonth.fp)
    }

    val periodBills = remember(bills, fromDate, toDate) {
        bills.filter { it.invoiceDate >= fromDate && it.invoiceDate <= toDate }
    }
    val periodPurchases = remember(purchases, fromDate, toDate) {
        purchases.filter { it.date >= fromDate && it.date <= toDate }
    }
    val periodExpenses = remember(expenses, fromDate, toDate) {
        expenses.filter { it.date >= fromDate && it.date <= toDate }
    }

    val gstr1 = remember(periodBills) { GstEngine.buildGstr1Summary(periodBills) }
    val gstr1Payload = remember(bills, purchases, expenses, profile, fromDate, toDate, periodLabel) {
        ReportEngine.buildGstr1Report(
            ReportInput(
                profile = profile,
                bills = bills,
                purchases = purchases,
                expenses = expenses,
                receipts = receipts,
                cashEntries = cashEntries,
                clients = clients,
                products = products,
                stockAlertThreshold = stockCfg.threshold,
                fromDate = fromDate,
                toDate = toDate,
                periodLabel = periodLabel
            )
        )
    }

    // GSTR-3B ITC from purchases + expenses
    val itcBucket = remember(periodPurchases, periodExpenses) {
        var igst = 0.0; var cgst = 0.0; var sgst = 0.0
        for (p in periodPurchases) {
            if (p.interstate) igst += p.totalTax
            else {
                val half = GstEngine.r2(p.totalTax / 2.0)
                cgst += half; sgst += GstEngine.r2(p.totalTax - half)
            }
        }
        for (e in periodExpenses) {
            if (e.gstAmount > 0) {
                if (e.interstate) igst += e.gstAmount
                else {
                    val half = GstEngine.r2(e.gstAmount / 2.0)
                    cgst += half; sgst += GstEngine.r2(e.gstAmount - half)
                }
            }
        }
        GstEngine.TaxBucket(GstEngine.r2(igst), GstEngine.r2(cgst), GstEngine.r2(sgst))
    }

    val liabilityBucket = remember(gstr1) {
        GstEngine.TaxBucket(gstr1.totalIgst, gstr1.totalCgst, gstr1.totalSgst)
    }
    val setOff = remember(liabilityBucket, itcBucket) {
        GstEngine.setOffItc(liabilityBucket, itcBucket)
    }

    // GSTR-2B State
    var twoBRows by remember { mutableStateOf<List<GstEngine.Gstr2bRow>>(emptyList()) }
    var twoBFileName by remember { mutableStateOf("") }
    val twoBPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                twoBRows = GstEngine.reconcileGstr2b(content, periodPurchases)
                twoBFileName = uri.lastPathSegment ?: "GSTR-2B.json"
                viewModel.notify("Reconciled ${twoBRows.size} GSTR-2B rows")
            }.onFailure {
                viewModel.notify("Invalid GSTR-2B JSON: ${it.message}")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("GSTR-1") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("GSTR-3B") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("GSTR-2B") })
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period Selector (Monthly / Quarterly / Financial Year / Custom)
            item {
                SectionCard(title = "Return Period ($periodLabel)") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = periodMode == "monthly",
                            onClick = { periodMode = "monthly" },
                            label = { Text("Monthly") },
                            modifier = Modifier.testTag("gst_period_monthly")
                        )
                        FilterChip(
                            selected = periodMode == "quarterly",
                            onClick = { periodMode = "quarterly" },
                            label = { Text("Quarterly") }
                        )
                        FilterChip(
                            selected = periodMode == "fy",
                            onClick = { periodMode = "fy" },
                            label = { Text("Financial Year") }
                        )
                        FilterChip(
                            selected = periodMode == "custom",
                            onClick = { periodMode = "custom" },
                            label = { Text("Custom Dates") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    when (periodMode) {
                        "monthly" -> DropdownSelector(
                            label = "Select Month",
                            selectedLabel = activeMonth.label,
                            options = monthOptions.map { it.value to it.label },
                            onSelect = { selectedMonthVal = it }
                        )
                        "quarterly" -> DropdownSelector(
                            label = "Select Quarter",
                            selectedLabel = activeQuarter.label,
                            options = quarterOptions.map { it.value to it.label },
                            onSelect = { selectedQuarterVal = it }
                        )
                        "fy" -> DropdownSelector(
                            label = "Select Financial Year",
                            selectedLabel = activeFy.label,
                            options = fyOptions.map { it.value to it.label },
                            onSelect = { selectedFyVal = it }
                        )
                        "custom" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customFrom,
                                onValueChange = { customFrom = it },
                                label = { Text("From (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customTo,
                                onValueChange = { customTo = it },
                                label = { Text("To (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatKpiCard("Taxable Outward", GstEngine.formatCurrency(gstr1.totalTaxable), modifier = Modifier.weight(1f))
                            StatKpiCard(
                                "Total Output GST",
                                GstEngine.formatCurrency(gstr1.totalIgst + gstr1.totalCgst + gstr1.totalSgst + gstr1.totalCess),
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        SectionCard(
                            title = "Export GSTR-1 ($periodLabel)",
                            subtitle = "Export monthly or period GSTR-1 in Excel (.xls multi-sheet), PDF, or GSTN Portal JSON."
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        runCatching { ReportExporter.exportAndSharePdf(context, profile, gstr1Payload) }
                                            .onFailure { viewModel.notify("PDF export error: ${it.message}") }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_gstr1_pdf_button")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        runCatching { ReportExporter.exportAndShareXls(context, profile, gstr1Payload) }
                                            .onFailure { viewModel.notify("XLS export error: ${it.message}") }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_gstr1_xls_button")
                                ) {
                                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("XLS")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val jsonStr = GstEngine.buildGstr1Json(profile, fpCode, gstr1)
                                        InvoicePdfGenerator.writeAndShareTextFile(context, "GSTR1_${periodLabel.replace(" ", "_")}.json", jsonStr)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_gstr1_json_button")
                                ) {
                                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("JSON")
                                }
                            }
                        }
                    }
                    item {
                        SectionCard(title = "GSTR-1 Table Breakdown") {
                            ReturnRow("B2B Invoices (Registered)", "${gstr1.b2bBills.size} bills", GstEngine.formatCurrency(gstr1.b2bBills.sumOf { it.totals.total }))
                            ReturnRow("B2CL (> ₹1L Inter-state)", "${gstr1.b2clBills.size} bills", GstEngine.formatCurrency(gstr1.b2clBills.sumOf { it.totals.total }))
                            ReturnRow("B2CS (Small / Unregistered)", "${gstr1.b2csBills.size} bills", GstEngine.formatCurrency(gstr1.b2csBills.sumOf { it.totals.total }))
                            ReturnRow("Exports / LUT (Table 6A)", "${gstr1.exportBills.size} bills", GstEngine.formatCurrency(gstr1.exportBills.sumOf { it.totals.total }))
                            ReturnRow("Credit Notes (CDNR/CDNUR)", "${gstr1.creditNotes.size} notes", GstEngine.formatCurrency(gstr1.creditNotes.sumOf { it.totals.total }))
                            HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            ReturnRow("IGST", "", GstEngine.formatCurrency(gstr1.totalIgst))
                            ReturnRow("CGST", "", GstEngine.formatCurrency(gstr1.totalCgst))
                            ReturnRow("SGST / UTGST", "", GstEngine.formatCurrency(gstr1.totalSgst))
                        }
                    }
                    item {
                        SectionCard(title = "Table 12: HSN Summary (${gstr1.hsnRows.size} rows)") {
                            if (gstr1.hsnRows.isEmpty()) {
                                Text("No GST invoice line items in this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                gstr1.hsnRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("HSN ${row.hsn} (${row.rate.toInt()}%)", style = MaterialTheme.typography.labelLarge)
                                            Text("${row.description} • Qty ${row.qty} ${row.uqc}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(GstEngine.formatCurrency(row.totalValue), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                            Text("Taxable ${GstEngine.formatCurrency(row.taxable)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        val g3bPayload = remember(liabilityBucket, itcBucket, setOff, periodLabel) {
                            val totalCash = setOff.payable.igst + setOff.payable.cgst + setOff.payable.sgst
                            ReportExportPayload(
                                title = "GSTR-3B Summary",
                                periodLabel = periodLabel,
                                fileBaseName = "GSTR3B_${periodLabel.replace(" ", "_")}",
                                summaryMetrics = listOf(
                                    "Output Liability" to GstEngine.formatCurrency(liabilityBucket.igst + liabilityBucket.cgst + liabilityBucket.sgst),
                                    "Eligible ITC" to GstEngine.formatCurrency(itcBucket.igst + itcBucket.cgst + itcBucket.sgst),
                                    "Net Cash Payable" to GstEngine.formatCurrency(totalCash)
                                ),
                                columns = listOf("Tax Head", "Outward Liability", "Eligible ITC", "ITC Utilized", "Cash Payable", "Carry Forward"),
                                rows = listOf(
                                    listOf("IGST", "%.2f".format(liabilityBucket.igst), "%.2f".format(itcBucket.igst), "%.2f".format(setOff.used.igst), "%.2f".format(setOff.payable.igst), "%.2f".format(setOff.carry.igst)),
                                    listOf("CGST", "%.2f".format(liabilityBucket.cgst), "%.2f".format(itcBucket.cgst), "%.2f".format(setOff.used.cgst), "%.2f".format(setOff.payable.cgst), "%.2f".format(setOff.carry.cgst)),
                                    listOf("SGST / UTGST", "%.2f".format(liabilityBucket.sgst), "%.2f".format(itcBucket.sgst), "%.2f".format(setOff.used.sgst), "%.2f".format(setOff.payable.sgst), "%.2f".format(setOff.carry.sgst))
                                ),
                                footerRow = listOf(
                                    "TOTAL",
                                    "%.2f".format(liabilityBucket.igst + liabilityBucket.cgst + liabilityBucket.sgst),
                                    "%.2f".format(itcBucket.igst + itcBucket.cgst + itcBucket.sgst),
                                    "%.2f".format(setOff.used.igst + setOff.used.cgst + setOff.used.sgst),
                                    "%.2f".format(totalCash),
                                    "%.2f".format(setOff.carry.igst + setOff.carry.cgst + setOff.carry.sgst)
                                )
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { ReportExporter.exportAndSharePdf(context, profile, g3bPayload) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export GSTR-3B PDF")
                            }
                            FilledTonalButton(
                                onClick = { ReportExporter.exportAndShareXls(context, profile, g3bPayload) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export XLS")
                            }
                        }
                    }
                    item {
                        SectionCard(title = "Table 3.1: Outward Tax Liability") {
                            ReturnRow("IGST Liability", "", GstEngine.formatCurrency(liabilityBucket.igst))
                            ReturnRow("CGST Liability", "", GstEngine.formatCurrency(liabilityBucket.cgst))
                            ReturnRow("SGST / UTGST Liability", "", GstEngine.formatCurrency(liabilityBucket.sgst))
                        }
                    }
                    item {
                        SectionCard(title = "Table 4(A): Eligible ITC (Purchases + Expenses)") {
                            ReturnRow("IGST Credit", "", GstEngine.formatCurrency(itcBucket.igst))
                            ReturnRow("CGST Credit", "", GstEngine.formatCurrency(itcBucket.cgst))
                            ReturnRow("SGST Credit", "", GstEngine.formatCurrency(itcBucket.sgst))
                        }
                    }
                    item {
                        SectionCard(
                            title = "Table 6: Tax Payable (Rule 88A / Sec 49(5) Set-Off)",
                            subtitle = "IGST credit offsets IGST first, then CGST/SGST shortfalls automatically."
                        ) {
                            val totalCash = setOff.payable.igst + setOff.payable.cgst + setOff.payable.sgst
                            val totalCarry = setOff.carry.igst + setOff.carry.cgst + setOff.carry.sgst
                            ReturnRow("Cash Payable — IGST", "", GstEngine.formatCurrency(setOff.payable.igst))
                            ReturnRow("Cash Payable — CGST", "", GstEngine.formatCurrency(setOff.payable.cgst))
                            ReturnRow("Cash Payable — SGST", "", GstEngine.formatCurrency(setOff.payable.sgst))
                            HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Net Cash to Pay", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(GstEngine.formatCurrency(totalCash), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (totalCash > 0) StatusOverdue else StatusPaid)
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("ITC Carry-Forward Balance", style = MaterialTheme.typography.bodyMedium)
                                Text(GstEngine.formatCurrency(totalCarry), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = StatusPaid)
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        SectionCard(
                            title = "GSTR-2B Reconciliation",
                            subtitle = "Import the official GSTR-2B JSON from the GST Portal to reconcile against your ${periodPurchases.size} recorded purchase bills."
                        ) {
                            Button(
                                onClick = { twoBPicker.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_gstr2b_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (twoBFileName.isBlank()) "Import GSTR-2B JSON" else "Re-import ($twoBFileName)")
                            }
                        }
                    }
                    if (twoBRows.isNotEmpty()) {
                        item {
                            val twoBPayload = ReportExportPayload(
                                title = "GSTR-2B Reconciliation",
                                periodLabel = periodLabel,
                                fileBaseName = "GSTR2B_Recon_${periodLabel.replace(" ", "_")}",
                                columns = listOf("Status", "Supplier", "GSTIN", "Invoice No", "Date", "2B Value", "Books Value", "2B Tax", "Books Tax"),
                                rows = twoBRows.map { r ->
                                    listOf(r.status, r.supplierName, r.ctin, r.invoiceNumber, r.date, "%.2f".format(r.twoBVal), "%.2f".format(r.bookVal), "%.2f".format(r.twoBTax), "%.2f".format(r.bookTax))
                                }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = { ReportExporter.exportAndSharePdf(context, profile, twoBPayload) }, modifier = Modifier.weight(1f)) {
                                    Text("Export PDF")
                                }
                                FilledTonalButton(onClick = { ReportExporter.exportAndShareXls(context, profile, twoBPayload) }, modifier = Modifier.weight(1f)) {
                                    Text("Export XLS")
                                }
                            }
                        }
                        item {
                            val matchedCount = twoBRows.count { it.status == "matched" }
                            val mismatchCount = twoBRows.count { it.status == "amount_mismatch" }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatKpiCard("Matched", matchedCount.toString(), accentColor = StatusPaid, modifier = Modifier.weight(1f))
                                StatKpiCard("Mismatch / Missing", (twoBRows.size - matchedCount).toString(), subtitle = "$mismatchCount amount diff", accentColor = StatusOverdue, modifier = Modifier.weight(1f))
                            }
                        }
                        items(twoBRows) { row ->
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.supplierName.ifBlank { row.ctin }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("Inv #${row.invoiceNumber} • ${row.ctin}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("2B: ${GstEngine.formatCurrency(row.twoBVal)}  |  Books: ${GstEngine.formatCurrency(row.bookVal)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    StatusPill(status = row.status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ReturnRow(label: String, meta: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
