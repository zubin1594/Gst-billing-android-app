package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.gstbilling.domain.*
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.InvoicePdfGenerator

@Composable
fun ReceiptsScreen(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val receipts by viewModel.receipts.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    val totalReceived = remember(receipts) { receipts.sumOf { it.amount } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Total Receipts",
                    value = GstEngine.formatCurrency(totalReceived),
                    subtitle = "${receipts.size} vouchers",
                    accentColor = StatusPaid,
                    icon = Icons.Default.Receipt,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_receipt_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("New Payment Receipt")
            }
        }

        if (receipts.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Receipt,
                    title = "No payment receipts yet",
                    subtitle = "Create payment receipt vouchers manually or automatically when recording payments on invoices."
                )
            }
        } else {
            items(receipts, key = { it.id }) { rcp ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rcp.receiptNo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(rcp.clientName.ifBlank { "Customer" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${GstEngine.formatDisplayDate(rcp.date)} • ${GstEngine.paymentModeLabel(rcp.paymentMode)}" +
                                    if (rcp.invoiceNumber.isNotBlank()) " • Against ${rcp.invoiceNumber}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                GstEngine.formatCurrency(rcp.amount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = StatusPaid
                            )
                            IconButton(onClick = {
                                runCatching {
                                    val file = InvoicePdfGenerator.generateReceiptPdf(context, rcp, profile)
                                    InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Receipt ${rcp.receiptNo}")
                                }.onFailure { viewModel.notify("PDF error: ${it.message}") }
                            }) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = "Share Receipt PDF", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { viewModel.deleteReceipt(rcp.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete receipt", tint = StatusOverdue)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var clientName by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf("upi") }
        var date by remember { mutableStateOf(GstEngine.localToday()) }
        var invoiceNo by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Receipt Voucher") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Client Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = invoiceNo, onValueChange = { invoiceNo = it }, label = { Text("Against Invoice (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Reference / Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (clientName.isNotBlank() && amt > 0) {
                        viewModel.saveReceipt(
                            ReceiptRecord(date = date, clientName = clientName.trim(), invoiceNumber = invoiceNo.trim(), amount = amt, paymentMode = mode, referenceNote = note.trim())
                        )
                        showAdd = false
                    }
                }) { Text("Save Receipt") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun RecurringScreen(viewModel: BillingViewModel) {
    val templates by viewModel.recurring.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_recurring_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("New Recurring Schedule")
            }
        }

        if (templates.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Autorenew,
                    title = "No recurring invoices yet",
                    subtitle = "Automate monthly retainers, AMC contracts, and rent invoices with one-tap generation."
                )
            }
        } else {
            items(templates, key = { it.id }) { tpl ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tpl.clientName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${tpl.frequency.replaceFirstChar { it.uppercase() }} • Next: ${GstEngine.formatDisplayDate(tpl.nextDate)} • Generated: ${tpl.occurrencesGenerated}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(GstEngine.formatCurrency(tpl.totalAmount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusPill(status = if (tpl.active) "active" else "paused")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { viewModel.saveRecurring(tpl.copy(active = !tpl.active)) }) {
                                Text(if (tpl.active) "Pause" else "Resume")
                            }
                            FilledTonalButton(onClick = { viewModel.generateRecurringNow(tpl) }) {
                                Text("Generate Now")
                            }
                            IconButton(onClick = { viewModel.deleteRecurring(tpl.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete schedule", tint = StatusOverdue)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var clientName by remember { mutableStateOf("") }
        var clientState by remember { mutableStateOf(profile.state) }
        var itemName by remember { mutableStateOf("Monthly Retainer") }
        var rateText by remember { mutableStateOf("") }
        var gstRate by remember { mutableStateOf(18.0) }
        var frequency by remember { mutableStateOf("monthly") }
        var nextDate by remember { mutableStateOf(GstEngine.localToday()) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Recurring Invoice") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Client Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownSelector(
                        label = "Client State",
                        selectedLabel = clientState.ifBlank { "Select State" },
                        options = GstEngine.INDIAN_STATES.map { it to it },
                        onSelect = { clientState = it }
                    )
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Service / Item Description *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("Rate *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        DropdownSelector(
                            label = "GST %",
                            selectedLabel = "${gstRate.toInt()}%",
                            options = GstEngine.GST_RATES.map { it to "${it.toInt()}%" },
                            onSelect = { gstRate = it },
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownSelector(
                            label = "Frequency",
                            selectedLabel = frequency.replaceFirstChar { it.uppercase() },
                            options = listOf("weekly" to "Weekly", "monthly" to "Monthly", "quarterly" to "Quarterly", "yearly" to "Yearly"),
                            onSelect = { frequency = it },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(value = nextDate, onValueChange = { nextDate = it }, label = { Text("Next Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val rate = rateText.toDoubleOrNull() ?: 0.0
                    if (clientName.isNotBlank() && rate > 0) {
                        val items = listOf(InvoiceLineItem(id = "r1", name = itemName, quantity = 1.0, rate = rate, taxPercent = gstRate))
                        val totals = GstEngine.computeInvoiceTotals(items, profile, clientState, "", "India", false, clientState, InvoiceOptions())
                        viewModel.saveRecurring(
                            RecurringTemplate(
                                clientName = clientName.trim(),
                                clientState = clientState,
                                frequency = frequency,
                                nextDate = nextDate,
                                items = items,
                                totalAmount = totals.total
                            )
                        )
                        showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}
