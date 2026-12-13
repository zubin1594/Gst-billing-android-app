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
import com.example.gstbilling.domain.ClientRecord
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.ui.BillingViewModel
import androidx.compose.foundation.horizontalScroll
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.ui.theme.StatusPartial

@Composable
fun ClientsScreen(
    viewModel: BillingViewModel,
    onNewInvoiceForClient: (ClientRecord) -> Unit
) {
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var partyFilter by remember { mutableStateOf("all") } // all | customer | supplier | both
    var editingClient by remember { mutableStateOf<ClientRecord?>(null) }
    var showForm by remember { mutableStateOf(false) }

    val filtered = remember(clients, search, partyFilter) {
        val q = search.trim().lowercase()
        clients.filter { c ->
            val matchType = when (partyFilter) {
                "customer" -> c.partyType == "customer" || c.partyType == "both"
                "supplier" -> c.partyType == "supplier" || c.partyType == "both"
                "both" -> c.partyType == "both"
                else -> true
            }
            val matchQ = q.isEmpty() ||
                c.name.lowercase().contains(q) ||
                c.gstin.lowercase().contains(q) ||
                c.phone.lowercase().contains(q) ||
                c.state.lowercase().contains(q)
            matchType && matchQ
        }
    }

    // Compute billed & outstanding per client
    val statsByClient = remember(clients, bills) {
        clients.associate { c ->
            val key = c.name.trim().lowercase()
            val cBills = bills.filter { it.clientId == c.id || it.clientName.trim().lowercase() == key }
            val billed = cBills.sumOf { GstEngine.salesSign(it) * it.totals.total }
            val paid = cBills.filter { GstEngine.salesSign(it) > 0 }.sumOf { it.paidAmount }
            val due = (c.openingBalance + cBills.filter { GstEngine.salesSign(it) > 0 }.sumOf { GstEngine.amountDue(it) } - paid).coerceAtLeast(0.0)
            c.id to Triple(billed, due, cBills.size)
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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard(
                    label = "Total Clients",
                    value = clients.size.toString(),
                    icon = Icons.Default.People,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Total Receivable",
                    value = GstEngine.formatCurrency(statsByClient.values.sumOf { it.second }),
                    accentColor = StatusOverdue,
                    icon = Icons.Default.AccountBalanceWallet,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SearchBarField(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search client / party name, GSTIN, phone...",
                        modifier = Modifier.weight(1f),
                        tag = "clients_search"
                    )
                    FilledIconButton(
                        onClick = { editingClient = ClientRecord(); showForm = true },
                        modifier = Modifier.size(52.dp).testTag("add_client_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "Add Client")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = partyFilter == "all", onClick = { partyFilter = "all" }, label = { Text("All (${clients.size})") })
                    FilterChip(
                        selected = partyFilter == "customer",
                        onClick = { partyFilter = "customer" },
                        label = { Text("Customers (${clients.count { it.partyType == "customer" || it.partyType == "both" }})") }
                    )
                    FilterChip(
                        selected = partyFilter == "supplier",
                        onClick = { partyFilter = "supplier" },
                        label = { Text("Suppliers (${clients.count { it.partyType == "supplier" || it.partyType == "both" }})") }
                    )
                    FilterChip(
                        selected = partyFilter == "both",
                        onClick = { partyFilter = "both" },
                        label = { Text("Both (${clients.count { it.partyType == "both" }})") }
                    )
                }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.People,
                    title = "No clients yet",
                    subtitle = "Save customers with their GSTIN, state, and credit limits for one-tap invoicing.",
                    actionLabel = "Add Client",
                    onAction = { editingClient = ClientRecord(); showForm = true }
                )
            }
        } else {
            items(filtered, key = { it.id }) { client ->
                val (billed, due, count) = statsByClient[client.id] ?: Triple(0.0, client.openingBalance, 0)
                val overLimit = client.creditLimit > 0 && due > client.creditLimit
                NeumorphicCard(
                    shape = RoundedCornerShape(20.dp),
                    borderColor = if (overLimit) StatusOverdue else MaterialTheme.colorScheme.outline.copy(alpha = 0.50f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(client.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val (badgeLabel, badgeColor) = when (client.partyType) {
                                        "supplier" -> "Supplier" to StatusPaid
                                        "both" -> "Customer & Supplier" to StatusPartial
                                        else -> "Customer" to MaterialTheme.colorScheme.primary
                                    }
                                    CrmPillBadge(text = badgeLabel, color = badgeColor)
                                }
                                val meta = listOf(client.gstin, client.state, client.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (overLimit) {
                                    Text(
                                        "Exceeds credit limit (${GstEngine.formatCurrency(client.creditLimit)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusOverdue
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    GstEngine.formatCurrency(due),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (due > 0.01) StatusOverdue else StatusPaid
                                )
                                Text(
                                    if (due > 0.01) "Due ($count bills)" else "Settled ($count bills)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                "Billed: ${GstEngine.formatCurrency(billed)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                TextButton(onClick = { onNewInvoiceForClient(client) }) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Invoice")
                                }
                                IconButton(onClick = { editingClient = client; showForm = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit client")
                                }
                                IconButton(onClick = { viewModel.deleteClient(client.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete client", tint = StatusOverdue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForm && editingClient != null) {
        ClientFormDialog(
            initial = editingClient!!,
            onDismiss = { showForm = false },
            onSave = {
                viewModel.saveClient(it)
                showForm = false
            }
        )
    }
}

@Composable
private fun ClientFormDialog(
    initial: ClientRecord,
    onDismiss: () -> Unit,
    onSave: (ClientRecord) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var partyType by remember { mutableStateOf(initial.partyType) }
    var gstin by remember { mutableStateOf(initial.gstin) }
    var phone by remember { mutableStateOf(initial.phone) }
    var email by remember { mutableStateOf(initial.email) }
    var state by remember { mutableStateOf(initial.state) }
    var address by remember { mutableStateOf(initial.address) }
    var isSez by remember { mutableStateOf(initial.isSez) }
    var creditLimit by remember { mutableStateOf(if (initial.creditLimit > 0) initial.creditLimit.toString() else "") }
    var openingBalance by remember { mutableStateOf(if (initial.openingBalance != 0.0) initial.openingBalance.toString() else "") }

    val decoded = remember(gstin) { GstEngine.decodeGstin(gstin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                if (initial.id.isBlank()) "Add Client / Supplier" else "Edit Party",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Party Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = partyType == "customer",
                        onClick = { partyType = "customer" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Customer", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = partyType == "supplier",
                        onClick = { partyType = "supplier" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Supplier", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = partyType == "both",
                        onClick = { partyType = "both" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Both", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (partyType == "supplier") "Supplier / Vendor Name *" else "Client / Business Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("client_name_input")
                )
                OutlinedTextField(
                    value = gstin,
                    onValueChange = { raw ->
                        val clean = raw.uppercase().take(15)
                        gstin = clean
                        val dec = GstEngine.decodeGstin(clean)
                        if (dec.stateName.isNotEmpty()) state = dec.stateName
                    },
                    label = { Text("GSTIN (15 chars)") },
                    supportingText = {
                        if (gstin.isNotBlank()) {
                            Text(
                                if (decoded.valid) "Valid GSTIN • ${decoded.stateName}" else "Check 15-character GSTIN format",
                                color = if (decoded.valid) StatusPaid else StatusOverdue
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("client_gstin_input")
                )
                DropdownSelector(
                    label = "State",
                    selectedLabel = state.ifBlank { "Select State" },
                    options = GstEngine.INDIAN_STATES.map { it to it },
                    onSelect = { state = it }
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = creditLimit,
                        onValueChange = { creditLimit = it },
                        label = { Text("Credit Limit") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = openingBalance,
                        onValueChange = { openingBalance = it },
                        label = { Text("Opening Due") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isSez, onCheckedChange = { isSez = it })
                    Text("SEZ Unit / Developer (IGST)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            initial.copy(
                                name = name.trim(),
                                partyType = partyType,
                                gstin = gstin.trim(),
                                phone = phone.trim(),
                                email = email.trim(),
                                state = state,
                                address = address.trim(),
                                isSez = isSez,
                                creditLimit = creditLimit.toDoubleOrNull() ?: 0.0,
                                openingBalance = openingBalance.toDoubleOrNull() ?: 0.0
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_client_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
