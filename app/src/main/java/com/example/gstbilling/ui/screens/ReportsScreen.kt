package com.example.gstbilling.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.*
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.DropdownSelector
import com.example.gstbilling.ui.components.SearchBarField
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.components.StatKpiCard
import com.example.gstbilling.utils.InvoicePdfGenerator
import com.example.gstbilling.utils.ReportExporter

@Composable
fun ReportsScreen(viewModel: BillingViewModel) {
    val perms by viewModel.currentPermissions.collectAsStateWithLifecycle()
    var activeReport by remember { mutableStateOf<ReportId?>(null) }

    val allowedReports = remember(perms) {
        ReportId.entries.filter { r ->
            val pnlRestricted = !perms.canViewProfitAndLoss && (
                r == ReportId.PROFIT_LOSS ||
                    r == ReportId.PARTY_PROFIT_LOSS ||
                    r == ReportId.ITEM_PROFIT_LOSS ||
                    r == ReportId.BALANCE_SHEET
                )
            val bankRestricted = !perms.canViewCashAndBank && r == ReportId.BANK_STATEMENT
            !pnlRestricted && !bankRestricted
        }
    }

    val currentReport = activeReport
    if (currentReport != null && currentReport in allowedReports) {
        BackHandler { activeReport = null }
        ReportViewerScreen(
            reportId = currentReport,
            viewModel = viewModel,
            onBack = { activeReport = null }
        )
        return
    }

    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ReportCategory?>(null) }

    val filteredReports = remember(search, selectedCategory, allowedReports) {
        val q = search.trim().lowercase()
        allowedReports.filter { r ->
            val matchCat = selectedCategory == null || r.category == selectedCategory
            val matchQ = q.isEmpty() || r.title.lowercase().contains(q) || r.subtitle.lowercase().contains(q) || r.category.label.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    val grouped = remember(filteredReports) { filteredReports.groupBy { it.category } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SearchBarField(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search ${allowedReports.size} reports (GSTR-1, Sales, Stock, TDS...)",
                tag = "reports_search_bar"
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    shape = RoundedCornerShape(50),
                    label = { Text("All (${allowedReports.size})") }
                )
                ReportCategory.entries.forEach { cat ->
                    if (allowedReports.any { it.category == cat }) {
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            shape = RoundedCornerShape(50),
                            label = { Text(cat.label) }
                        )
                    }
                }
            }
        }

        grouped.forEach { (category, reports) ->
            item(key = "cat_${category.name}") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(categoryIcon(category), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${category.label} (${reports.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            items(reports, key = { it.name }) { report ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_item_${report.name.lowercase()}")
                        .clickable { activeReport = report }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(report.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                report.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    "PDF / XLS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open report")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportViewerScreen(
    reportId: ReportId,
    viewModel: BillingViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val receipts by viewModel.receipts.collectAsStateWithLifecycle()
    val cashEntries by viewModel.cashBookEntries.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val stockCfg by viewModel.stockAlertSettings.collectAsStateWithLifecycle()

    val monthOptions = remember { GstEngine.getMonthOptions(24) }
    val quarterOptions = remember { GstEngine.getQuarterOptions() }
    val fyOptions = remember { GstEngine.getFyOptions(4) }

    var dateMode by remember { mutableStateOf("monthly") } // monthly | fy | quarterly | all | custom
    var selectedMonth by remember { mutableStateOf(monthOptions.first().value) }
    var selectedQuarter by remember { mutableStateOf(quarterOptions.first().value) }
    var selectedFy by remember { mutableStateOf(fyOptions.first().value) }
    var customFrom by remember { mutableStateOf(monthOptions.first().from) }
    var customTo by remember { mutableStateOf(GstEngine.localToday()) }
    var selectedParty by remember { mutableStateOf("") }
    var selectedItem by remember { mutableStateOf("") }

    val activeMonth = monthOptions.firstOrNull { it.value == selectedMonth } ?: monthOptions.first()
    val activeQuarter = quarterOptions.firstOrNull { it.value == selectedQuarter } ?: quarterOptions.first()
    val activeFy = fyOptions.firstOrNull { it.value == selectedFy } ?: fyOptions.first()

    val (fromDate, toDate, periodLabel) = when (dateMode) {
        "monthly" -> Triple(activeMonth.from, activeMonth.to, activeMonth.label)
        "quarterly" -> Triple(activeQuarter.from, activeQuarter.to, activeQuarter.label)
        "fy" -> Triple(activeFy.from, activeFy.to, activeFy.label)
        "all" -> Triple("", "", "All Time")
        else -> Triple(customFrom, customTo, "$customFrom to $customTo")
    }

    val partyOptions = remember(clients, bills, purchases) {
        val names = (clients.map { it.name } + bills.map { it.clientName } + purchases.map { it.supplierName })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
        listOf("" to "All Parties") + names.map { it to it }
    }

    val itemOptions = remember(products, bills, purchases) {
        val names = (products.map { it.name } + bills.flatMap { b -> b.items.map { it.name } } + purchases.flatMap { p -> p.items.map { it.name } })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
        listOf("" to "All Items") + names.map { it to it }
    }

    val payload = remember(
        reportId, profile, bills, purchases, expenses, receipts, cashEntries, clients, products, stockCfg,
        fromDate, toDate, periodLabel, selectedParty, selectedItem
    ) {
        ReportEngine.buildReport(
            reportId,
            ReportInput(
                profile = profile,
                bills = bills,
                purchases = purchases,
                expenses = expenses,
                receipts = receipts,
                cashEntries = cashEntries,
                clients = clients,
                products = products,
                stockAlertThreshold = stockCfg.threshold,
                fromDate = fromDate,
                toDate = toDate,
                periodLabel = periodLabel,
                selectedParty = selectedParty,
                selectedItem = selectedItem
            )
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Report Header + Back Button
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("report_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to reports")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(reportId.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${reportId.category.label} • $periodLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Date Filter + Optional Party/Item Filters
        item {
            SectionCard(title = "Date & Report Filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = dateMode == "monthly", onClick = { dateMode = "monthly" }, label = { Text("Monthly") })
                    FilterChip(selected = dateMode == "fy", onClick = { dateMode = "fy" }, label = { Text("FY") })
                    FilterChip(selected = dateMode == "quarterly", onClick = { dateMode = "quarterly" }, label = { Text("Quarter") })
                    FilterChip(selected = dateMode == "all", onClick = { dateMode = "all" }, label = { Text("All Time") })
                    FilterChip(selected = dateMode == "custom", onClick = { dateMode = "custom" }, label = { Text("Custom") })
                }
                Spacer(Modifier.height(8.dp))
                when (dateMode) {
                    "monthly" -> DropdownSelector(
                        label = "Month",
                        selectedLabel = activeMonth.label,
                        options = monthOptions.map { it.value to it.label },
                        onSelect = { selectedMonth = it }
                    )
                    "quarterly" -> DropdownSelector(
                        label = "Quarter",
                        selectedLabel = activeQuarter.label,
                        options = quarterOptions.map { it.value to it.label },
                        onSelect = { selectedQuarter = it }
                    )
                    "fy" -> DropdownSelector(
                        label = "Financial Year",
                        selectedLabel = activeFy.label,
                        options = fyOptions.map { it.value to it.label },
                        onSelect = { selectedFy = it }
                    )
                    "custom" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customFrom,
                            onValueChange = { customFrom = it },
                            label = { Text("From (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customTo,
                            onValueChange = { customTo = it },
                            label = { Text("To (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    else -> {}
                }

                if (reportId.supportsPartyFilter) {
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "Filter Party",
                        selectedLabel = selectedParty.ifBlank { "All Parties" },
                        options = partyOptions,
                        onSelect = { selectedParty = it }
                    )
                }
                if (reportId.supportsItemFilter) {
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "Filter Item",
                        selectedLabel = selectedItem.ifBlank { "All Items" },
                        options = itemOptions,
                        onSelect = { selectedItem = it }
                    )
                }
            }
        }

        // Export Bar: PDF + XLS (+ JSON for GSTR-1)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        runCatching { ReportExporter.exportAndSharePdf(context, profile, payload) }
                            .onFailure { viewModel.notify("PDF error: ${it.message}") }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_report_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PDF")
                }
                FilledTonalButton(
                    onClick = {
                        runCatching { ReportExporter.exportAndShareXls(context, profile, payload) }
                            .onFailure { viewModel.notify("XLS error: ${it.message}") }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_report_xls_button")
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export XLS")
                }
                if (reportId.supportsJsonExport) {
                    OutlinedButton(
                        onClick = {
                            val scoped = bills.filter { ReportEngine.inRange(it.invoiceDate, fromDate, toDate) }
                            val g1 = GstEngine.buildGstr1Summary(scoped)
                            val jsonStr = GstEngine.buildGstr1Json(profile, activeMonth.fp, g1)
                            InvoicePdfGenerator.writeAndShareTextFile(context, "GSTR1_${periodLabel.replace(" ", "_")}.json", jsonStr)
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("JSON")
                    }
                }
            }
        }

        // KPI Summary Cards
        if (payload.summaryMetrics.isNotEmpty()) {
            item {
                val pairs = payload.summaryMetrics.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pairs.forEach { rowMetrics ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            rowMetrics.forEach { (k, v) ->
                                StatKpiCard(label = k, value = v, modifier = Modifier.weight(1f))
                            }
                            if (rowMetrics.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Scrollable Multi-Column Data Preview Table
        item {
            SectionCard(
                title = "Report Data (${payload.rows.size} rows)",
                subtitle = if (payload.extraSheets.isNotEmpty()) "Includes ${payload.extraSheets.size} additional detail sheets in XLS & PDF export." else ""
            ) {
                if (payload.rows.isEmpty()) {
                    Text(
                        "No entries found for $periodLabel. Try switching the date filter to Financial Year or All Time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val colWidth = if (payload.columns.size <= 3) 115.dp else 104.dp
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        // Header row
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                        ) {
                            payload.columns.forEach { col ->
                                Text(
                                    text = col,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(colWidth).padding(horizontal = 4.dp)
                                )
                            }
                        }

                        // Data rows (cap preview at 120 rows for smooth scrolling; full rows always exported in PDF/XLS)
                        payload.rows.take(120).forEachIndexed { idx, r ->
                            Row(
                                modifier = Modifier
                                    .background(
                                        if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .padding(vertical = 7.dp, horizontal = 6.dp)
                            ) {
                                payload.columns.indices.forEach { c ->
                                    Text(
                                        text = r.getOrElse(c) { "" },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(colWidth).padding(horizontal = 4.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        if (payload.rows.size > 120) {
                            Text(
                                "Showing first 120 of ${payload.rows.size} rows. Export PDF or XLS for all rows.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp)
                            )
                        }

                        // Totals footer row
                        payload.footerRow?.let { footer ->
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                                    .padding(vertical = 9.dp, horizontal = 6.dp)
                            ) {
                                payload.columns.indices.forEach { c ->
                                    Text(
                                        text = footer.getOrElse(c) { "" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(colWidth).padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun categoryIcon(cat: ReportCategory): ImageVector = when (cat) {
    ReportCategory.TRANSACTIONS -> Icons.Default.ReceiptLong
    ReportCategory.PARTY -> Icons.Default.People
    ReportCategory.STOCK -> Icons.Default.Inventory2
    ReportCategory.STATUS -> Icons.Default.AccountBalance
    ReportCategory.TAXES -> Icons.Default.Gavel
}
