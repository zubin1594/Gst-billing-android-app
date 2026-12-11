package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.PurchaseItem
import com.example.gstbilling.domain.PurchaseRecord
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid

@Composable
fun PurchasesScreen(viewModel: BillingViewModel) {
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<PurchaseRecord?>(null) }

    val totalPurchases = remember(purchases) { purchases.sumOf { it.totalAmount } }
    val totalItc = remember(purchases) { purchases.sumOf { it.totalTax + it.cessAmount } }

    val filtered = remember(purchases, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) purchases
        else purchases.filter {
            it.supplierName.lowercase().contains(q) ||
                it.supplierGstin.lowercase().contains(q) ||
                it.invoiceNumber.lowercase().contains(q)
        }
    }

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
                    label = "Total Purchases",
                    value = GstEngine.formatCurrency(totalPurchases),
                    subtitle = "${purchases.size} bills",
                    icon = Icons.Default.ShoppingCart,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Eligible ITC",
                    value = GstEngine.formatCurrency(totalItc),
                    subtitle = "Input GST Credit",
                    accentColor = StatusPaid,
                    icon = Icons.Default.Verified,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchBarField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search supplier, GSTIN, bill no...",
                    modifier = Modifier.weight(1f),
                    tag = "purchases_search"
                )
                FilledIconButton(
                    onClick = { editing = PurchaseRecord(date = GstEngine.localToday()) },
                    modifier = Modifier.size(52.dp).testTag("add_purchase_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Purchase Bill")
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ShoppingCart,
                    title = "No purchase bills recorded",
                    subtitle = "Record supplier bills to claim Input Tax Credit (ITC) in GSTR-3B and reconcile GSTR-2B.",
                    actionLabel = "Add Purchase Bill",
                    onAction = { editing = PurchaseRecord(date = GstEngine.localToday()) }
                )
            }
        } else {
            items(filtered, key = { it.id }) { p ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.supplierName.ifBlank { "Supplier" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Bill #${p.invoiceNumber.ifBlank { "—" }} • ${GstEngine.formatDisplayDate(p.date)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (p.supplierGstin.isNotBlank()) {
                                    Text("GSTIN: ${p.supplierGstin}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(GstEngine.formatCurrency(p.totalAmount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                StatusPill(status = p.paymentStatus)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Taxable: ${GstEngine.formatCurrency(p.taxableAmount)} • ITC: ${GstEngine.formatCurrency(p.totalTax)} (${if (p.interstate) "IGST" else "CGST+SGST"})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                IconButton(onClick = { editing = p }) { Icon(Icons.Default.Edit, contentDescription = "Edit purchase") }
                                IconButton(onClick = { viewModel.deletePurchase(p.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete purchase", tint = StatusOverdue) }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { rec ->
        PurchaseFormDialog(
            initial = rec,
            onDismiss = { editing = null },
            onSave = { viewModel.savePurchase(it); editing = null }
        )
    }
}

@Composable
private fun PurchaseFormDialog(
    initial: PurchaseRecord,
    onDismiss: () -> Unit,
    onSave: (PurchaseRecord) -> Unit
) {
    var supplierName by remember { mutableStateOf(initial.supplierName) }
    var supplierGstin by remember { mutableStateOf(initial.supplierGstin) }
    var invoiceNumber by remember { mutableStateOf(initial.invoiceNumber) }
    var date by remember { mutableStateOf(initial.date.ifBlank { GstEngine.localToday() }) }
    var itemDesc by remember { mutableStateOf(initial.items.firstOrNull()?.name ?: "") }
    var taxableText by remember { mutableStateOf(if (initial.taxableAmount > 0) initial.taxableAmount.toString() else "") }
    var gstRate by remember { mutableStateOf(initial.items.firstOrNull()?.taxPercent ?: 18.0) }
    var interstate by remember { mutableStateOf(initial.interstate) }
    var reverseCharge by remember { mutableStateOf(initial.reverseCharge) }
    var paymentStatus by remember { mutableStateOf(initial.paymentStatus) }
    var paymentMode by remember { mutableStateOf(initial.paymentMode) }

    val taxable = taxableText.toDoubleOrNull() ?: 0.0
    val taxAmt = GstEngine.r2(taxable * gstRate / 100.0)
    val total = GstEngine.r2(taxable + taxAmt)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add Purchase Bill" else "Edit Purchase Bill") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = supplierName, onValueChange = { supplierName = it }, label = { Text("Supplier Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = supplierGstin, onValueChange = { supplierGstin = it.uppercase().take(15) }, label = { Text("Supplier GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = invoiceNumber, onValueChange = { invoiceNumber = it }, label = { Text("Bill No *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = itemDesc, onValueChange = { itemDesc = it }, label = { Text("Goods / Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = taxableText,
                        onValueChange = { taxableText = it },
                        label = { Text("Taxable Value *") },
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
                    FilterChip(selected = interstate, onClick = { interstate = !interstate }, label = { Text("Inter-state (IGST)") })
                    FilterChip(selected = reverseCharge, onClick = { reverseCharge = !reverseCharge }, label = { Text("RCM") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownSelector(
                        label = "Status",
                        selectedLabel = paymentStatus,
                        options = listOf("Unpaid" to "Unpaid", "Partial" to "Partial", "Paid" to "Paid"),
                        onSelect = { paymentStatus = it },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownSelector(
                        label = "Mode",
                        selectedLabel = GstEngine.paymentModeLabel(paymentMode),
                        options = GstEngine.PAYMENT_MODES,
                        onSelect = { paymentMode = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "Tax: ${GstEngine.formatCurrency(taxAmt)}  •  Total: ${GstEngine.formatCurrency(total)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (supplierName.isNotBlank() && taxable > 0) {
                        onSave(
                            initial.copy(
                                date = date,
                                supplierName = supplierName.trim(),
                                supplierGstin = supplierGstin.trim(),
                                invoiceNumber = invoiceNumber.trim(),
                                items = listOf(PurchaseItem(name = itemDesc.ifBlank { "Purchase Goods" }, quantity = 1.0, rate = taxable, taxPercent = gstRate)),
                                interstate = interstate,
                                reverseCharge = reverseCharge,
                                taxableAmount = taxable,
                                totalTax = taxAmt,
                                totalAmount = total,
                                paymentStatus = paymentStatus,
                                paidAmount = if (paymentStatus == "Paid") total else initial.paidAmount,
                                paymentMode = paymentMode
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_purchase_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
