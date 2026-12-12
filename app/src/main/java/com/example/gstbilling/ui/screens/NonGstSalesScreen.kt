package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
fun NonGstSalesScreen(
    viewModel: BillingViewModel,
    onCreateNonGstSale: () -> Unit,
    onEditBill: (BillDocument) -> Unit
) {
    val context = LocalContext.current
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val numSettings by viewModel.numberSettings.collectAsStateWithLifecycle()
    val perms by viewModel.currentPermissions.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("all") }
    var payBill by remember { mutableStateOf<BillDocument?>(null) }

    val nonGstBills = remember(bills) {
        bills.filter { it.invoiceType == InvoiceType.NON_GST_SALE.key }
            .sortedByDescending { it.invoiceDate }
    }

    val filtered = remember(nonGstBills, search, filterStatus) {
        val q = search.trim().lowercase()
        nonGstBills.filter { b ->
            val matchStatus = when (filterStatus) {
                "paid" -> b.status == "paid"
                "partial" -> b.status == "partial"
                "unpaid" -> b.status == "unpaid" || b.status == "overdue"
                else -> true
            }
            val matchQ = q.isEmpty() ||
                b.invoiceNumber.lowercase().contains(q) ||
                b.clientName.lowercase().contains(q) ||
                b.clientPhone.lowercase().contains(q)
            matchStatus && matchQ
        }
    }

    val totalSales = remember(nonGstBills) {
        GstEngine.r2(nonGstBills.filter { it.status != "cancelled" }.sumOf { it.totals.total })
    }
    val totalCollected = remember(nonGstBills) {
        GstEngine.r2(nonGstBills.filter { it.status != "cancelled" }.sumOf { it.paidAmount })
    }
    val totalPending = GstEngine.r2((totalSales - totalCollected).coerceAtLeast(0.0))

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Non-GST Billing Series", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Prefix: ${numSettings.nonGstPrefix.ifBlank { "NGST" }} • Automatically excluded from GSTR-1, GSTR-3B & GST Rate Reports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    CrmPillBadge(
                        text = "No GST",
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Non-GST Sales",
                    value = GstEngine.formatCurrency(totalSales),
                    subtitle = "${nonGstBills.size} bills",
                    icon = Icons.Default.ReceiptLong,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Pending",
                    value = GstEngine.formatCurrency(totalPending),
                    subtitle = "Collected ${GstEngine.formatCurrency(totalCollected)}",
                    accentColor = if (totalPending > 0) StatusOverdue else StatusPaid,
                    icon = Icons.Default.Payments,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (perms.canCreateBills) {
            item {
                Button(
                    onClick = onCreateNonGstSale,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("create_non_gst_bill_button")
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create Non-GST Sale Bill")
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchBarField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search bill no, customer, phone...",
                    tag = "non_gst_sales_search"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("all" to "All (${nonGstBills.size})", "unpaid" to "Unpaid", "partial" to "Partial", "paid" to "Paid").forEach { (key, label) ->
                        FilterChip(
                            selected = filterStatus == key,
                            onClick = { filterStatus = key },
                            shape = RoundedCornerShape(50),
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "No Non-GST bills yet",
                    subtitle = "Create zero-tax Non-GST bills with their own custom prefix. They stay completely separate from GSTR-1 and GST reports.",
                    actionLabel = if (perms.canCreateBills) "Create Non-GST Bill" else null,
                    onAction = if (perms.canCreateBills) onCreateNonGstSale else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { bill ->
                val remaining = GstEngine.r2((GstEngine.amountDue(bill) - bill.paidAmount).coerceAtLeast(0.0))
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bill.clientName.ifBlank { "Walk-in Customer" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${bill.invoiceNumber} • ${GstEngine.formatDisplayDate(bill.invoiceDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (bill.createdByUserName.isNotBlank()) {
                                    Text("By ${bill.createdByUserName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(GstEngine.formatCurrency(bill.totals.total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (bill.paidAmount > 0 && remaining > 0) {
                                    Text("Due: ${GstEngine.formatCurrency(remaining)}", style = MaterialTheme.typography.labelSmall, color = StatusOverdue)
                                }
                                Spacer(Modifier.height(4.dp))
                                StatusPill(status = bill.status)
                            }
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
                            if (bill.status != "paid" && bill.status != "cancelled" && perms.canEditBills) {
                                FilledTonalButton(
                                    onClick = { payBill = bill },
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Record Pay")
                                }
                            }
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val file = InvoicePdfGenerator.generateInvoicePdf(context, bill, profile)
                                        InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Bill ${bill.invoiceNumber}")
                                    }.onFailure { viewModel.notify("PDF error: ${it.message}") }
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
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

    payBill?.let { target ->
        val due = GstEngine.r2((GstEngine.amountDue(target) - target.paidAmount).coerceAtLeast(0.0))
        var amountText by remember(target.id) { mutableStateOf(due.toString()) }
        var isBank by remember(target.id) { mutableStateOf(true) }
        var mode by remember(target.id) { mutableStateOf("upi") }
        var note by remember(target.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { payBill = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Record Payment (${target.invoiceNumber})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount Received (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isBank,
                            onClick = { isBank = true; if (mode == "cash") mode = "upi" },
                            shape = RoundedCornerShape(50),
                            label = { Text("Bank / UPI") }
                        )
                        FilterChip(
                            selected = !isBank,
                            onClick = { isBank = false; mode = "cash" },
                            shape = RoundedCornerShape(50),
                            label = { Text("Cash") }
                        )
                    }
                    if (isBank) {
                        DropdownSelector(
                            label = "Bank Payment Mode",
                            selectedLabel = GstEngine.paymentModeLabel(mode),
                            options = GstEngine.PAYMENT_MODES.filter { it.first != "cash" },
                            onSelect = { mode = it }
                        )
                    }
                    Text(
                        if (isBank) "Credits Bank Balance automatically" else "Credits Cash in Hand automatically",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPaid
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Ref / Note") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(50),
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        if (amt > 0) {
                            viewModel.recordPayment(target, amt, mode, GstEngine.localToday(), note.trim())
                            payBill = null
                        }
                    }
                ) { Text("Save Payment") }
            },
            dismissButton = { TextButton(onClick = { payBill = null }) { Text("Cancel") } }
        )
    }
}
