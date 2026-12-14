package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val bankBalance by viewModel.bankBalance.collectAsStateWithLifecycle()
    val perms by viewModel.currentPermissions.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var filterChip by remember { mutableStateOf("all") } // all, salary, bank, cash
    var editing by remember { mutableStateOf<ExpenseRecord?>(null) }

    val totalAmt = remember(expenses) { expenses.sumOf { it.amount } }
    val bankDeducted = remember(expenses) {
        GstEngine.r2(
            expenses.filter { GstEngine.isBankMode(it.paymentMode) && it.paymentStatus != "unpaid" }
                .sumOf { if (it.paymentStatus == "partial" && it.paidAmount > 0) it.paidAmount else it.amount }
        )
    }

    val filtered = remember(expenses, search, filterChip) {
        val q = search.trim().lowercase()
        expenses.filter { e ->
            val matchFilter = when (filterChip) {
                "salary" -> e.category.contains("Salary", ignoreCase = true) || e.category.contains("Wages", ignoreCase = true)
                "bank" -> GstEngine.isBankMode(e.paymentMode)
                "cash" -> GstEngine.isCashMode(e.paymentMode)
                else -> true
            }
            val matchQ = q.isEmpty() ||
                e.description.lowercase().contains(q) ||
                e.category.lowercase().contains(q) ||
                e.vendorName.lowercase().contains(q)
            matchFilter && matchQ
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
            ) {
                StatKpiCard(
                    label = "Total Expenses",
                    value = GstEngine.formatCurrency(totalAmt),
                    subtitle = "${expenses.size} entries",
                    accentColor = StatusOverdue,
                    icon = Icons.Default.AccountBalanceWallet,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                StatKpiCard(
                    label = if (perms.canViewCashAndBank) "Live Bank Balance" else "Bank Expenses",
                    value = GstEngine.formatCurrency(if (perms.canViewCashAndBank) bankBalance else bankDeducted),
                    subtitle = "Bank spent: ${GstEngine.formatCurrency(bankDeducted)}",
                    accentColor = if (bankBalance >= 0) StatusPaid else StatusOverdue,
                    icon = Icons.Default.AccountBalance,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchBarField(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search expense, salary, category, vendor...",
                        modifier = Modifier.weight(1f),
                        tag = "expenses_search"
                    )
                    FilledIconButton(
                        onClick = { editing = ExpenseRecord(date = GstEngine.localToday(), paymentMode = "Bank Transfer") },
                        modifier = Modifier.size(52.dp).testTag("add_expense_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Expense")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("all" to "All", "salary" to "Salary & Wages", "bank" to "Paid via Bank", "cash" to "Paid via Cash").forEach { (k, label) ->
                        CrmSegmentedPill(
                            selected = filterChip == k,
                            label = label,
                            onClick = { filterChip = k }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = "No expenses tracked yet",
                    subtitle = "Log salaries, office rent, utilities, and other expenses via Cash or Bank. Bank expenses automatically deduct from Bank Balance.",
                    actionLabel = "Add Expense / Salary",
                    onAction = { editing = ExpenseRecord(date = GstEngine.localToday(), paymentMode = "Bank Transfer") }
                )
            }
        } else {
            items(filtered, key = { it.id }) { exp ->
                val isBank = GstEngine.isBankMode(exp.paymentMode)
                NeumorphicCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.description.ifBlank { exp.category }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${exp.category} • ${GstEngine.formatDisplayDate(exp.date)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CrmPillBadge(
                                        text = if (isBank) "Bank (${exp.paymentMode})" else "Cash",
                                        icon = if (isBank) Icons.Default.AccountBalance else Icons.Default.Payments,
                                        containerColor = if (isBank) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = if (isBank) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (exp.vendorName.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text("Vendor / Staff: ${exp.vendorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(GstEngine.formatCurrency(exp.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (exp.paymentStatus == "partial" && exp.paidAmount > 0) {
                                    Text("Paid: ${GstEngine.formatCurrency(exp.paidAmount)}", style = MaterialTheme.typography.labelSmall, color = StatusPaid)
                                }
                                Spacer(Modifier.height(4.dp))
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

    val initialIsCash = GstEngine.isCashMode(initial.paymentMode)
    var payAccount by remember { mutableStateOf(if (initialIsCash) "cash" else "bank") }
    var paymentMode by remember { mutableStateOf(initial.paymentMode.ifBlank { "Bank Transfer" }) }
    var paymentStatus by remember { mutableStateOf(initial.paymentStatus) }
    var paidAmountText by remember { mutableStateOf(if (initial.paidAmount > 0) initial.paidAmount.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (initial.id.isBlank()) "Add Expense / Salary" else "Edit Expense", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (e.g. Staff Salary, Rent) *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownSelector(
                    label = "Category (Salary, Rent, Other)",
                    selectedLabel = category,
                    options = GstEngine.EXPENSE_CATEGORIES.map { it.first to it.first },
                    onSelect = { category = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gstText,
                        onValueChange = { gstText = it },
                        label = { Text("GST (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = vendorName, onValueChange = { vendorName = it }, label = { Text("Vendor / Staff") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                }

                Text("Paid From Account", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrmSegmentedPill(
                        selected = payAccount == "bank",
                        label = "Bank Account",
                        icon = Icons.Default.AccountBalance,
                        onClick = {
                            payAccount = "bank"
                            if (GstEngine.isCashMode(paymentMode)) paymentMode = "Bank Transfer"
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "expense_account_bank"
                    )
                    CrmSegmentedPill(
                        selected = payAccount == "cash",
                        label = "Cash",
                        icon = Icons.Default.Payments,
                        onClick = {
                            payAccount = "cash"
                            paymentMode = "Cash"
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "expense_account_cash"
                    )
                }

                if (payAccount == "bank") {
                    DropdownSelector(
                        label = "Bank Payment Mode",
                        selectedLabel = paymentMode,
                        options = GstEngine.PAYMENT_MODES.filter { it.first != "cash" }.map { it.second to it.second },
                        onSelect = { paymentMode = it }
                    )
                }

                DropdownSelector(
                    label = "Payment Status",
                    selectedLabel = paymentStatus.replaceFirstChar { it.uppercase() },
                    options = listOf("paid" to "Paid (Full)", "partial" to "Partially Paid", "unpaid" to "Unpaid"),
                    onSelect = { paymentStatus = it }
                )

                if (paymentStatus == "partial") {
                    OutlinedTextField(
                        value = paidAmountText,
                        onValueChange = { paidAmountText = it },
                        label = { Text("Amount Paid Now (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (paymentStatus != "unpaid") {
                    Text(
                        text = if (payAccount == "bank") {
                            "✓ Automatically deducts from Bank Balance."
                        } else {
                            "✓ Automatically deducts from Cash in Hand."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPaid
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { interstate = !interstate }
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = interstate,
                        onCheckedChange = { interstate = it },
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Inter-state GST (IGST ITC)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(50),
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (description.isNotBlank() && amt > 0) {
                        val head = GstEngine.EXPENSE_CATEGORIES.firstOrNull { it.first == category }?.second ?: "business"
                        val finalMode = if (payAccount == "cash") "Cash" else paymentMode.ifBlank { "Bank Transfer" }
                        val finalPaid = when (paymentStatus) {
                            "paid" -> amt
                            "partial" -> (paidAmountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, amt)
                            else -> 0.0
                        }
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
                                paymentMode = finalMode,
                                paymentStatus = paymentStatus,
                                paidAmount = finalPaid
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
