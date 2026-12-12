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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.CashBookEntry
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.CrmPillBadge
import com.example.gstbilling.ui.components.EmptyStateCard
import com.example.gstbilling.ui.components.StatKpiCard
import com.example.gstbilling.ui.components.StatusPill
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid

@Composable
fun CashBookScreen(viewModel: BillingViewModel) {
    val cashEntries by viewModel.cashBookEntries.collectAsStateWithLifecycle()
    val bankEntries by viewModel.bankBookEntries.collectAsStateWithLifecycle()
    val cashBalance by viewModel.cashBalance.collectAsStateWithLifecycle()
    val bankBalance by viewModel.bankBalance.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()

    var selectedAccount by remember { mutableStateOf("bank") } // "bank" | "cash"
    var showAddDialog by remember { mutableStateOf(false) }

    val activeEntries = if (selectedAccount == "bank") bankEntries else cashEntries
    val totalIn = remember(activeEntries) { activeEntries.filter { it.type == "in" }.sumOf { it.amount } }
    val totalOut = remember(activeEntries) { activeEntries.filter { it.type == "out" }.sumOf { it.amount } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Dual Live Balance Cards: Bank Balance & Cash in Hand
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Bank Balance",
                    value = GstEngine.formatCurrency(bankBalance),
                    subtitle = profile.bankName.ifBlank { "Auto-synced Bank/UPI" },
                    accentColor = if (bankBalance >= 0) StatusPaid else StatusOverdue,
                    icon = Icons.Default.AccountBalance,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Cash in Hand",
                    value = GstEngine.formatCurrency(cashBalance),
                    subtitle = "Live Cash Ledger",
                    accentColor = if (cashBalance >= 0) StatusPaid else StatusOverdue,
                    icon = Icons.Default.Payments,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Account Switcher Pills
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = selectedAccount == "bank",
                    onClick = { selectedAccount = "bank" },
                    shape = RoundedCornerShape(50),
                    leadingIcon = { Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Bank Account (${bankEntries.size})") },
                    modifier = Modifier.weight(1f).testTag("tab_bank_ledger")
                )
                FilterChip(
                    selected = selectedAccount == "cash",
                    onClick = { selectedAccount = "cash" },
                    shape = RoundedCornerShape(50),
                    leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Cash Book (${cashEntries.size})") },
                    modifier = Modifier.weight(1f).testTag("tab_cash_ledger")
                )
            }
        }

        // Selected Account In / Out Breakdown
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = if (selectedAccount == "bank") "Bank Deposits (In)" else "Cash In",
                    value = GstEngine.formatCurrency(totalIn),
                    accentColor = StatusPaid,
                    icon = Icons.Default.SouthWest,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = if (selectedAccount == "bank") "Bank Withdrawals (Out)" else "Cash Out",
                    value = GstEngine.formatCurrency(totalOut),
                    accentColor = StatusOverdue,
                    icon = Icons.Default.NorthEast,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Button(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_cash_entry_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (selectedAccount == "bank") "Add Manual Bank In / Out Entry" else "Add Manual Cash In / Out Entry")
            }
        }

        if (activeEntries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = if (selectedAccount == "bank") Icons.Default.AccountBalance else Icons.Default.Payments,
                    title = if (selectedAccount == "bank") "No bank transactions yet" else "Cash book is empty",
                    subtitle = if (selectedAccount == "bank") {
                        "Bill payments received via Bank/UPI automatically credit here, and Expenses, Salaries & Purchases paid via Bank automatically deduct here."
                    } else {
                        "Record daily cash inflows and outflows. Cash payments from bills, expenses, and purchases appear here automatically."
                    }
                )
            }
        } else {
            items(activeEntries, key = { it.id }) { entry ->
                val isIn = entry.type == "in"
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(status = if (isIn) "in" else "out")
                                CrmPillBadge(
                                    text = if (entry.account == "bank") "Bank" else "Cash",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    entry.name.ifBlank { entry.category.ifBlank { "Entry" } },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            val displayDate = if (entry.date == "0000-01-01") "Opening" else GstEngine.formatDisplayDate(entry.date)
                            Text(
                                "$displayDate • ${entry.category.ifBlank { entry.source.replaceFirstChar { it.uppercase() } }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (entry.note.isNotBlank()) {
                                Text(entry.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${if (isIn) "+" else "-"}${GstEngine.formatCurrency(entry.amount)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isIn) StatusPaid else StatusOverdue
                            )
                            if (!entry.readOnly) {
                                IconButton(onClick = { viewModel.deleteCashEntry(entry.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete entry", tint = StatusOverdue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var account by remember(selectedAccount) { mutableStateOf(selectedAccount) }
        var type by remember { mutableStateOf("in") }
        var amountText by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(GstEngine.localToday()) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("New Bank / Cash Entry", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = account == "bank",
                            onClick = { account = "bank" },
                            shape = RoundedCornerShape(50),
                            label = { Text("Bank Account") }
                        )
                        FilterChip(
                            selected = account == "cash",
                            onClick = { account = "cash" },
                            shape = RoundedCornerShape(50),
                            label = { Text("Cash in Hand") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == "in",
                            onClick = { type = "in" },
                            shape = RoundedCornerShape(50),
                            label = { Text("Money In (+)") }
                        )
                        FilterChip(
                            selected = type == "out",
                            onClick = { type = "out" },
                            shape = RoundedCornerShape(50),
                            label = { Text("Money Out (-)") }
                        )
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Party / Particulars *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(50),
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        if (amt > 0) {
                            viewModel.saveCashEntry(
                                CashBookEntry(
                                    date = date,
                                    type = type,
                                    amount = amt,
                                    name = name.trim(),
                                    category = category.trim(),
                                    note = note.trim(),
                                    account = account
                                )
                            )
                            showAddDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
