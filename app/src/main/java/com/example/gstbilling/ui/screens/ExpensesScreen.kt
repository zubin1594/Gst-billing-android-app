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
import com.example.gstbilling.domain.ExpenseRecord
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid

@Composable
fun ExpensesScreen(viewModel: BillingViewModel) {
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ExpenseRecord?>(null) }

    val totalAmt = remember(expenses) { expenses.sumOf { it.amount } }
    val totalGst = remember(expenses) { expenses.sumOf { it.gstAmount } }

    val filtered = remember(expenses, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) expenses
        else expenses.filter {
            it.description.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.vendorName.lowercase().contains(q)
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
                    label = "Total Expenses",
                    value = GstEngine.formatCurrency(totalAmt),
                    subtitle = "${expenses.size} entries",
                    accentColor = StatusOverdue,
                    icon = Icons.Default.AccountBalanceWallet,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "GST Paid (ITC)",
                    value = GstEngine.formatCurrency(totalGst),
                    accentColor = StatusPaid,
                    icon = Icons.Default.Receipt,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchBarField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search expense, category, vendor...",
                    modifier = Modifier.weight(1f),
                    tag = "expenses_search"
                )
                FilledIconButton(
                    onClick = { editing = ExpenseRecord(date = GstEngine.localToday()) },
                    modifier = Modifier.size(52.dp).testTag("add_expense_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Expense")
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = "No expenses tracked yet",
                    subtitle = "Log office rent, utilities, software, travel, and vendor bills for Profit & Loss and GSTR-3B ITC.",
                    actionLabel = "Add Expense",
                    onAction = { editing = ExpenseRecord(date = GstEngine.localToday()) }
                )
            }
        } else {
            items(filtered, key = { it.id }) { exp ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.description.ifBlank { exp.category }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${exp.category} • ${GstEngine.formatDisplayDate(exp.date)} • ${exp.paymentMode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (exp.vendorName.isNotBlank()) {
                                    Text("Vendor: ${exp.vendorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(GstEngine.formatCurrency(exp.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusPill(status = exp.paymentStatus)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (exp.gstAmount > 0) "GST: ${GstEngine.formatCurrency(exp.gstAmount)} (${if (exp.interstate) "IGST" else "CGST+SGST"})" else "No GST",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                IconButton(onClick = { editing = exp }) { Icon(Icons.Default.Edit, contentDescription = "Edit expense") }
                                IconButton(onClick = { viewModel.deleteExpense(exp.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete expense", tint = StatusOverdue) }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { rec ->
        ExpenseFormDialog(
            initial = rec,
            onDismiss = { editing = null },
            onSave = { viewModel.saveExpense(it); editing = null }
        )
    }
}

@Composable
private fun ExpenseFormDialog(
    initial: ExpenseRecord,
    onDismiss: () -> Unit,
    onSave: (ExpenseRecord) -> Unit
) {
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(initial.category) }
    var date by remember { mutableStateOf(initial.date.ifBlank { GstEngine.localToday() }) }
    var amountText by remember { mutableStateOf(if (initial.amount > 0) initial.amount.toString() else "") }
    var gstText by remember { mutableStateOf(if (initial.gstAmount > 0) initial.gstAmount.toString() else "") }
    var interstate by remember { mutableStateOf(initial.interstate) }
    var vendorName by remember { mutableStateOf(initial.vendorName) }
    var paymentMode by remember { mutableStateOf(initial.paymentMode.ifBlank { "Bank Transfer" }) }
    var paymentStatus by remember { mutableStateOf(initial.paymentStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add Expense" else "Edit Expense") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DropdownSelector(
                    label = "Category",
                    selectedLabel = category,
                    options = GstEngine.EXPENSE_CATEGORIES.map { it.first to it.first },
                    onSelect = { category = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Total Amount *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gstText,
                        onValueChange = { gstText = it },
                        label = { Text("GST Included") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = vendorName, onValueChange = { vendorName = it }, label = { Text("Vendor") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownSelector(
                        label = "Paid Via",
                        selectedLabel = paymentMode,
                        options = GstEngine.PAYMENT_MODES.map { it.second to it.second },
                        onSelect = { paymentMode = it },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownSelector(
                        label = "Status",
                        selectedLabel = paymentStatus.replaceFirstChar { it.uppercase() },
                        options = listOf("paid" to "Paid", "unpaid" to "Unpaid", "partial" to "Partial"),
                        onSelect = { paymentStatus = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                FilterChip(selected = interstate, onClick = { interstate = !interstate }, label = { Text("Inter-state GST (IGST ITC)") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (description.isNotBlank() && amt > 0) {
                        val head = GstEngine.EXPENSE_CATEGORIES.firstOrNull { it.first == category }?.second ?: "business"
                        onSave(
                            initial.copy(
                                date = date,
                                description = description.trim(),
                                category = category,
                                itrHead = head,
                                amount = amt,
                                gstAmount = gstText.toDoubleOrNull() ?: 0.0,
                                interstate = interstate,
                                vendorName = vendorName.trim(),
                                paymentMode = paymentMode,
                                paymentStatus = paymentStatus,
                                paidAmount = if (paymentStatus == "paid") amt else 0.0
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_expense_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
