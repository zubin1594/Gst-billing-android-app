package com.example.gstbilling.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.DropdownSelector
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.components.StatKpiCard
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.ui.theme.StatusUnpaid
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun ReportsScreen(viewModel: BillingViewModel) {
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()

    val fyOptions = remember { GstEngine.getFyOptions(4) }
    var selectedFy by remember { mutableStateOf(fyOptions.first().value) }
    val activeFy = fyOptions.firstOrNull { it.value == selectedFy } ?: fyOptions.first()

    val scopedBills = remember(bills, activeFy) {
        bills.filter { it.invoiceDate >= activeFy.from && it.invoiceDate <= activeFy.to }
    }
    val scopedPurchases = remember(purchases, activeFy) {
        purchases.filter { it.date >= activeFy.from && it.date <= activeFy.to }
    }
    val scopedExpenses = remember(expenses, activeFy) {
        expenses.filter { it.date >= activeFy.from && it.date <= activeFy.to }
    }

    // Profit & Loss (Excl. GST)
    val salesExclGst = remember(scopedBills) {
        GstEngine.r2(scopedBills.sumOf { GstEngine.salesSign(it) * (it.totals.total - it.totals.totalTaxAmount - it.totals.tcsAmount) })
    }
    val purchaseCost = remember(scopedPurchases) {
        GstEngine.r2(scopedPurchases.sumOf { it.taxableAmount })
    }
    val expenseCost = remember(scopedExpenses) {
        GstEngine.r2(scopedExpenses.sumOf { (it.amount - it.gstAmount).coerceAtLeast(0.0) })
    }
    val netProfit = GstEngine.r2(salesExclGst - purchaseCost - expenseCost)

    // Aging Buckets
    val aging = remember(bills) {
        val today = LocalDate.now()
        var b0_30 = 0.0; var b31_60 = 0.0; var b61_90 = 0.0; var b90Plus = 0.0
        for (b in bills) {
            if (GstEngine.salesSign(b) <= 0 || b.status == "paid") continue
            val due = (GstEngine.amountDue(b) - b.paidAmount).coerceAtLeast(0.0)
            if (due <= 0.01) continue
            val refDate = GstEngine.parseDateOrNull(b.dueDate.ifBlank { b.invoiceDate }) ?: today
            val days = ChronoUnit.DAYS.between(refDate, today).coerceAtLeast(0)
            when {
                days <= 30 -> b0_30 += due
                days <= 60 -> b31_60 += due
                days <= 90 -> b61_90 += due
                else -> b90Plus += due
            }
        }
        listOf(
            "0 – 30 days" to GstEngine.r2(b0_30),
            "31 – 60 days" to GstEngine.r2(b31_60),
            "61 – 90 days" to GstEngine.r2(b61_90),
            "90+ days" to GstEngine.r2(b90Plus)
        )
    }

    // Top Clients
    val topClients = remember(scopedBills) {
        scopedBills
            .filter { GstEngine.salesSign(it) != 0 }
            .groupBy { it.clientName.ifBlank { "Walk-in" } }
            .map { (name, list) -> name to GstEngine.r2(list.sumOf { GstEngine.salesSign(it) * it.totals.total }) }
            .sortedByDescending { it.second }
            .take(6)
    }

    // TDS & TCS Totals
    val totalTds = remember(scopedBills) { GstEngine.r2(scopedBills.sumOf { it.totals.tdsAmount }) }
    val totalTcs = remember(scopedBills) { GstEngine.r2(scopedBills.sumOf { it.totals.tcsAmount }) }
    val stockValuation = remember(products) {
        GstEngine.r2(products.filter { it.kind != "service" && it.stock != null }.sumOf { (it.stock ?: 0.0) * (if (it.purchasePrice > 0) it.purchasePrice else it.sellingPrice) })
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DropdownSelector(
                label = "Financial Year",
                selectedLabel = activeFy.label,
                options = fyOptions.map { it.value to it.label },
                onSelect = { selectedFy = it }
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "Net Revenue (Excl. GST)",
                    value = GstEngine.formatCurrency(salesExclGst),
                    icon = Icons.Default.TrendingUp,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = if (netProfit >= 0) "Net Profit" else "Net Loss",
                    value = GstEngine.formatCurrency(netProfit),
                    accentColor = if (netProfit >= 0) StatusPaid else StatusOverdue,
                    icon = Icons.Default.AccountBalance,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionCard(title = "Profit & Loss Statement (${activeFy.label})") {
                ReportRow("Sales Revenue (Excl. GST)", GstEngine.formatCurrency(salesExclGst))
                ReportRow("Less: Purchase Costs", "-${GstEngine.formatCurrency(purchaseCost)}")
                ReportRow("Less: Operating Expenses", "-${GstEngine.formatCurrency(expenseCost)}")
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Net Profit / (Loss)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        GstEngine.formatCurrency(netProfit),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (netProfit >= 0) StatusPaid else StatusOverdue
                    )
                }
            }
        }

        item {
            SectionCard(title = "Receivables Aging Analysis") {
                aging.forEach { (bucket, amount) ->
                    ReportRow(bucket, GstEngine.formatCurrency(amount))
                }
            }
        }

        item {
            SectionCard(title = "Top Clients (${activeFy.label})") {
                if (topClients.isEmpty()) {
                    Text("No sales data for this financial year.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    topClients.forEach { (name, total) ->
                        ReportRow(name, GstEngine.formatCurrency(total))
                    }
                }
            }
        }

        item {
            SectionCard(title = "Stock & TDS / TCS Summary") {
                ReportRow("Inventory Valuation (${products.count { it.kind != "service" }} goods)", GstEngine.formatCurrency(stockValuation))
                ReportRow("TDS Receivable (Form 26Q / 26AS)", GstEngine.formatCurrency(totalTds))
                ReportRow("TCS Collected (Form 27EQ)", GstEngine.formatCurrency(totalTcs))
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
