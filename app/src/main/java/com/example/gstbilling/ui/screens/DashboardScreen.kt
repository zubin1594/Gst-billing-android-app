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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.BillDocument
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.InvoiceType
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.*
import com.example.gstbilling.utils.InvoicePdfGenerator

@Composable
fun DashboardScreen(
    viewModel: BillingViewModel,
    onNewInvoice: () -> Unit,
    onEditBill: (BillDocument) -> Unit
) {
    val context = LocalContext.current
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val trashedBills by viewModel.trashedBills.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val perms by viewModel.currentPermissions.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var showTrash by remember { mutableStateOf(false) }
    val fyOptions = remember { GstEngine.getFyOptions(4) }
    var selectedFy by remember { mutableStateOf("all") }
    var paymentDialogBill by remember { mutableStateOf<BillDocument?>(null) }

    val activeFy = fyOptions.firstOrNull { it.value == selectedFy }

    val filteredBills = remember(bills, trashedBills, showTrash, searchQuery, statusFilter, activeFy) {
        val base = if (showTrash) trashedBills else bills
        base.filter { b ->
            val matchesFy = activeFy == null || (b.invoiceDate >= activeFy.from && b.invoiceDate <= activeFy.to)
            val matchesStatus = showTrash || statusFilter == "all" || b.status.equals(statusFilter, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                b.invoiceNumber.lowercase().contains(q) ||
                b.clientName.lowercase().contains(q) ||
                b.clientGstin.lowercase().contains(q) ||
                b.clientPhone.lowercase().contains(q)
            matchesFy && matchesStatus && matchesSearch
        }
    }

    // KPI Metrics (excluding cancelled, quotes, challans, and trash; credit notes subtract)
    val kpis = remember(bills, activeFy) {
        val scoped = bills.filter { b ->
            activeFy == null || (b.invoiceDate >= activeFy.from && b.invoiceDate <= activeFy.to)
        }
        var totalBilled = 0.0
        var totalCollected = 0.0
        var totalPending = 0.0
        var overdueAmount = 0.0
        var overdueCount = 0
        for (b in scoped) {
            val sign = GstEngine.salesSign(b)
            if (sign != 0) {
                totalBilled += sign * b.totals.total
                if (sign > 0) {
                    totalCollected += b.paidAmount
                    val due = (GstEngine.amountDue(b) - b.paidAmount).coerceAtLeast(0.0)
                    totalPending += due
                    if (b.status == "overdue") {
                        overdueAmount += due
                        overdueCount++
                    }
                }
            }
        }
        arrayOf(totalBilled, totalCollected, totalPending, overdueAmount, overdueCount.toDouble())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Business profile reminder if blank
        if (profile.businessName.isBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Set up your business profile", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Add your Business Name, State, GSTIN, and Bank/UPI details in Settings to auto-fill all invoices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // KPI 2x2 Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
                ) {
                    StatKpiCard(
                        label = "Total Sales",
                        value = GstEngine.formatCurrency(kpis[0]),
                        subtitle = "${bills.count { GstEngine.salesSign(it) != 0 }} bills",
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Default.ReceiptLong,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatKpiCard(
                        label = "Collected",
                        value = GstEngine.formatCurrency(kpis[1]),
                        subtitle = "Received",
                        accentColor = StatusPaid,
                        icon = Icons.Default.CheckCircle,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
                ) {
                    StatKpiCard(
                        label = "Pending",
                        value = GstEngine.formatCurrency(kpis[2]),
                        subtitle = "Receivable",
                        accentColor = StatusUnpaid,
                        icon = Icons.Default.Schedule,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatKpiCard(
                        label = "Overdue",
                        value = GstEngine.formatCurrency(kpis[3]),
                        subtitle = "${kpis[4].toInt()} overdue",
                        accentColor = StatusOverdue,
                        icon = Icons.Default.Warning,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }

        // Search & FY selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchBarField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search invoice no, client, GSTIN, phone...",
                    tag = "dashboard_search"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !showTrash && statusFilter == "all",
                        onClick = { showTrash = false; statusFilter = "all" },
                        shape = RoundedCornerShape(50),
                        label = { Text("All (${bills.size})") }
                    )
                    listOf("unpaid" to "Unpaid", "partial" to "Partial", "paid" to "Paid", "overdue" to "Overdue", "cancelled" to "Cancelled").forEach { (key, label) ->
                        FilterChip(
                            selected = !showTrash && statusFilter == key,
                            onClick = { showTrash = false; statusFilter = key },
                            shape = RoundedCornerShape(50),
                            label = { Text(label) }
                        )
                    }
                    if (perms.canDeleteBills) {
                        FilterChip(
                            selected = showTrash,
                            onClick = { showTrash = !showTrash },
                            shape = RoundedCornerShape(50),
                            label = { Text("Trash (${trashedBills.size})") },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { selectedFy = "all" },
                        shape = RoundedCornerShape(50),
                        label = { Text("All Years") },
                        colors = if (selectedFy == "all") AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else AssistChipDefaults.assistChipColors()
                    )
                    fyOptions.forEach { fy ->
                        AssistChip(
                            onClick = { selectedFy = fy.value },
                            shape = RoundedCornerShape(50),
                            label = { Text(fy.label) },
                            colors = if (selectedFy == fy.value) AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else AssistChipDefaults.assistChipColors()
                        )
                    }
                }
            }
        }

        if (filteredBills.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = if (showTrash) Icons.Default.DeleteOutline else Icons.Default.Description,
                    title = if (showTrash) "Trash is empty" else "No invoices found",
                    subtitle = if (showTrash) "Deleted invoices stay here until restored or purged." else "Create your first GST Tax Invoice, or load starter sample data to quickly test products, clients & invoices.",
                    actionLabel = if (showTrash || !perms.canCreateBills) null else "Create Invoice",
                    onAction = if (showTrash || !perms.canCreateBills) null else onNewInvoice
                )
                if (!showTrash && bills.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.loadSampleBusinessData() },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_load_sample_data")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Load Starter / Sample Business Data")
                    }
                }
            }
        } else {
            items(filteredBills, key = { it.id }) { bill ->
                InvoiceRowCard(
                    bill = bill,
                    isTrashed = showTrash,
                    canCreate = perms.canCreateBills,
                    canEdit = perms.canEditBills,
                    canDelete = perms.canDeleteBills,
                    onClick = { if (!showTrash && perms.canEditBills) onEditBill(bill) },
                    onRecordPayment = { paymentDialogBill = bill },
                    onMarkPaid = { viewModel.markBillPaid(bill) },
                    onMarkUnpaid = { viewModel.markBillUnpaid(bill) },
                    onDuplicate = { viewModel.duplicateBill(bill) { onNewInvoice() } },
                    onConvertToTaxInvoice = { viewModel.duplicateBill(bill, InvoiceType.TAX_INVOICE) { onNewInvoice() } },
                    onToggleCancel = { viewModel.toggleCancelBill(bill) },
                    onSharePdf = {
                        runCatching {
                            val file = InvoicePdfGenerator.generateInvoicePdf(context, bill, profile)
                            InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Invoice ${bill.invoiceNumber}")
                        }.onFailure { viewModel.notify("Could not generate PDF: ${it.message}") }
                    },
                    onTrash = { viewModel.trashBill(bill) },
                    onRestore = { viewModel.restoreBill(bill) },
                    onPurge = { viewModel.purgeBill(bill.id) }
                )
            }
        }
    }

    paymentDialogBill?.let { target ->
        RecordPaymentDialog(
            bill = target,
            onDismiss = { paymentDialogBill = null },
            onConfirm = { amount, mode, date, note ->
                viewModel.recordPayment(target, amount, mode, date, note)
                paymentDialogBill = null
            }
        )
    }
}

