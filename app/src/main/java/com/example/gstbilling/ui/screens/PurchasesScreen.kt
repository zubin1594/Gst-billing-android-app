package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.example.gstbilling.domain.ClientRecord
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.ProductRecord
import com.example.gstbilling.domain.PurchaseItem
import com.example.gstbilling.domain.PurchaseRecord
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid

@Composable
fun PurchasesScreen(viewModel: BillingViewModel) {
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var partyFilter by remember { mutableStateOf("all") } // all | party | non-party
    var editing by remember { mutableStateOf<PurchaseRecord?>(null) }

    val totalPurchases = remember(purchases) { purchases.sumOf { it.totalAmount } }
    val totalItc = remember(purchases) { purchases.sumOf { it.totalTax + it.cessAmount } }

    val filtered = remember(purchases, search, partyFilter) {
        val q = search.trim().lowercase()
        purchases.filter { p ->
            val matchParty = when (partyFilter) {
                "party" -> p.isPartyPurchase
                "non-party" -> !p.isPartyPurchase
                else -> true
            }
            val matchQ = q.isEmpty() ||
                p.supplierName.lowercase().contains(q) ||
                p.supplierGstin.lowercase().contains(q) ||
                p.invoiceNumber.lowercase().contains(q) ||
                p.items.any { it.name.lowercase().contains(q) }
            matchParty && matchQ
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchBarField(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search party, item, GSTIN, bill no...",
                        modifier = Modifier.weight(1f),
                        tag = "purchases_search"
                    )
                    FilledIconButton(
                        onClick = {
                            editing = PurchaseRecord(
                                date = GstEngine.localToday(),
                                isPartyPurchase = true,
                                items = listOf(PurchaseItem(quantity = 1.0, taxPercent = 18.0))
                            )
                        },
                        modifier = Modifier.size(52.dp).testTag("add_purchase_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Purchase Bill")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = partyFilter == "all", onClick = { partyFilter = "all" }, label = { Text("All (${purchases.size})") })
                    FilterChip(
                        selected = partyFilter == "party",
                        onClick = { partyFilter = "party" },
                        label = { Text("Party (${purchases.count { it.isPartyPurchase }})") }
                    )
                    FilterChip(
                        selected = partyFilter == "non-party",
                        onClick = { partyFilter = "non-party" },
                        label = { Text("Non-Party (${purchases.count { !it.isPartyPurchase }})") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ShoppingCart,
                    title = "No purchase bills recorded",
                    subtitle = "Record Party or Non-Party item purchases to auto-update stock, claim Input Tax Credit (ITC) in GSTR-3B, and reconcile GSTR-2B.",
                    actionLabel = "Add Item Purchase",
                    onAction = {
                        editing = PurchaseRecord(
                            date = GstEngine.localToday(),
                            isPartyPurchase = true,
                            items = listOf(PurchaseItem(quantity = 1.0, taxPercent = 18.0))
                        )
                    }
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        p.supplierName.ifBlank { if (p.isPartyPurchase) "Supplier" else "Non-Party / Cash Purchase" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        color = if (p.isPartyPurchase) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            if (p.isPartyPurchase) "Party" else "Non-Party",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    "Bill #${p.invoiceNumber.ifBlank { "—" }} • ${GstEngine.formatDisplayDate(p.date)} • ${p.items.size} item(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (p.items.isNotEmpty()) {
                                    Text(
                                        p.items.joinToString(", ") { "${it.name} (${trimPurchaseDouble(it.quantity)} ${it.unit})" }.take(70),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
            clients = clients,
            products = products,
            businessState = profile.state,
            onDismiss = { editing = null },
            onSave = { viewModel.savePurchase(it); editing = null }
        )
    }
}

@Composable
private fun PurchaseFormDialog(
    initial: PurchaseRecord,
    clients: List<ClientRecord>,
    products: List<ProductRecord>,
    businessState: String,
    onDismiss: () -> Unit,
    onSave: (PurchaseRecord) -> Unit
) {
    var isPartyPurchase by remember { mutableStateOf(initial.isPartyPurchase) }
    var partyId by remember { mutableStateOf(initial.partyId) }
    var supplierName by remember { mutableStateOf(initial.supplierName) }
    var supplierGstin by remember { mutableStateOf(initial.supplierGstin) }
    var supplierPhone by remember { mutableStateOf(initial.supplierPhone) }
    var supplierState by remember { mutableStateOf(initial.supplierState) }
    var invoiceNumber by remember { mutableStateOf(initial.invoiceNumber) }
    var date by remember { mutableStateOf(initial.date.ifBlank { GstEngine.localToday() }) }
    var items by remember {
        mutableStateOf(
            if (initial.items.isNotEmpty()) initial.items
            else listOf(PurchaseItem(quantity = 1.0, taxPercent = 18.0))
        )
    }
    var interstate by remember { mutableStateOf(initial.interstate) }
    var reverseCharge by remember { mutableStateOf(initial.reverseCharge) }
    var paymentStatus by remember { mutableStateOf(initial.paymentStatus) }
    var paymentMode by remember { mutableStateOf(initial.paymentMode) }
    var tdsSection by remember { mutableStateOf(initial.tdsSection) }
    var tdsRateText by remember { mutableStateOf(if (initial.tdsRate > 0) initial.tdsRate.toString() else "") }
    var tcsAmountText by remember { mutableStateOf(if (initial.tcsAmount > 0) initial.tcsAmount.toString() else "") }
    var note by remember { mutableStateOf(initial.note) }

    var showPartyPicker by remember { mutableStateOf(false) }
    var showProductPickerIdx by remember { mutableStateOf<Int?>(null) }

    // Live totals across all purchase items
    val computed = remember(items, tdsRateText, tcsAmountText) {
        var taxable = 0.0
        var totalTax = 0.0
        var cess = 0.0
        items.forEach { it ->
            val gross = it.quantity * it.rate
            val disc = if (it.discountType == "percent") gross * it.discount.coerceIn(0.0, 100.0) / 100.0 else it.discount.coerceAtMost(gross)
            val lineTaxable = (gross - disc).coerceAtLeast(0.0)
            val lineTax = GstEngine.r2(lineTaxable * it.taxPercent / 100.0)
            val lineCess = GstEngine.r2(lineTaxable * it.cessPercent / 100.0)
            taxable += lineTaxable
            totalTax += lineTax
            cess += lineCess
        }
        val rTaxable = GstEngine.r2(taxable)
        val rTax = GstEngine.r2(totalTax)
        val rCess = GstEngine.r2(cess)
        val tcsAmt = GstEngine.r2(tcsAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
        val tdsRate = tdsRateText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val tdsAmt = if (tdsRate > 0) GstEngine.r2(rTaxable * tdsRate / 100.0) else 0.0
        val grand = GstEngine.r2(rTaxable + rTax + rCess + tcsAmt)
        PurchaseCalc(rTaxable, rTax, rCess, tcsAmt, tdsRate, tdsAmt, grand)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add Item Purchase" else "Edit Purchase Bill") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Party vs Non-Party Toggle
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = isPartyPurchase,
                        onClick = { isPartyPurchase = true },
                        label = { Text("With Party") },
                        modifier = Modifier.testTag("purchase_mode_party")
                    )
                    FilterChip(
                        selected = !isPartyPurchase,
                        onClick = {
                            isPartyPurchase = false
                            partyId = ""
                            if (supplierName.isBlank()) supplierName = "Cash / Non-Party Supplier"
                        },
                        label = { Text("Non-Party (Cash/Walk-in)") },
                        modifier = Modifier.testTag("purchase_mode_non_party")
                    )
                }

                if (isPartyPurchase) {
                    if (clients.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { showPartyPicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (partyId.isNotBlank()) "Change Selected Party" else "Pick Saved Party / Supplier")
                        }
                    }
                    OutlinedTextField(
                        value = supplierName,
                        onValueChange = { supplierName = it },
                        label = { Text("Party / Supplier Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = supplierGstin,
                            onValueChange = { raw ->
                                val clean = raw.uppercase().take(15)
                                supplierGstin = clean
                                val dec = GstEngine.decodeGstin(clean)
                                if (dec.stateName.isNotEmpty()) {
                                    supplierState = dec.stateName
                                    if (businessState.isNotBlank()) {
                                        interstate = !dec.stateName.equals(businessState, ignoreCase = true)
                                    }
                                }
                            },
                            label = { Text("Supplier GSTIN") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = supplierPhone,
                            onValueChange = { supplierPhone = it },
                            label = { Text("Phone") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = supplierName,
                        onValueChange = { supplierName = it },
                        label = { Text("Vendor / Shop Name (optional)") },
                        placeholder = { Text("Cash / Walk-in Purchase") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = supplierPhone,
                        onValueChange = { supplierPhone = it },
                        label = { Text("Contact Phone (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = invoiceNumber,
                        onValueChange = { invoiceNumber = it },
                        label = { Text("Bill / Ref No") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Purchased Items (${items.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { items = items + PurchaseItem(quantity = 1.0, taxPercent = 18.0) }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Item")
                    }
                }

                items.forEachIndexed { idx, item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Item #${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Row {
                                    if (products.isNotEmpty()) {
                                        TextButton(onClick = { showProductPickerIdx = idx }) { Text("From Catalog") }
                                    }
                                    if (items.size > 1) {
                                        IconButton(onClick = { items = items.filterIndexed { i, _ -> i != idx } }) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove item", modifier = Modifier.size(18.dp), tint = StatusOverdue)
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = item.name,
                                onValueChange = { v -> items = items.updateAt(idx, item.copy(name = v)) },
                                label = { Text("Item Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = if (item.quantity == 0.0) "" else trimPurchaseDouble(item.quantity),
                                    onValueChange = { v -> items = items.updateAt(idx, item.copy(quantity = v.toDoubleOrNull() ?: 0.0)) },
                                    label = { Text("Qty") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.75f)
                                )
                                OutlinedTextField(
                                    value = if (item.rate == 0.0) "" else trimPurchaseDouble(item.rate),
                                    onValueChange = { v -> items = items.updateAt(idx, item.copy(rate = v.toDoubleOrNull() ?: 0.0)) },
                                    label = { Text("Rate") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = if (item.discount == 0.0) "" else trimPurchaseDouble(item.discount),
                                    onValueChange = { v -> items = items.updateAt(idx, item.copy(discount = v.toDoubleOrNull() ?: 0.0)) },
                                    label = { Text("Disc") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.75f)
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("GST:", style = MaterialTheme.typography.labelSmall)
                                listOf(0.0, 5.0, 12.0, 18.0, 28.0).forEach { r ->
                                    FilterChip(
                                        selected = item.taxPercent == r,
                                        onClick = { items = items.updateAt(idx, item.copy(taxPercent = r)) },
                                        label = { Text("${r.toInt()}%") }
                                    )
                                }
                                FilterChip(
                                    selected = item.isRawMaterial,
                                    onClick = { items = items.updateAt(idx, item.copy(isRawMaterial = !item.isRawMaterial)) },
                                    label = { Text("Raw Material") }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = item.batchNo,
                                    onValueChange = { v -> items = items.updateAt(idx, item.copy(batchNo = v)) },
                                    label = { Text("Batch (opt)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = item.serialNo,
                                    onValueChange = { v -> items = items.updateAt(idx, item.copy(serialNo = v)) },
                                    label = { Text("Serial (opt)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = interstate, onClick = { interstate = !interstate }, label = { Text("Inter-state (IGST)") })
                    FilterChip(selected = reverseCharge, onClick = { reverseCharge = !reverseCharge }, label = { Text("RCM") })
                }

                // Optional TDS Payable & TCS Paid
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = tdsSection,
                        onValueChange = { tdsSection = it.uppercase() },
                        label = { Text("TDS Sec (opt)") },
                        placeholder = { Text("194C/194Q") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tdsRateText,
                        onValueChange = { tdsRateText = it },
                        label = { Text("TDS %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                    OutlinedTextField(
                        value = tcsAmountText,
                        onValueChange = { tcsAmountText = it },
                        label = { Text("TCS Paid") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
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

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "Taxable: ${GstEngine.formatCurrency(computed.taxable)}  •  GST: ${GstEngine.formatCurrency(computed.tax)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (computed.tdsAmt > 0 || computed.tcsAmt > 0) {
                            Text(
                                "TDS Deducted: ${GstEngine.formatCurrency(computed.tdsAmt)}  •  TCS Paid: ${GstEngine.formatCurrency(computed.tcsAmt)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            "Grand Total: ${GstEngine.formatCurrency(computed.total)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanItems = items.filter { it.name.isNotBlank() && it.quantity > 0 && it.rate >= 0 }
                    if (cleanItems.isNotEmpty()) {
                        val finalSupplier = supplierName.trim().ifBlank {
                            if (isPartyPurchase) "Supplier" else "Cash / Non-Party Supplier"
                        }
                        onSave(
                            initial.copy(
                                date = date,
                                isPartyPurchase = isPartyPurchase,
                                partyId = if (isPartyPurchase) partyId else "",
                                supplierName = finalSupplier,
                                supplierGstin = if (isPartyPurchase) supplierGstin.trim() else "",
                                supplierPhone = supplierPhone.trim(),
                                supplierState = supplierState.trim(),
                                invoiceNumber = invoiceNumber.trim(),
                                items = cleanItems,
                                interstate = interstate,
                                reverseCharge = reverseCharge,
                                taxableAmount = computed.taxable,
                                totalTax = computed.tax,
                                cessAmount = computed.cess,
                                tcsAmount = computed.tcsAmt,
                                totalAmount = computed.total,
                                paymentStatus = paymentStatus,
                                paidAmount = if (paymentStatus == "Paid") computed.total else initial.paidAmount,
                                paymentMode = paymentMode,
                                tdsSection = tdsSection.trim(),
                                tdsRate = computed.tdsRate,
                                tdsAmount = computed.tdsAmt,
                                note = note.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_purchase_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showPartyPicker) {
        AlertDialog(
            onDismissRequest = { showPartyPicker = false },
            title = { Text("Pick Party / Supplier") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(clients) { _, c ->
                        ListItem(
                            headlineContent = { Text(c.name, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text(listOf(c.gstin, c.state, c.phone).filter { it.isNotBlank() }.joinToString(" • ")) },
                            trailingContent = {
                                TextButton(onClick = {
                                    partyId = c.id
                                    supplierName = c.name
                                    supplierGstin = c.gstin
                                    supplierPhone = c.phone
                                    supplierState = c.state
                                    if (businessState.isNotBlank() && c.state.isNotBlank()) {
                                        interstate = !c.state.equals(businessState, ignoreCase = true)
                                    }
                                    showPartyPicker = false
                                }) { Text("Select") }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPartyPicker = false }) { Text("Close") } }
        )
    }

    showProductPickerIdx?.let { idx ->
        AlertDialog(
            onDismissRequest = { showProductPickerIdx = null },
            title = { Text("Pick Item from Catalog") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(products) { _, p ->
                        ListItem(
                            headlineContent = { Text(p.name, fontWeight = FontWeight.Medium) },
                            supportingContent = {
                                Text("Buy: ${GstEngine.formatCurrency(if (p.purchasePrice > 0) p.purchasePrice else p.sellingPrice)} • GST ${p.taxPercent.toInt()}% • Stock: ${p.stock?.let { trimPurchaseDouble(it) } ?: "—"}")
                            },
                            trailingContent = {
                                TextButton(onClick = {
                                    val cur = items.getOrNull(idx) ?: PurchaseItem()
                                    val updated = cur.copy(
                                        productId = p.id,
                                        name = p.name,
                                        hsn = p.hsn,
                                        unit = p.unit,
                                        rate = if (p.purchasePrice > 0) p.purchasePrice else p.sellingPrice,
                                        taxPercent = p.taxPercent,
                                        cessPercent = p.cessPercent,
                                        category = p.category,
                                        batchNo = p.batchNo,
                                        expiryDate = p.expiryDate,
                                        serialNo = p.serialNo
                                    )
                                    items = items.updateAt(idx, updated)
                                    showProductPickerIdx = null
                                }) { Text("Pick") }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showProductPickerIdx = null }) { Text("Close") } }
        )
    }
}

private data class PurchaseCalc(
    val taxable: Double,
    val tax: Double,
    val cess: Double,
    val tcsAmt: Double,
    val tdsRate: Double,
    val tdsAmt: Double,
    val total: Double
)

private fun <T> List<T>.updateAt(index: Int, item: T): List<T> =
    mapIndexed { i, old -> if (i == index) item else old }

private fun trimPurchaseDouble(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format("%.2f", v)
