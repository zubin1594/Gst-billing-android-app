package com.example.gstbilling.ui.screens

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
import com.example.gstbilling.domain.BillDocument
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.InvoiceType
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.InvoicePdfGenerator

@Composable
fun ExportInvoiceScreen(
    viewModel: BillingViewModel,
    onCreateExportInvoice: () -> Unit,
    onEditBill: (BillDocument) -> Unit
) {
    val context = LocalContext.current
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") } // all, wopay, wpay

    val exportBills = remember(bills) {
        bills.filter { b ->
            b.invoiceType == InvoiceType.EXPORT_INVOICE.key ||
                (b.clientCountry.isNotBlank() && !b.clientCountry.equals("India", ignoreCase = true))
        }
    }

    val filtered = remember(exportBills, search, filterMode) {
        val q = search.trim().lowercase()
        exportBills.filter { b ->
            val isLut = b.options.isLut || b.orderDetails.exportType == "WOPAY"
            val matchMode = when (filterMode) {
                "wopay" -> isLut
                "wpay" -> !isLut
                else -> true
            }
            val matchQ = q.isEmpty() ||
                b.invoiceNumber.lowercase().contains(q) ||
                b.clientName.lowercase().contains(q) ||
                b.clientCountry.lowercase().contains(q) ||
                b.orderDetails.shippingBillNo.lowercase().contains(q) ||
                b.orderDetails.portCode.lowercase().contains(q)
            matchMode && matchQ
        }
    }

    val totalInr = remember(exportBills) {
        GstEngine.r2(
            exportBills.filter { it.status != "cancelled" }.sumOf { b ->
                val fx = if (b.options.currency != "INR" && b.options.exchangeRate > 0) b.options.exchangeRate else 1.0
                b.totals.total * fx
            }
        )
    }
    val lutCount = remember(exportBills) { exportBills.count { it.options.isLut || it.orderDetails.exportType == "WOPAY" } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Total Exports (INR)",
                    value = GstEngine.formatCurrency(totalInr),
                    subtitle = "${exportBills.size} export invoices",
                    icon = Icons.Default.Public,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "LUT / Zero-Rated",
                    value = lutCount.toString(),
                    subtitle = "${exportBills.size - lutCount} with IGST (WPAY)",
                    accentColor = StatusPaid,
                    icon = Icons.Default.Verified,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Button(
                onClick = onCreateExportInvoice,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_export_invoice_button")
            ) {
                Icon(Icons.Default.FlightTakeoff, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Create Export Invoice")
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchBarField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search buyer, country, shipping bill, port...",
                    tag = "export_invoice_search"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filterMode == "all", onClick = { filterMode = "all" }, label = { Text("All (${exportBills.size})") })
                    FilterChip(selected = filterMode == "wopay", onClick = { filterMode = "wopay" }, label = { Text("LUT / WOPAY") })
                    FilterChip(selected = filterMode == "wpay", onClick = { filterMode = "wpay" }, label = { Text("With IGST (WPAY)") })
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Public,
                    title = "No export invoices yet",
                    subtitle = "Create zero-rated LUT (WOPAY) or IGST-paid (WPAY) export invoices with multi-currency conversion, Shipping Bill No, Port Code, Incoterms, IEC, and SWIFT details.",
                    actionLabel = "Create Export Invoice",
                    onAction = onCreateExportInvoice
                )
            }
        } else {
            items(filtered, key = { it.id }) { bill ->
                val cur = bill.options.currency.ifBlank { "USD" }
                val fx = if (cur != "INR" && bill.options.exchangeRate > 0) bill.options.exchangeRate else 1.0
                val inrVal = GstEngine.r2(bill.totals.total * fx)
                val isLut = bill.options.isLut || bill.orderDetails.exportType == "WOPAY"

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bill.clientName.ifBlank { "Overseas Buyer" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${bill.invoiceNumber} • ${GstEngine.formatDisplayDate(bill.invoiceDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val dest = bill.orderDetails.countryOfDestination.ifBlank { bill.clientCountry }
                                if (dest.isNotBlank()) {
                                    Text("Destination: $dest • ${bill.orderDetails.incoterms.ifBlank { "FOB" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(GstEngine.formatCurrency(bill.totals.total, cur), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (cur != "INR") {
                                    Text("≈ ${GstEngine.formatCurrency(inrVal, "INR")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(4.dp))
                                StatusPill(status = bill.status)
                            }
                        }

                        val shipMeta = buildList {
                            add(if (isLut) "LUT (WOPAY 0%)" else "With IGST (WPAY)")
                            if (bill.orderDetails.shippingBillNo.isNotBlank()) add("SB: ${bill.orderDetails.shippingBillNo}")
                            if (bill.orderDetails.portCode.isNotBlank()) add("Port: ${bill.orderDetails.portCode}")
                        }.joinToString("  •  ")
                        Text(shipMeta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { onEditBill(bill) }) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit")
                                }
                                TextButton(onClick = {
                                    runCatching {
                                        val file = InvoicePdfGenerator.generateInvoicePdf(context, bill, profile)
                                        InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Export Invoice ${bill.invoiceNumber}")
                                    }.onFailure { viewModel.notify("PDF error: ${it.message}") }
                                }) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF")
                                }
                            }
                            Row {
                                if (bill.status != "paid" && bill.status != "cancelled") {
                                    TextButton(onClick = { viewModel.markBillPaid(bill) }) { Text("Mark Paid") }
                                }
                                IconButton(onClick = { viewModel.trashBill(bill) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Move to trash", tint = StatusOverdue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
