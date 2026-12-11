package com.example.gstbilling.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.InvoicePdfGenerator
import java.time.LocalDate

@Composable
fun GstReturnsScreen(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val fyOptions = remember { GstEngine.getFyOptions(3) }
    var selectedFy by remember { mutableStateOf(fyOptions.first().value) }
    val activeFy = fyOptions.firstOrNull { it.value == selectedFy } ?: fyOptions.first()

    val periodBills = remember(bills, activeFy) {
        bills.filter { it.invoiceDate >= activeFy.from && it.invoiceDate <= activeFy.to }
    }
    val periodPurchases = remember(purchases, activeFy) {
        purchases.filter { it.date >= activeFy.from && it.date <= activeFy.to }
    }
    val periodExpenses = remember(expenses, activeFy) {
        expenses.filter { it.date >= activeFy.from && it.date <= activeFy.to }
    }

    val gstr1 = remember(periodBills) { GstEngine.buildGstr1Summary(periodBills) }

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
            item {
                DropdownSelector(
                    label = "Financial Year",
                    selectedLabel = activeFy.label,
                    options = fyOptions.map { it.value to it.label },
                    onSelect = { selectedFy = it }
                )
            }

            when (selectedTab) {
                0 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatKpiCard("Taxable Outward", GstEngine.formatCurrency(gstr1.totalTaxable), modifier = Modifier.weight(1f))
                            StatKpiCard("Total Output GST", GstEngine.formatCurrency(gstr1.totalIgst + gstr1.totalCgst + gstr1.totalSgst + gstr1.totalCess), accentColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        SectionCard(
                            title = "GSTR-1 Table Breakdown",
                            trailing = {
                                FilledTonalButton(
                                    onClick = {
                                        val now = LocalDate.now()
                                        val fp = "${now.monthValue.toString().padStart(2, '0')}${now.year}"
                                        val jsonStr = GstEngine.buildGstr1Json(profile, fp, gstr1)
                                        InvoicePdfGenerator.writeAndShareTextFile(context, "GSTR1_${activeFy.value}.json", jsonStr)
                                    },
                                    modifier = Modifier.testTag("export_gstr1_json_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export JSON")
                                }
                            }
                        ) {
                            ReturnRow("B2B Invoices (Registered)", "${gstr1.b2bBills.size} bills", GstEngine.formatCurrency(gstr1.b2bBills.sumOf { it.totals.total }))
                            ReturnRow("B2CL (> ₹1L Inter-state)", "${gstr1.b2clBills.size} bills", GstEngine.formatCurrency(gstr1.b2clBills.sumOf { it.totals.total }))
                            ReturnRow("B2CS (Small / Unregistered)", "${gstr1.b2csBills.size} bills", GstEngine.formatCurrency(gstr1.b2csBills.sumOf { it.totals.total }))
                            ReturnRow("Exports / LUT", "${gstr1.exportBills.size} bills", GstEngine.formatCurrency(gstr1.exportBills.sumOf { it.totals.total }))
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
