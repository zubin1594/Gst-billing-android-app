package com.example.gstbilling.ui.screens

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
    val perms by viewModel.currentPermissions.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") } // all, unpaid, paid, packing
    var packingBill by remember { mutableStateOf<BillDocument?>(null) }

    val exportBills = remember(bills) {
        bills.filter { b -> b.invoiceType == InvoiceType.EXPORT_INVOICE.key }
    }

    val filtered = remember(exportBills, search, filterMode) {
        val q = search.trim().lowercase()
        exportBills.filter { b ->
            val matchMode = when (filterMode) {
                "paid" -> b.status == "paid"
                "unpaid" -> b.status != "paid" && b.status != "cancelled"
                "packing" -> b.packingList.isNotEmpty()
                else -> true
            }
            val dest = b.orderDetails.countryOfDestination.ifBlank { b.clientCountry }
            val matchQ = q.isEmpty() ||
                b.invoiceNumber.lowercase().contains(q) ||
                b.clientName.lowercase().contains(q) ||
                dest.lowercase().contains(q) ||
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
    val totalBoxes = remember(exportBills) { exportBills.sumOf { it.packingList.size } }
    val totalGrossKg = remember(exportBills) {
        GstEngine.r2(exportBills.sumOf { b -> b.packingList.sumOf { it.grossWeightKg } })
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Total Exports (INR)",
                    value = GstEngine.formatCurrency(totalInr),
                    subtitle = "${exportBills.size} shipments",
                    icon = Icons.Default.Public,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Packing Boxes/Bags",
                    value = totalBoxes.toString(),
                    subtitle = "${totalGrossKg} kg gross",
                    accentColor = StatusPaid,
                    icon = Icons.Default.LocalShipping,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (perms.canCreateBills) {
            item {
                Button(
                    onClick = onCreateExportInvoice,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("create_export_invoice_button")
                ) {
                    Icon(Icons.Default.FlightTakeoff, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create Export Invoice & Packing List")
                }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterMode == "all",
                        onClick = { filterMode = "all" },
                        shape = RoundedCornerShape(50),
                        label = { Text("All (${exportBills.size})") }
                    )
                    FilterChip(
                        selected = filterMode == "unpaid",
                        onClick = { filterMode = "unpaid" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Unpaid") }
                    )
                    FilterChip(
                        selected = filterMode == "paid",
                        onClick = { filterMode = "paid" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Paid") }
                    )
                    FilterChip(
                        selected = filterMode == "packing",
                        onClick = { filterMode = "packing" },
                        shape = RoundedCornerShape(50),
                        label = { Text("With Packing List") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Public,
                    title = "No export invoices yet",
                    subtitle = "Create zero-GST Commercial Export Invoices with manual destination country, multi-currency conversion, shipping details, and itemized Packing Lists with box/bag numbers and weights.",
                    actionLabel = if (perms.canCreateBills) "Create Export Invoice" else null,
                    onAction = if (perms.canCreateBills) onCreateExportInvoice else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { bill ->
                val cur = bill.options.currency.ifBlank { "USD" }
                val fx = if (cur != "INR" && bill.options.exchangeRate > 0) bill.options.exchangeRate else 1.0
                val inrVal = GstEngine.r2(bill.totals.total * fx)
                val destCountry = bill.orderDetails.countryOfDestination.ifBlank { bill.clientCountry }
                val boxCount = bill.packingList.size
                val boxGross = GstEngine.r2(bill.packingList.sumOf { it.grossWeightKg })

                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    bill.clientName.ifBlank { "Overseas Buyer" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${bill.invoiceNumber} • ${GstEngine.formatDisplayDate(bill.invoiceDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (destCountry.isNotBlank()) {
                                        CrmPillBadge(text = destCountry, icon = Icons.Default.Public)
                                    }
                                    if (bill.orderDetails.incoterms.isNotBlank()) {
                                        CrmPillBadge(text = bill.orderDetails.incoterms)
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    GstEngine.formatCurrency(bill.totals.total, cur),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (cur != "INR") {
                                    Text(
                                        "≈ ${GstEngine.formatCurrency(inrVal, "INR")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                StatusPill(status = bill.status)
                            }
                        }

                        val shipMeta = buildList {
                            if (boxCount > 0) add("Packing: $boxCount Box/Bag(s) • $boxGross kg Gross")
                            if (bill.orderDetails.shippingBillNo.isNotBlank()) add("SB: ${bill.orderDetails.shippingBillNo}")
                            if (bill.orderDetails.portCode.isNotBlank()) add("Port: ${bill.orderDetails.portCode}")
                        }.joinToString("  •  ")
                        if (shipMeta.isNotBlank()) {
                            Text(shipMeta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (perms.canEditBills) {
                                TextButton(onClick = { onEditBill(bill) }, shape = RoundedCornerShape(50)) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit")
                                }
                            }
                            FilledTonalButton(
                                onClick = { packingBill = bill },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("open_packing_list_${bill.id}")
                            ) {
                                Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (boxCount > 0) "Packing ($boxCount)" else "Packing List")
                            }
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val file = InvoicePdfGenerator.generateInvoicePdf(context, bill, profile)
                                        InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Export Invoice ${bill.invoiceNumber}")
                                    }.onFailure { viewModel.notify("PDF error: ${it.message}") }
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Invoice PDF")
                            }
                            if (bill.status != "paid" && bill.status != "cancelled" && perms.canEditBills) {
                                TextButton(onClick = { viewModel.markBillPaid(bill) }, shape = RoundedCornerShape(50)) {
                                    Text("Mark Paid")
                                }
                            }
                            if (perms.canDeleteBills) {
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

    packingBill?.let { target ->
        PackingListModalDialog(
            bill = target,
            canEdit = perms.canEditBills,
            onDismiss = { packingBill = null },
            onSave = { updated ->
                viewModel.saveInvoice(updated) { packingBill = null }
            },
            onExportPdf = { updated ->
                runCatching {
                    val file = InvoicePdfGenerator.generatePackingListPdf(context, updated, profile)
                    InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Packing List ${updated.invoiceNumber}")
                }.onFailure { viewModel.notify("Packing PDF error: ${it.message}") }
            }
        )
    }
}
