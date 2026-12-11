package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.*
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.DropdownSelector
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.InvoicePdfGenerator
import com.example.gstbilling.utils.LogoUtils
import java.util.UUID

@Composable
fun InvoiceEditorScreen(
    viewModel: BillingViewModel,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val initialBill by viewModel.editingBill.collectAsStateWithLifecycle()

    var bill by remember(initialBill?.id, initialBill?.invoiceNumber) {
        mutableStateOf(
            initialBill ?: BillDocument(
                profileId = profile.id,
                invoiceDate = GstEngine.localToday(),
                items = listOf(InvoiceLineItem(id = "line_1")),
                terms = profile.termsDefault
            )
        )
    }

    var showProductPickerForLine by remember { mutableStateOf<Int?>(null) }
    var showClientPicker by remember { mutableStateOf(false) }

    // Live reactive GST Totals computation
    val liveTotals = remember(bill.items, profile, bill.clientState, bill.clientGstin, bill.clientCountry, bill.clientIsSez, bill.orderDetails.placeOfSupply, bill.options) {
        GstEngine.computeInvoiceTotals(
            items = bill.items,
            profile = profile,
            clientState = bill.clientState,
            clientGstin = bill.clientGstin,
            clientCountry = bill.clientCountry,
            clientIsSez = bill.clientIsSez,
            placeOfSupply = bill.orderDetails.placeOfSupply,
            options = bill.options
        )
    }

    val currentType = InvoiceType.fromKey(bill.invoiceType)
    val isExportInvoice = currentType == InvoiceType.EXPORT_INVOICE ||
        (bill.clientCountry.isNotBlank() && !bill.clientCountry.equals("India", ignoreCase = true))
    val currency = bill.options.currency.ifBlank { "INR" }
    val logoBitmap = remember(profile.logoBase64) { LogoUtils.decodeBase64ToBitmap(profile.logoBase64) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Business Brand Header Preview (shows Logo if configured in Settings)
        if (logoBitmap != null || profile.businessName.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap.asImageBitmap(),
                                contentDescription = "Business Logo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                profile.businessName.ifBlank { "Your Business" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val meta = listOf(profile.gstin, profile.state).filter { it.isNotBlank() }.joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        AssistChip(onClick = {}, label = { Text(currentType.documentTitle) })
                    }
                }
            }
        }

        // Document Type & Numbering
        item {
            SectionCard(title = "Document Details") {
                DropdownSelector(
                    label = "Document Type",
                    selectedLabel = currentType.label,
                    options = InvoiceType.entries.map { it to it.label },
                    onSelect = { selected ->
                        val switchingToExport = selected == InvoiceType.EXPORT_INVOICE
                        bill = bill.copy(
                            invoiceType = selected.key,
                            clientCountry = if (switchingToExport && bill.clientCountry.equals("India", ignoreCase = true)) "United States" else bill.clientCountry,
                            options = bill.options.copy(
                                showGst = selected.defaultShowGst,
                                isLut = if (switchingToExport) true else bill.options.isLut,
                                lutArn = if (switchingToExport && bill.options.lutArn.isBlank()) profile.lutArn else bill.options.lutArn,
                                currency = if (switchingToExport && bill.options.currency == "INR") "USD" else bill.options.currency,
                                exchangeRate = if (switchingToExport && bill.options.exchangeRate <= 1.0) 84.0 else bill.options.exchangeRate
                            ),
                            orderDetails = if (switchingToExport) {
                                bill.orderDetails.copy(
                                    exportType = bill.orderDetails.exportType.ifBlank { "WOPAY" },
                                    iecCode = bill.orderDetails.iecCode.ifBlank { profile.iecCode },
                                    adCode = bill.orderDetails.adCode.ifBlank { profile.adCode },
                                    swiftCode = bill.orderDetails.swiftCode.ifBlank { profile.swiftCode }
                                )
                            } else bill.orderDetails
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = bill.invoiceNumber,
                        onValueChange = { bill = bill.copy(invoiceNumber = it) },
                        label = { Text("Invoice No *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("invoice_number_input")
                    )
                    DropdownSelector(
                        label = "Currency",
                        selectedLabel = currency,
                        options = GstEngine.CURRENCIES.keys.map { it to it },
                        onSelect = { cur ->
                            val defaultFx = if (cur == "INR") 1.0 else if (bill.options.exchangeRate <= 1.0) 84.0 else bill.options.exchangeRate
                            bill = bill.copy(options = bill.options.copy(currency = cur, exchangeRate = defaultFx))
                        },
                        modifier = Modifier.width(120.dp)
                    )
                }
                if (currency != "INR") {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = if (bill.options.exchangeRate == 0.0) "" else trimDouble(bill.options.exchangeRate),
                        onValueChange = { v ->
                            bill = bill.copy(options = bill.options.copy(exchangeRate = v.toDoubleOrNull() ?: 1.0))
                        },
                        label = { Text("Exchange Rate (1 $currency = ₹ INR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = bill.invoiceDate,
                        onValueChange = { bill = bill.copy(invoiceDate = it) },
                        label = { Text("Invoice Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bill.dueDate,
                        onValueChange = { bill = bill.copy(dueDate = it, orderDetails = bill.orderDetails.copy(dueDate = it)) },
                        label = { Text("Due Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Client / Bill To Section
        item {
            SectionCard(
                title = "Bill To (Client)",
                trailing = {
                    if (clients.isNotEmpty()) {
                        TextButton(onClick = { showClientPicker = true }) {
                            Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick Client")
                        }
                    }
                }
            ) {
                OutlinedTextField(
                    value = bill.clientName,
                    onValueChange = { bill = bill.copy(clientName = it) },
                    label = { Text("Client Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_client_name")
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = bill.clientGstin,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().take(15)
                            val decoded = GstEngine.decodeGstin(clean)
                            bill = bill.copy(
                                clientGstin = clean,
                                clientState = if (decoded.stateName.isNotEmpty()) decoded.stateName else bill.clientState,
                                orderDetails = if (decoded.stateName.isNotEmpty()) bill.orderDetails.copy(placeOfSupply = decoded.stateName) else bill.orderDetails
                            )
                        },
                        label = { Text("Client GSTIN") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bill.clientPhone,
                        onValueChange = { bill = bill.copy(clientPhone = it) },
                        label = { Text("Phone") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropdownSelector(
                        label = "Place of Supply / State",
                        selectedLabel = bill.orderDetails.placeOfSupply.ifBlank { bill.clientState.ifBlank { "Select State" } },
                        options = GstEngine.INDIAN_STATES.map { it to it },
                        onSelect = { st ->
                            bill = bill.copy(
                                clientState = st,
                                orderDetails = bill.orderDetails.copy(placeOfSupply = st)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = bill.clientAddress,
                    onValueChange = { bill = bill.copy(clientAddress = it) },
                    label = { Text("Billing / Consignee Address") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Export & Shipping Details (shown for Export Invoices or Foreign Buyers)
        if (isExportInvoice) {
            item {
                val od = bill.orderDetails
                SectionCard(
                    title = "Export & Customs Details",
                    subtitle = "All fields appear on your Export Invoice PDF and GSTR-1 Table 6A export JSON."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = bill.options.isLut || od.exportType == "WOPAY",
                            onClick = {
                                bill = bill.copy(
                                    options = bill.options.copy(isLut = true),
                                    orderDetails = od.copy(exportType = "WOPAY")
                                )
                            },
                            label = { Text("LUT / Bond (0% IGST)") }
                        )
                        FilterChip(
                            selected = !bill.options.isLut && od.exportType == "WPAY",
                            onClick = {
                                bill = bill.copy(
                                    options = bill.options.copy(isLut = false),
                                    orderDetails = od.copy(exportType = "WPAY")
                                )
                            },
                            label = { Text("With IGST (WPAY)") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownSelector(
                            label = "Destination Country",
                            selectedLabel = od.countryOfDestination.ifBlank { bill.clientCountry.ifBlank { "Select Country" } },
                            options = GstEngine.EXPORT_COUNTRIES.map { it to it },
                            onSelect = { c ->
                                bill = bill.copy(
                                    clientCountry = c,
                                    orderDetails = od.copy(countryOfDestination = c)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        DropdownSelector(
                            label = "Incoterms",
                            selectedLabel = od.incoterms.ifBlank { "FOB" },
                            options = GstEngine.INCOTERMS.map { it to it },
                            onSelect = { bill = bill.copy(orderDetails = od.copy(incoterms = it)) },
                            modifier = Modifier.width(120.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bill.options.lutArn,
                            onValueChange = { bill = bill.copy(options = bill.options.copy(lutArn = it.uppercase())) },
                            label = { Text("LUT / Bond ARN") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.portCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(portCode = it.uppercase().take(6))) },
                            label = { Text("Port Code (6 char)") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.shippingBillNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(shippingBillNo = it.uppercase())) },
                            label = { Text("Shipping Bill No") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.shippingBillDate,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(shippingBillDate = it)) },
                            label = { Text("SB Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.portOfLoading,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(portOfLoading = it)) },
                            label = { Text("Port of Loading") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.portOfDischarge,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(portOfDischarge = it)) },
                            label = { Text("Port of Discharge") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.vesselFlightNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(vesselFlightNo = it)) },
                            label = { Text("Vessel / Flight No") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.blAwbNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(blAwbNo = it)) },
                            label = { Text("B/L or AWB No") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.containerNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(containerNo = it.uppercase())) },
                            label = { Text("Container No") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.totalPackages,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(totalPackages = it)) },
                            label = { Text("Packages") },
                            singleLine = true,
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.grossWeight,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(grossWeight = it)) },
                            label = { Text("Gross Wt") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.netWeight,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(netWeight = it)) },
                            label = { Text("Net Wt") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.iecCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(iecCode = it.uppercase())) },
                            label = { Text("IEC Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.adCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(adCode = it.uppercase())) },
                            label = { Text("AD Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.swiftCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(swiftCode = it.uppercase())) },
                            label = { Text("SWIFT") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = od.shippingMarks,
                        onValueChange = { bill = bill.copy(orderDetails = od.copy(shippingMarks = it)) },
                        label = { Text("Shipping Marks / Packing Details") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Line Items Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Line Items (${bill.items.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FilledTonalButton(
                    onClick = {
                        val nextItem = InvoiceLineItem(
                            id = "line_${UUID.randomUUID().toString().take(6)}",
                            taxPercent = if (bill.options.showGst) 18.0 else 0.0
                        )
                        bill = bill.copy(items = bill.items + nextItem)
                    },
                    modifier = Modifier.testTag("add_line_item_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Item")
                }
            }
        }

        // Line Items List
        itemsIndexed(bill.items, key = { _, it -> it.id.ifBlank { it.hashCode().toString() } }) { index, item ->
            val comp = liveTotals.lines.getOrNull(index)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Item #${index + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Row {
                            if (products.isNotEmpty()) {
                                TextButton(onClick = { showProductPickerForLine = index }) {
                                    Text("From Products")
                                }
                            }
                            if (bill.items.size > 1) {
                                IconButton(onClick = {
                                    bill = bill.copy(items = bill.items.filterIndexed { i, _ -> i != index })
                                }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove item", tint = StatusOverdue)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = item.name,
                        onValueChange = { v -> updateLine(bill, index, item.copy(name = v)) { bill = it } },
                        label = { Text("Item / Service Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = item.hsn,
                            onValueChange = { v -> updateLine(bill, index, item.copy(hsn = v)) { bill = it } },
                            label = { Text("HSN/SAC") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = if (item.quantity == 0.0) "" else trimDouble(item.quantity),
                            onValueChange = { v -> updateLine(bill, index, item.copy(quantity = v.toDoubleOrNull() ?: 0.0)) { bill = it } },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        DropdownSelector(
                            label = "Unit",
                            selectedLabel = item.unit,
                            options = GstEngine.DEFAULT_UNITS.map { it to it },
                            onSelect = { u -> updateLine(bill, index, item.copy(unit = u)) { bill = it } },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = if (item.rate == 0.0) "" else trimDouble(item.rate),
                            onValueChange = { v -> updateLine(bill, index, item.copy(rate = v.toDoubleOrNull() ?: 0.0)) { bill = it } },
                            label = { Text("Rate ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = if (item.discount == 0.0) "" else trimDouble(item.discount),
                            onValueChange = { v -> updateLine(bill, index, item.copy(discount = v.toDoubleOrNull() ?: 0.0)) { bill = it } },
                            label = { Text(if (item.discountType == "percent") "Disc %" else "Disc") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                        FilterChip(
                            selected = item.discountType == "percent",
                            onClick = {
                                val nextType = if (item.discountType == "percent") "fixed" else "percent"
                                updateLine(bill, index, item.copy(discountType = nextType)) { bill = it }
                            },
                            label = { Text(if (item.discountType == "percent") "%" else "₹") },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }

                    if (bill.options.showGst) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("GST:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(0.0, 5.0, 12.0, 18.0, 28.0, 40.0).forEach { rate ->
                                FilterChip(
                                    selected = item.taxPercent == rate,
                                    onClick = { updateLine(bill, index, item.copy(taxPercent = rate)) { bill = it } },
                                    label = { Text("${rate.toInt()}%") }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = item.batchNo,
                            onValueChange = { v -> updateLine(bill, index, item.copy(batchNo = v)) { bill = it } },
                            label = { Text("Batch No (opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = item.serialNo,
                            onValueChange = { v -> updateLine(bill, index, item.copy(serialNo = v)) { bill = it } },
                            label = { Text("Serial No (opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Taxable: ${GstEngine.formatCurrency(comp?.taxable ?: 0.0, currency)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Line Total: ${GstEngine.formatCurrency((comp?.taxable ?: 0.0) + (comp?.tax ?: 0.0) + (comp?.cess ?: 0.0), currency)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // GST & Tax Options
        item {
            SectionCard(title = "GST, Discount & Compliance Options") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = bill.options.showGst,
                        onClick = { bill = bill.copy(options = bill.options.copy(showGst = !bill.options.showGst)) },
                        label = { Text("Charge GST") }
                    )
                    FilterChip(
                        selected = bill.options.taxInclusive,
                        onClick = { bill = bill.copy(options = bill.options.copy(taxInclusive = !bill.options.taxInclusive)) },
                        label = { Text("Prices Include GST") }
                    )
                    FilterChip(
                        selected = bill.options.reverseCharge,
                        onClick = { bill = bill.copy(options = bill.options.copy(reverseCharge = !bill.options.reverseCharge)) },
                        label = { Text("Reverse Charge (RCM)") }
                    )
                    FilterChip(
                        selected = bill.options.isLut,
                        onClick = { bill = bill.copy(options = bill.options.copy(isLut = !bill.options.isLut)) },
                        label = { Text("Export LUT (0%)") }
                    )
                    FilterChip(
                        selected = bill.options.showRoundOff,
                        onClick = { bill = bill.copy(options = bill.options.copy(showRoundOff = !bill.options.showRoundOff)) },
                        label = { Text("Round Off") }
                    )
                    FilterChip(
                        selected = bill.options.showTds,
                        onClick = { bill = bill.copy(options = bill.options.copy(showTds = !bill.options.showTds)) },
                        label = { Text("TDS") }
                    )
                    FilterChip(
                        selected = bill.options.showTcs,
                        onClick = { bill = bill.copy(options = bill.options.copy(showTcs = !bill.options.showTcs)) },
                        label = { Text("TCS") }
                    )
                }

                if (bill.options.showTds) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bill.options.tdsSection,
                            onValueChange = { bill = bill.copy(options = bill.options.copy(tdsSection = it)) },
                            label = { Text("TDS Section") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = trimDouble(bill.options.tdsRate),
                            onValueChange = { bill = bill.copy(options = bill.options.copy(tdsRate = it.toDoubleOrNull() ?: 0.0)) },
                            label = { Text("TDS %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = if (bill.options.invoiceDiscountValue == 0.0) "" else trimDouble(bill.options.invoiceDiscountValue),
                        onValueChange = { bill = bill.copy(options = bill.options.copy(invoiceDiscountValue = it.toDoubleOrNull() ?: 0.0)) },
                        label = { Text("Whole-Bill Discount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = bill.options.invoiceDiscountBeforeGst,
                        onClick = { bill = bill.copy(options = bill.options.copy(invoiceDiscountBeforeGst = !bill.options.invoiceDiscountBeforeGst)) },
                        label = { Text(if (bill.options.invoiceDiscountBeforeGst) "Before GST" else "After GST") }
                    )
                }
            }
        }

        // Live Totals Breakdown Card
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tax Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                !bill.options.showGst -> "No GST"
                                liveTotals.lutZeroRated -> "Zero-Rated LUT"
                                liveTotals.isInterstate -> "Inter-State (IGST)"
                                liveTotals.isIntraUt -> "Intra-UT (CGST + UTGST)"
                                else -> "Intra-State (CGST + SGST)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    HorizontalDivider()
                    SummaryLine("Subtotal", GstEngine.formatCurrency(liveTotals.subtotal, currency))
                    if (liveTotals.totalDiscount > 0) SummaryLine("Discount", "-${GstEngine.formatCurrency(liveTotals.totalDiscount, currency)}")
                    SummaryLine("Taxable Value", GstEngine.formatCurrency(liveTotals.taxableAmount, currency))
                    if (liveTotals.cgst > 0) SummaryLine("CGST", GstEngine.formatCurrency(liveTotals.cgst, currency))
                    if (liveTotals.sgst > 0) SummaryLine("SGST", GstEngine.formatCurrency(liveTotals.sgst, currency))
                    if (liveTotals.utgst > 0) SummaryLine("UTGST", GstEngine.formatCurrency(liveTotals.utgst, currency))
                    if (liveTotals.igst > 0) SummaryLine("IGST", GstEngine.formatCurrency(liveTotals.igst, currency))
                    if (liveTotals.cess > 0) SummaryLine("Cess", GstEngine.formatCurrency(liveTotals.cess, currency))
                    if (liveTotals.tcsAmount > 0) SummaryLine("TCS", GstEngine.formatCurrency(liveTotals.tcsAmount, currency))
                    if (liveTotals.invoiceDiscountAmount > 0) SummaryLine("Bill Discount", "-${GstEngine.formatCurrency(liveTotals.invoiceDiscountAmount, currency)}")
                    if (liveTotals.roundOff != 0.0) SummaryLine("Round Off", GstEngine.formatCurrency(liveTotals.roundOff, currency))
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Grand Total", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            GstEngine.formatCurrency(liveTotals.total, currency),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (currency != "INR" && bill.options.exchangeRate > 0) {
                        SummaryLine(
                            "INR Equivalent (@ ${trimDouble(bill.options.exchangeRate)})",
                            GstEngine.formatCurrency(GstEngine.r2(liveTotals.total * bill.options.exchangeRate), "INR"),
                            bold = true
                        )
                    }
                    if (liveTotals.tdsAmount > 0) {
                        SummaryLine("Less TDS (${bill.options.tdsSection})", "-${GstEngine.formatCurrency(liveTotals.tdsAmount, currency)}")
                        SummaryLine("Net Receivable", GstEngine.formatCurrency(liveTotals.netReceivable, currency), bold = true)
                    }
                    if (currency == "INR") {
                        Text(
                            GstEngine.numberToWords(liveTotals.total),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    liveTotals.warnings.forEach { warn ->
                        Text(warn, style = MaterialTheme.typography.bodySmall, color = StatusOverdue)
                    }
                }
            }
        }

        // Notes & Terms
        item {
            SectionCard(title = "Notes & Terms") {
                OutlinedTextField(
                    value = bill.notes,
                    onValueChange = { bill = bill.copy(notes = it) },
                    label = { Text("Notes / Dispatch Info") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bill.terms,
                    onValueChange = { bill = bill.copy(terms = it) },
                    label = { Text("Terms & Conditions") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Save & Export Actions
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val toSave = bill.copy(totals = liveTotals)
                        viewModel.saveInvoice(toSave) { onDone() }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("save_invoice_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Invoice")
                }
                FilledTonalButton(
                    onClick = {
                        val toSave = bill.copy(totals = liveTotals)
                        viewModel.saveInvoice(toSave) { saved ->
                            runCatching {
                                val file = InvoicePdfGenerator.generateInvoicePdf(context, saved, profile)
                                InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Invoice ${saved.invoiceNumber}")
                            }.onFailure { viewModel.notify("PDF error: ${it.message}") }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("save_and_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save & PDF")
                }
            }
        }
    }

    if (showClientPicker) {
        AlertDialog(
            onDismissRequest = { showClientPicker = false },
            title = { Text("Select Client") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(clients) { _, c ->
                        ListItem(
                            headlineContent = { Text(c.name, fontWeight = FontWeight.Medium) },
                            supportingContent = {
                                Text(listOf(c.gstin, c.state, c.phone).filter { it.isNotBlank() }.joinToString(" • "))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            trailingContent = {
                                TextButton(onClick = {
                                    bill = bill.copy(
                                        clientId = c.id,
                                        clientName = c.name,
                                        clientGstin = c.gstin,
                                        clientState = c.state,
                                        clientCountry = c.country.ifBlank { "India" },
                                        clientAddress = c.address,
                                        clientPhone = c.phone,
                                        clientIsSez = c.isSez,
                                        orderDetails = bill.orderDetails.copy(placeOfSupply = c.state)
                                    )
                                    showClientPicker = false
                                }) { Text("Pick") }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showClientPicker = false }) { Text("Close") } }
        )
    }

    showProductPickerForLine?.let { lineIdx ->
        AlertDialog(
            onDismissRequest = { showProductPickerForLine = null },
            title = { Text("Pick Product / Service") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(products) { _, p ->
                        ListItem(
                            headlineContent = { Text(p.name, fontWeight = FontWeight.Medium) },
                            supportingContent = {
                                val stockTxt = if (p.kind == "service") "Service" else "Stock: ${p.stock?.let { trimDouble(it) } ?: "—"} ${p.unit}"
                                Text("${GstEngine.formatCurrency(p.sellingPrice)} • GST ${trimDouble(p.taxPercent)}% • $stockTxt")
                            },
                            trailingContent = {
                                TextButton(onClick = {
                                    val existing = bill.items.getOrNull(lineIdx) ?: InvoiceLineItem()
                                    val updated = existing.copy(
                                        productId = p.id,
                                        name = p.name,
                                        hsn = p.hsn,
                                        rate = p.sellingPrice,
                                        mrp = p.mrp,
                                        unit = p.unit,
                                        taxPercent = if (bill.options.showGst) p.taxPercent else 0.0,
                                        cessPercent = p.cessPercent,
                                        category = p.category,
                                        batchNo = p.batchNo,
                                        expiryDate = p.expiryDate,
                                        serialNo = p.serialNo
                                    )
                                    updateLine(bill, lineIdx, updated) { bill = it }
                                    showProductPickerForLine = null
                                }) { Text("Add") }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showProductPickerForLine = null }) { Text("Close") } }
        )
    }
}

private fun updateLine(bill: BillDocument, index: Int, updated: InvoiceLineItem, setBill: (BillDocument) -> Unit) {
    val list = bill.items.toMutableList()
    if (index in list.indices) {
        list[index] = updated
        setBill(bill.copy(items = list))
    }
}

@Composable
private fun SummaryLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun trimDouble(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format("%.2f", v)