@Composable
private fun InvoiceRowCard(
    bill: BillDocument,
    isTrashed: Boolean,
    canCreate: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onClick: () -> Unit,
    onRecordPayment: () -> Unit,
    onMarkPaid: () -> Unit,
    onMarkUnpaid: () -> Unit,
    onDuplicate: () -> Unit,
    onConvertToTaxInvoice: () -> Unit,
    onToggleCancel: () -> Unit,
    onSharePdf: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onPurge: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val type = InvoiceType.fromKey(bill.invoiceType)
    val isExport = type == InvoiceType.EXPORT_INVOICE
    val currency = bill.options.currency.ifBlank { "INR" }
    val balance = (GstEngine.amountDue(bill) - bill.paidAmount).coerceAtLeast(0.0)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invoice_card_${bill.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = bill.invoiceNumber,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bill.clientName.ifBlank { "Walk-in Customer" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Date: ${GstEngine.formatDisplayDate(bill.invoiceDate)}" +
                            if (bill.dueDate.isNotBlank()) "  •  Due: ${GstEngine.formatDisplayDate(bill.dueDate)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = GstEngine.formatCurrency(bill.totals.total, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    StatusPill(status = bill.status)
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (balance > 0.01 && bill.status != "cancelled")
                        "Balance: ${GstEngine.formatCurrency(balance, currency)}"
                    else if (bill.paidAmount > 0.0)
                        "Paid: ${GstEngine.formatCurrency(bill.paidAmount, currency)}"
                    else if (isExport)
                        "Export • ${bill.packingList.size} pack${if (bill.packingList.size == 1) "" else "s"}"
                    else "GST: ${GstEngine.formatCurrency(bill.totals.totalTaxAmount, currency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (balance > 0.01 && bill.status != "cancelled") StatusOverdue else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isTrashed) {
                        if (canDelete) {
                            TextButton(onClick = onRestore) { Text("Restore") }
                            TextButton(onClick = onPurge, colors = ButtonDefaults.textButtonColors(contentColor = StatusOverdue)) {
                                Text("Delete")
                            }
                        }
                    } else {
                        if (canEdit && bill.status != "paid" && bill.status != "cancelled" && GstEngine.salesSign(bill) > 0) {
                            TextButton(onClick = onRecordPayment) { Text("Pay") }
                        }
                        IconButton(onClick = onSharePdf) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Share PDF", tint = MaterialTheme.colorScheme.primary)
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More actions")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                if (canEdit) {
                                    DropdownMenuItem(text = { Text("Edit Invoice") }, onClick = { menuExpanded = false; onClick() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                                }
                                DropdownMenuItem(text = { Text("Share / Print PDF") }, onClick = { menuExpanded = false; onSharePdf() }, leadingIcon = { Icon(Icons.Default.Share, null) })
                                if (canEdit && bill.status != "cancelled") {
                                    DropdownMenuItem(text = { Text("Record Payment") }, onClick = { menuExpanded = false; onRecordPayment() }, leadingIcon = { Icon(Icons.Default.Payments, null) })
                                    if (bill.status != "paid") {
                                        DropdownMenuItem(text = { Text("Mark Paid") }, onClick = { menuExpanded = false; onMarkPaid() }, leadingIcon = { Icon(Icons.Default.CheckCircle, null) })
                                    } else {
                                        DropdownMenuItem(text = { Text("Mark Unpaid") }, onClick = { menuExpanded = false; onMarkUnpaid() }, leadingIcon = { Icon(Icons.Default.Undo, null) })
                                    }
                                }
                                if (canCreate) {
                                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuExpanded = false; onDuplicate() }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) })
                                    if (type == InvoiceType.QUOTATION || type == InvoiceType.PROFORMA || type == InvoiceType.SALES_ORDER) {
                                        DropdownMenuItem(text = { Text("Convert to Tax Invoice") }, onClick = { menuExpanded = false; onConvertToTaxInvoice() }, leadingIcon = { Icon(Icons.Default.Transform, null) })
                                    }
                                }
                                if (canEdit) {
                                    DropdownMenuItem(
                                        text = { Text(if (bill.status == "cancelled") "Uncancel" else "Cancel Invoice") },
                                        onClick = { menuExpanded = false; onToggleCancel() },
                                        leadingIcon = { Icon(Icons.Default.Block, null) }
                                    )
                                }
                                if (canDelete) {
                                    DropdownMenuItem(
                                        text = { Text("Move to Trash", color = StatusOverdue) },
                                        onClick = { menuExpanded = false; onTrash() },
                                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = StatusOverdue) }
                                    )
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
private fun RecordPaymentDialog(
    bill: BillDocument,
    onDismiss: () -> Unit,
    onConfirm: (Double, String, String, String) -> Unit
) {
    val due = (GstEngine.amountDue(bill) - bill.paidAmount).coerceAtLeast(0.0)
    var amountText by remember { mutableStateOf(if (due > 0) String.format("%.2f", due) else "") }
    var mode by remember { mutableStateOf("upi") }
    var date by remember { mutableStateOf(GstEngine.localToday()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${bill.invoiceNumber} • ${bill.clientName}\nBalance due: ${GstEngine.formatCurrency(due)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount Received *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownSelector(
                    label = "Payment Mode",
                    selectedLabel = GstEngine.paymentModeLabel(mode),
                    options = GstEngine.PAYMENT_MODES,
                    onSelect = { mode = it }
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reference / UTR / Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) onConfirm(amt, mode, date, note)
                },
                modifier = Modifier.testTag("confirm_payment_button")
            ) { Text("Save Payment") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
