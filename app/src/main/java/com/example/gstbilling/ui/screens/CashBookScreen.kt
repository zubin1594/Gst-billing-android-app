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
import com.example.gstbilling.ui.components.EmptyStateCard
import com.example.gstbilling.ui.components.StatKpiCard
import com.example.gstbilling.ui.components.StatusPill
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid

@Composable
fun CashBookScreen(viewModel: BillingViewModel) {
    val entries by viewModel.cashBookEntries.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    val totalIn = remember(entries) { entries.filter { it.type == "in" }.sumOf { it.amount } }
    val totalOut = remember(entries) { entries.filter { it.type == "out" }.sumOf { it.amount } }
    val balance = GstEngine.r2(totalIn - totalOut)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StatKpiCard(
                label = "Cash in Hand Balance",
                value = GstEngine.formatCurrency(balance),
                subtitle = "Includes manual cash entries & cash invoice/expense payments",
                accentColor = if (balance >= 0) StatusPaid else StatusOverdue,
                icon = Icons.Default.AccountBalance,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Cash In",
                    value = GstEngine.formatCurrency(totalIn),
                    accentColor = StatusPaid,
                    icon = Icons.Default.SouthWest,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Cash Out",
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
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_cash_entry_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add Cash In / Out Entry")
            }
        }

        if (entries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Payments,
                    title = "Cash book is empty",
                    subtitle = "Record daily cash inflows and outflows. Cash payments from invoices and expenses appear here automatically."
                )
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                val isIn = entry.type == "in"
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(status = if (isIn) "in" else "out")
                                Text(entry.name.ifBlank { entry.category.ifBlank { "Cash Entry" } }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${GstEngine.formatDisplayDate(entry.date)} • ${entry.category.ifBlank { entry.source.replaceFirstChar { it.uppercase() } }}",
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
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete cash entry", tint = StatusOverdue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var type by remember { mutableStateOf("in") }
        var amountText by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(GstEngine.localToday()) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Cash Book Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "in", onClick = { type = "in" }, label = { Text("Money In") })
                        FilterChip(selected = type == "out", onClick = { type = "out" }, label = { Text("Money Out") })
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Party / Particulars *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        viewModel.saveCashEntry(
                            CashBookEntry(date = date, type = type, amount = amt, name = name.trim(), category = category.trim(), note = note.trim())
                        )
                        showAddDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
