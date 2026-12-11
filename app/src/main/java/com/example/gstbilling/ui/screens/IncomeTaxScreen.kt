package com.example.gstbilling.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.components.StatKpiCard
import com.example.gstbilling.ui.theme.StatusPaid

@Composable
fun IncomeTaxScreen(viewModel: BillingViewModel) {
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()

    val currentFy = remember { GstEngine.getFyOptions(1).first() }
    val autoTurnover = remember(bills, currentFy) {
        GstEngine.r2(bills.filter { it.invoiceDate >= currentFy.from && it.invoiceDate <= currentFy.to }
            .sumOf { GstEngine.salesSign(it) * (it.totals.total - it.totals.totalTaxAmount - it.totals.tcsAmount) })
    }
    val autoProfit = remember(autoTurnover, purchases, expenses, currentFy) {
        val pur = purchases.filter { it.date >= currentFy.from && it.date <= currentFy.to }.sumOf { it.taxableAmount }
        val exp = expenses.filter { it.date >= currentFy.from && it.date <= currentFy.to && it.itrHead != "notDeductible" }
            .sumOf { (it.amount - it.gstAmount).coerceAtLeast(0.0) }
        GstEngine.r2((autoTurnover - pur - exp).coerceAtLeast(0.0))
    }

    var salaryText by remember { mutableStateOf("") }
    var businessProfitText by remember(autoProfit) { mutableStateOf(if (autoProfit > 0) autoProfit.toString() else "") }
    var otherIncomeText by remember { mutableStateOf("") }
    var ded80CText by remember { mutableStateOf("") }
    var ded80DText by remember { mutableStateOf("") }
    var dedNpsText by remember { mutableStateOf("") }
    var homeLoanText by remember { mutableStateOf("") }

    val comparison = remember(salaryText, businessProfitText, otherIncomeText, ded80CText, ded80DText, dedNpsText, homeLoanText) {
        GstEngine.compareIncomeTaxRegimes(
            grossSalary = salaryText.toDoubleOrNull() ?: 0.0,
            businessProfit = businessProfitText.toDoubleOrNull() ?: 0.0,
            otherIncome = otherIncomeText.toDoubleOrNull() ?: 0.0,
            deduction80C = ded80CText.toDoubleOrNull() ?: 0.0,
            deduction80D = ded80DText.toDoubleOrNull() ?: 0.0,
            deduction80CCD1B = dedNpsText.toDoubleOrNull() ?: 0.0,
            homeLoanInterest = homeLoanText.toDoubleOrNull() ?: 0.0,
            otherDeductions = 0.0
        )
    }

    val bestTax = minOf(comparison.newTotalTax, comparison.oldTotalTax)
    val advanceSchedule = remember(bestTax) { GstEngine.computeAdvanceTaxSchedule(bestTax) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StatKpiCard(
                label = "Recommended Regime (${currentFy.label})",
                value = comparison.recommended,
                subtitle = if (comparison.savings > 0) "Saves ${GstEngine.formatCurrency(comparison.savings)} vs other regime" else "Both regimes have equal tax",
                accentColor = StatusPaid,
                icon = Icons.Default.Calculate,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatKpiCard(
                    label = "New Regime (115BAC)",
                    value = GstEngine.formatCurrency(comparison.newTotalTax),
                    subtitle = "Taxable: ${GstEngine.formatCurrency(comparison.newTaxableIncome)}",
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    label = "Old Regime",
                    value = GstEngine.formatCurrency(comparison.oldTotalTax),
                    subtitle = "Taxable: ${GstEngine.formatCurrency(comparison.oldTaxableIncome)}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionCard(
                title = "Income & Deductions",
                subtitle = "Business profit auto-prefilled from your ${currentFy.label} books."
            ) {
                TaxInputField("Business / Profession Net Profit", businessProfitText) { businessProfitText = it }
                Spacer(Modifier.height(8.dp))
                TaxInputField("Gross Salary (Form 16)", salaryText) { salaryText = it }
                Spacer(Modifier.height(8.dp))
                TaxInputField("Other Income (Interest / Rent)", otherIncomeText) { otherIncomeText = it }
                Spacer(Modifier.height(10.dp))
                Text("Old Regime Deductions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaxInputField("Sec 80C (Max ₹1.5L)", ded80CText, Modifier.weight(1f)) { ded80CText = it }
                    TaxInputField("Sec 80D Health", ded80DText, Modifier.weight(1f)) { ded80DText = it }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaxInputField("NPS 80CCD(1B)", dedNpsText, Modifier.weight(1f)) { dedNpsText = it }
                    TaxInputField("Home Loan Sec 24(b)", homeLoanText, Modifier.weight(1f)) { homeLoanText = it }
                }
            }
        }

        item {
            SectionCard(
                title = "Presumptive Taxation Quick Estimate",
                subtitle = "Based on ${currentFy.label} Turnover: ${GstEngine.formatCurrency(autoTurnover)}"
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("§44AD Business (6% Digital)", style = MaterialTheme.typography.bodyMedium)
                    Text(GstEngine.formatCurrency(GstEngine.r2(autoTurnover * 0.06)), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("§44AD Business (8% Cash)", style = MaterialTheme.typography.bodyMedium)
                    Text(GstEngine.formatCurrency(GstEngine.r2(autoTurnover * 0.08)), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("§44ADA Professionals (50%)", style = MaterialTheme.typography.bodyMedium)
                    Text(GstEngine.formatCurrency(GstEngine.r2(autoTurnover * 0.50)), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            SectionCard(title = "Advance Tax Schedule") {
                if (advanceSchedule.isEmpty()) {
                    Text(
                        "No advance tax required (estimated tax is below ₹10,000).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    advanceSchedule.forEach { inst ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${inst.label} (${inst.dueDate} — ${inst.cumulativePct}%)", style = MaterialTheme.typography.bodyMedium)
                            Text(GstEngine.formatCurrency(inst.installmentAmount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaxInputField(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier
    )
}
