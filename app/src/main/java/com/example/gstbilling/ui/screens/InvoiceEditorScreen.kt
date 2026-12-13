package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
    val users by viewModel.users.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val initialBill by viewModel.editingBill.collectAsStateWithLifecycle()

    var bill by remember(initialBill?.id, initialBill?.invoiceNumber) {
        mutableStateOf(
            initialBill ?: BillDocument(
                profileId = profile.id,
                invoiceDate = GstEngine.localToday(),
                items = listOf(InvoiceLineItem(id = "line_1")),
                terms = profile.termsDefault,
                createdByUserId = currentUser?.id.orEmpty(),
                createdByUserName = currentUser?.displayName.orEmpty()
            )
        )
    }

    // Payment status & Cash/Bank account state during bill / estimate creation
    val initialPayStatus = remember(initialBill?.id, initialBill?.invoiceNumber) {
        val b = initialBill
        when {
            b == null || b.paidAmount <= 0.005 -> "unpaid"
            b.paidAmount + 0.01 >= GstEngine.amountDue(b) && GstEngine.amountDue(b) > 0 -> "paid"
            else -> "partial"
        }
    }
    val initialPayMode = remember(initialBill?.id, initialBill?.invoiceNumber) {
        initialBill?.payments?.lastOrNull()?.mode?.ifBlank { "bank-transfer" } ?: "bank-transfer"
    }
    var payStatusChoice by remember(initialBill?.id, initialBill?.invoiceNumber) { mutableStateOf(initialPayStatus) }
    var partialPaidText by remember(initialBill?.id, initialBill?.invoiceNumber) {
        mutableStateOf(if (initialBill != null && initialBill!!.paidAmount > 0.0) trimDouble(initialBill!!.paidAmount) else "")
    }
    var paymentAccount by remember(initialBill?.id, initialBill?.invoiceNumber) {
        mutableStateOf(if (GstEngine.isCashMode(initialPayMode)) "cash" else "bank")
    }
    var paymentMethod by remember(initialBill?.id, initialBill?.invoiceNumber) {
        mutableStateOf(initialPayMode)
    }
    var paymentTouched by remember(initialBill?.id, initialBill?.invoiceNumber) { mutableStateOf(false) }

    var showProductPickerForLine by remember { mutableStateOf<Int?>(null) }
    var showClientPicker by remember { mutableStateOf(false) }
    var expandedItemIndex by remember { mutableStateOf<Int?>(0) }
    var clientDropdownExpanded by remember { mutableStateOf(false) }

    val currentType = InvoiceType.fromKey(bill.invoiceType)
    val isExportInvoice = currentType == InvoiceType.EXPORT_INVOICE
    val isNonGstSale = currentType == InvoiceType.NON_GST_SALE
    val isZeroTaxDoc = isExportInvoice || isNonGstSale
    val effectiveOptions = remember(bill.options, isZeroTaxDoc) {
        if (isZeroTaxDoc) {
            bill.options.copy(
                showGst = false,
                taxInclusive = false,
                reverseCharge = false,
                isLut = false,
                lutArn = "",
                showCess = false,
                showTds = false,
                showTcs = false
            )
        } else {
            bill.options
        }
    }

    // Live reactive Totals computation (zero GST when Export Invoice or Non-GST Sale)
    val liveTotals = remember(bill.items, profile, bill.clientState, bill.clientGstin, bill.clientCountry, bill.clientIsSez, bill.orderDetails.placeOfSupply, effectiveOptions, isExportInvoice, isZeroTaxDoc) {
        val itemsForCalc = if (isZeroTaxDoc) bill.items.map { it.copy(taxPercent = 0.0, cessPercent = 0.0) } else bill.items
        GstEngine.computeInvoiceTotals(
            items = itemsForCalc,
            profile = profile,
            clientState = if (isExportInvoice) "" else bill.clientState,
            clientGstin = if (isZeroTaxDoc) "" else bill.clientGstin,
            clientCountry = bill.clientCountry,
            clientIsSez = if (isZeroTaxDoc) false else bill.clientIsSez,
            placeOfSupply = if (isExportInvoice) "" else bill.orderDetails.placeOfSupply,
            options = effectiveOptions
        )
    }

    fun buildBillForSave(): BillDocument {
        val cleanedItems = if (isZeroTaxDoc) bill.items.map { it.copy(taxPercent = 0.0, cessPercent = 0.0) } else bill.items
        val base = bill.copy(
            items = cleanedItems,
            options = effectiveOptions,
            totals = liveTotals
        )
        val shouldApplyPayment = paymentTouched || base.id.isBlank()
        if (!shouldApplyPayment) return base

        val dueTotal = GstEngine.amountDue(base)
        val finalMode = if (paymentAccount == "cash") "cash" else paymentMethod.ifBlank { "bank-transfer" }
        val targetPaid = when (payStatusChoice) {
            "paid" -> dueTotal
            "partial" -> (partialPaidText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, dueTotal)
            else -> 0.0
        }
        val nextPayments = if (targetPaid <= 0.005) {
            emptyList()
        } else {
            listOf(
                InvoicePayment(
                    id = base.payments.firstOrNull()?.id ?: "pay_${UUID.randomUUID().toString().take(8)}",
                    amount = GstEngine.r2(targetPaid),
                    date = base.invoiceDate.ifBlank { GstEngine.localToday() },
                    mode = finalMode,
                    note = if (payStatusChoice == "paid") "Full payment received" else "Partial payment received",
                    recordedAt = System.currentTimeMillis()
                )
            )
        }
        return base.copy(payments = nextPayments, paidAmount = GstEngine.r2(targetPaid))
    }

    val currency = effectiveOptions.currency.ifBlank { "INR" }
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
                // Quick Document Selector Pills including Purchase Return / Debit Note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickTypes = listOf(
                        InvoiceType.TAX_INVOICE to "Tax Invoice",
                        InvoiceType.DEBIT_NOTE to "Debit Note (Return)",
                        InvoiceType.PROFORMA to "Estimate",
                        InvoiceType.EXPORT_INVOICE to "Export",
                        InvoiceType.NON_GST_SALE to "Non-GST"
                    )
                    quickTypes.forEach { (type, label) ->
                        FilterChip(
                            selected = currentType == type,
                            onClick = {
                                val switchingToExport = type == InvoiceType.EXPORT_INVOICE
                                val switchingToNonGst = type == InvoiceType.NON_GST_SALE
                                val zeroTax = switchingToExport || switchingToNonGst
                                bill = bill.copy(
                                    invoiceType = type.key,
                                    clientGstin = if (zeroTax) "" else bill.clientGstin,
                                    clientState = if (switchingToExport) "" else bill.clientState,
                                    clientCountry = if (switchingToExport && bill.clientCountry.equals("India", ignoreCase = true)) "" else bill.clientCountry,
                                    items = if (zeroTax) bill.items.map { it.copy(taxPercent = 0.0, cessPercent = 0.0) } else bill.items,
                                    options = bill.options.copy(
                                        showGst = if (zeroTax) false else type.defaultShowGst,
                                        isLut = false,
                                        lutArn = if (zeroTax) "" else bill.options.lutArn
                                    )
                                )
                            },
                            shape = RoundedCornerShape(50),
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                DropdownSelector(
                    label = "Document Type",
                    selectedLabel = currentType.label,
                    options = InvoiceType.entries.map { it to it.label },
                    onSelect = { selected ->
                        val switchingToExport = selected == InvoiceType.EXPORT_INVOICE
                        val switchingToNonGst = selected == InvoiceType.NON_GST_SALE
                        val zeroTax = switchingToExport || switchingToNonGst
                        bill = bill.copy(
                            invoiceType = selected.key,
                            clientGstin = if (zeroTax) "" else bill.clientGstin,
                            clientState = if (switchingToExport) "" else bill.clientState,
                            clientCountry = if (switchingToExport && bill.clientCountry.equals("India", ignoreCase = true)) "" else bill.clientCountry,
                            items = if (zeroTax) bill.items.map { it.copy(taxPercent = 0.0, cessPercent = 0.0) } else bill.items,
                            options = bill.options.copy(
                                showGst = if (zeroTax) false else selected.defaultShowGst,
                                isLut = false,
                                lutArn = if (zeroTax) "" else bill.options.lutArn,
                                currency = if (switchingToExport && bill.options.currency == "INR") "USD" else if (!switchingToExport) "INR" else bill.options.currency,
                                exchangeRate = if (switchingToExport && bill.options.exchangeRate <= 1.0) 84.0 else if (!switchingToExport) 1.0 else bill.options.exchangeRate
                            ),
                            orderDetails = if (switchingToExport) {
                                bill.orderDetails.copy(
                                    placeOfSupply = "",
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
                        label = { Text(if (isNonGstSale) "Non-GST Bill No *" else "Invoice No *") },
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
                if (isAdmin && users.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    val activeUsers = users.filter { it.active }
                    val selectedStaff = activeUsers.firstOrNull { it.id == bill.createdByUserId }
                        ?: activeUsers.firstOrNull { it.id == currentUser?.id }
                    DropdownSelector(
                        label = "Salesperson / Billed By (Commission)",
                        selectedLabel = selectedStaff?.displayName ?: bill.createdByUserName.ifBlank { "Current User" },
                        options = activeUsers.map { it to "${it.displayName} (@${it.username})" },
                        onSelect = { u ->
                            bill = bill.copy(createdByUserId = u.id, createdByUserName = u.displayName)
                        }
                    )
                }
            }
        }

        // Client / Bill To Section (Export Invoice excludes Indian States & Client GSTIN; manual Country entry)
        item {
            SectionCard(
                title = if (isExportInvoice) "Bill To / Consignee (Export Buyer)" else "Bill To (Client)",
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
                val matchingClients = remember(bill.clientName, clients) {
                    if (bill.clientName.isBlank()) clients.take(6)
                    else clients.filter {
                        it.name.contains(bill.clientName.trim(), ignoreCase = true) ||
                            it.phone.contains(bill.clientName.trim(), ignoreCase = true) ||
                            it.gstin.contains(bill.clientName.trim(), ignoreCase = true)
                    }.take(8)
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = bill.clientName,
                        onValueChange = {
                            bill = bill.copy(clientName = it, clientId = "")
                            clientDropdownExpanded = true
                        },
                        label = { Text(if (isExportInvoice) "Buyer / Consignee Name *" else "Client Name *") },
                        trailingIcon = {
                            if (clients.isNotEmpty()) {
                                IconButton(onClick = { clientDropdownExpanded = !clientDropdownExpanded }) {
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Show saved clients")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("invoice_client_name")
                    )
                    DropdownMenu(
                        expanded = clientDropdownExpanded && matchingClients.isNotEmpty(),
                        onDismissRequest = { clientDropdownExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(0.9f).heightIn(max = 280.dp)
                    ) {
                        matchingClients.forEach { cli ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(cli.name, fontWeight = FontWeight.Bold)
                                        val meta = listOfNotNull(
                                            cli.gstin.takeIf { it.isNotBlank() }?.let { "GSTIN: $it" },
                                            cli.state.takeIf { it.isNotBlank() },
                                            cli.phone.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                },
                                onClick = {
                                    val dec = GstEngine.decodeGstin(cli.gstin)
                                    val st = if (dec.stateName.isNotEmpty()) dec.stateName else cli.state
                                    bill = bill.copy(
                                        clientId = cli.id,
                                        clientName = cli.name,
                                        clientGstin = if (isZeroTaxDoc) "" else cli.gstin,
                                        clientState = if (isExportInvoice) "" else st,
                                        clientAddress = cli.address,
                                        clientPhone = cli.phone,
                                        clientCountry = cli.country.ifBlank { "India" },
                                        clientIsSez = cli.isSez,
                                        orderDetails = if (st.isNotBlank() && !isExportInvoice) {
                                            bill.orderDetails.copy(placeOfSupply = st)
                                        } else bill.orderDetails
                                    )
                                    clientDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (isExportInvoice) {
                    // Export Buyer: NO Client GSTIN, NO Indian States, Manual Country input
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = bill.orderDetails.countryOfDestination.ifBlank { bill.clientCountry },
                            onValueChange = { c ->
                                bill = bill.copy(
                                    clientCountry = c,
                                    orderDetails = bill.orderDetails.copy(countryOfDestination = c)
                                )
                            },
                            label = { Text("Country (Enter Manually)") },
                            placeholder = { Text("e.g. UAE, USA, UK...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("export_country_manual_input")
                        )
                        OutlinedTextField(
                            value = bill.clientPhone,
                            onValueChange = { bill = bill.copy(clientPhone = it) },
                            label = { Text("Contact / Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bill.clientAadhar,
                        onValueChange = { clean ->
                            val digits = clean.filter { it.isDigit() }.take(12)
                            bill = bill.copy(
                                clientAadhar = digits,
                                orderDetails = bill.orderDetails.copy(buyerAadharNo = digits)
                            )
                        },
                        label = { Text("Buyer / Consignee Aadhaar / Tax ID (optional)") },
                        placeholder = { Text("12-digit Aadhaar / Identification Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("export_buyer_aadhar_input")
                    )
                } else {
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = bill.clientPhone,
                            onValueChange = { bill = bill.copy(clientPhone = it) },
                            label = { Text("Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bill.clientAadhar,
                        onValueChange = { clean ->
                            val digits = clean.filter { it.isDigit() }.take(12)
                            bill = bill.copy(clientAadhar = digits)
                        },
                        label = { Text("Client Aadhaar Number (optional)") },
                        placeholder = { Text("12-digit Aadhaar number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("client_aadhar_input")
                    )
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
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = bill.clientAddress,
                    onValueChange = { bill = bill.copy(clientAddress = it) },
                    label = { Text(if (isExportInvoice) "Consignee Full Address" else "Billing / Consignee Address") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Export & Shipping Details + Packing List (Zero GST)
        if (isExportInvoice) {
            item {
                val od = bill.orderDetails
                SectionCard(
                    title = "Export & Shipping Details",
                    subtitle = "Commercial export shipment info (GST is excluded on Export Invoices)."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.countryOfOrigin,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(countryOfOrigin = it)) },
                            label = { Text("Country of Origin") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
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
                            value = od.shippingBillNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(shippingBillNo = it.uppercase())) },
                            label = { Text("Shipping Bill No") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.shippingBillDate,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(shippingBillDate = it)) },
                            label = { Text("SB Date") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.portOfDischarge,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(portOfDischarge = it)) },
                            label = { Text("Port of Discharge") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.portCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(portCode = it.uppercase().take(6))) },
                            label = { Text("Port Code") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(0.85f)
                        )
                        OutlinedTextField(
                            value = od.vesselFlightNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(vesselFlightNo = it)) },
                            label = { Text("Vessel / Flight No") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = od.blAwbNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(blAwbNo = it)) },
                            label = { Text("B/L or AWB No") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.containerNo,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(containerNo = it.uppercase())) },
                            label = { Text("Container No") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.adCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(adCode = it.uppercase())) },
                            label = { Text("AD Code") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = od.swiftCode,
                            onValueChange = { bill = bill.copy(orderDetails = od.copy(swiftCode = it.uppercase())) },
                            label = { Text("SWIFT") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = od.shippingMarks,
                        onValueChange = { bill = bill.copy(orderDetails = od.copy(shippingMarks = it)) },
                        label = { Text("Shipping Marks & Numbers") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Dedicated Packing List Card (Box / Bag Numbers + Individual Box Weights)
            item {
                SectionCard(
                    title = "Packing List (Boxes / Bags & Weights)",
                    subtitle = "Add box or bag numbers with individual net & gross weights for each package."
                ) {
                    com.example.gstbilling.ui.components.PackingListEditorContent(
                        packingList = bill.packingList,
                        onChange = { updatedBoxes ->
                            val netSum = GstEngine.r2(updatedBoxes.sumOf { it.netWeightKg })
                            val grossSum = GstEngine.r2(updatedBoxes.sumOf { it.grossWeightKg })
                            bill = bill.copy(
                                packingList = updatedBoxes,
                                orderDetails = bill.orderDetails.copy(
                                    totalPackages = if (updatedBoxes.isNotEmpty()) "${updatedBoxes.size} Pkg(s)" else "",
                                    netWeight = if (netSum > 0) "${trimDouble(netSum)} kg" else "",
                                    grossWeight = if (grossSum > 0) "${trimDouble(grossSum)} kg" else ""
                                )
                            )
                        },
                        onExportPackingPdf = {
                            val toSave = bill.copy(options = effectiveOptions, totals = liveTotals)
                            viewModel.saveInvoice(toSave) { saved ->
                                runCatching {
                                    val file = InvoicePdfGenerator.generatePackingListPdf(context, saved, profile)
                                    InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Packing List ${saved.invoiceNumber}")
                                }.onFailure { viewModel.notify("Packing PDF error: ${it.message}") }
                            }
                        }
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
                            taxPercent = if (bill.options.showGst && !isZeroTaxDoc) 18.0 else 0.0
                        )
                        val newIndex = bill.items.size
                        bill = bill.copy(items = bill.items + nextItem)
                        // Automatically collapse previous items and expand the newly created product item
                        expandedItemIndex = newIndex
                    },
                    modifier = Modifier.testTag("add_line_item_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Product")
                }
            }
        }

        // Line Items List with Accordion (Auto-collapses previous on new product addition)
        itemsIndexed(bill.items, key = { _, it -> it.id.ifBlank { it.hashCode().toString() } }) { index, item ->
            val comp = liveTotals.lines.getOrNull(index)
            val isExpanded = expandedItemIndex == index
            val lineTotal = (comp?.taxable ?: 0.0) + (comp?.tax ?: 0.0) + (comp?.cess ?: 0.0)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isExpanded) MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                border = BorderStroke(
                    1.dp,
                    if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Accordion Header Bar: tap to toggle expand/collapse
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedItemIndex = if (isExpanded) null else index }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Item #${index + 1}: ${item.name.ifBlank { "Select / Add Product" }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!isExpanded) {
                                    Text(
                                        "${trimDouble(item.quantity)} ${item.unit} @ ₹${trimDouble(item.rate)} → ${GstEngine.formatCurrency(lineTotal, currency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (bill.items.size > 1) {
                                IconButton(onClick = {
                                    bill = bill.copy(items = bill.items.filterIndexed { i, _ -> i != index })
                                    if (expandedItemIndex == index) expandedItemIndex = null
                                }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove item", tint = StatusOverdue)
                                }
                            }
                        }
                    }

                    if (isExpanded) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Product Search / Autocomplete Dropdown recommendations
                        var productDropdownExpanded by remember { mutableStateOf(false) }
                        val matchingProducts = remember(item.name, products) {
                            if (item.name.isBlank()) products.take(6)
                            else products.filter {
                                it.name.contains(item.name.trim(), ignoreCase = true) ||
                                    it.hsn.contains(item.name.trim(), ignoreCase = true)
                            }.take(8)
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = item.name,
                                onValueChange = { v ->
                                    updateLine(bill, index, item.copy(name = v, productId = "")) { bill = it }
                                    productDropdownExpanded = true
                                },
                                label = { Text("Product / Item Name *") },
                                placeholder = { Text("Type to search saved products...") },
                                trailingIcon = {
                                    if (products.isNotEmpty()) {
                                        IconButton(onClick = { productDropdownExpanded = !productDropdownExpanded }) {
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Show products")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("line_item_name_$index")
                            )
                            DropdownMenu(
                                expanded = productDropdownExpanded && matchingProducts.isNotEmpty(),
                                onDismissRequest = { productDropdownExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(0.9f).heightIn(max = 280.dp)
                            ) {
                                matchingProducts.forEach { prod ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(prod.name, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "HSN: ${prod.hsn.ifBlank { "—" }} • Rate: ₹${trimDouble(prod.sellingPrice)} (${if (prod.isTaxInclusive) "Incl. GST" else "Excl. GST"}) • GST ${prod.taxPercent.toInt()}%",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            // Final price is accurately considered from products tab
                                            val calculatedRate = if (prod.isTaxInclusive && !bill.options.taxInclusive && !isZeroTaxDoc && prod.taxPercent > 0) {
                                                GstEngine.r2(prod.sellingPrice / (1.0 + prod.taxPercent / 100.0))
                                            } else {
                                                prod.sellingPrice
                                            }
                                            val updatedItem = item.copy(
                                                productId = prod.id,
                                                name = prod.name,
                                                hsn = prod.hsn,
                                                unit = prod.unit.ifBlank { "Pcs" },
                                                rate = calculatedRate,
                                                mrp = prod.mrp,
                                                taxPercent = if (isZeroTaxDoc) 0.0 else prod.taxPercent
                                            )
                                            updateLine(bill, index, updatedItem) { bill = it }
                                            productDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = item.hsn,
                                onValueChange = { v -> updateLine(bill, index, item.copy(hsn = v)) { bill = it } },
                                label = { Text("HSN/SAC") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (item.quantity == 0.0) "" else trimDouble(item.quantity),
                                onValueChange = { v -> updateLine(bill, index, item.copy(quantity = v.toDoubleOrNull() ?: 0.0)) { bill = it } },
                                label = { Text("Qty") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (item.discount == 0.0) "" else trimDouble(item.discount),
                                onValueChange = { v -> updateLine(bill, index, item.copy(discount = v.toDoubleOrNull() ?: 0.0)) { bill = it } },
                                label = { Text(if (item.discountType == "percent") "Disc %" else "Disc") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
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

                        if (!isExportInvoice && effectiveOptions.showGst) {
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
                                        shape = RoundedCornerShape(50),
                                        label = { Text("${rate.toInt()}%") }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Taxable: ${GstEngine.formatCurrency(comp?.taxable ?: 0.0, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Total: ${GstEngine.formatCurrency(lineTotal, currency)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // GST, Discount & Shipping Options (Export & Non-GST exclude all GST options)
        item {
            SectionCard(title = if (isZeroTaxDoc) "Discount, Shipping & Rounding" else "GST, Discount, Shipping & Compliance") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isZeroTaxDoc) {
                        FilterChip(
                            selected = bill.options.showGst,
                            onClick = { bill = bill.copy(options = bill.options.copy(showGst = !bill.options.showGst)) },
                            shape = RoundedCornerShape(50),
                            label = { Text("Charge GST") }
                        )
                        FilterChip(
                            selected = bill.options.taxInclusive,
                            onClick = { bill = bill.copy(options = bill.options.copy(taxInclusive = !bill.options.taxInclusive)) },
                            shape = RoundedCornerShape(50),
                            label = { Text("Prices Include GST") }
                        )
                        FilterChip(
                            selected = bill.options.reverseCharge,
                            onClick = { bill = bill.copy(options = bill.options.copy(reverseCharge = !bill.options.reverseCharge)) },
                            shape = RoundedCornerShape(50),
                            label = { Text("Reverse Charge (RCM)") }
                        )
                        FilterChip(
                            selected = bill.options.showTds,
                            onClick = { bill = bill.copy(options = bill.options.copy(showTds = !bill.options.showTds)) },
                            shape = RoundedCornerShape(50),
                            label = { Text("TDS") }
                        )
                        FilterChip(
                            selected = bill.options.showTcs,
                            onClick = { bill = bill.copy(options = bill.options.copy(showTcs = !bill.options.showTcs)) },
                            shape = RoundedCornerShape(50),
                            label = { Text("TCS") }
                        )
                    }
                    FilterChip(
                        selected = bill.options.showRoundOff,
                        onClick = { bill = bill.copy(options = bill.options.copy(showRoundOff = !bill.options.showRoundOff)) },
                        shape = RoundedCornerShape(50),
                        label = { Text("Round Off") }
                    )
                }

                if (!isZeroTaxDoc && bill.options.showTds) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bill.options.tdsSection,
                            onValueChange = { bill = bill.copy(options = bill.options.copy(tdsSection = it)) },
                            label = { Text("TDS Section") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = trimDouble(bill.options.tdsRate),
                            onValueChange = { bill = bill.copy(options = bill.options.copy(tdsRate = it.toDoubleOrNull() ?: 0.0)) },
                            label = { Text("TDS %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = if (bill.options.invoiceDiscountValue == 0.0) "" else trimDouble(bill.options.invoiceDiscountValue),
                        onValueChange = { bill = bill.copy(options = bill.options.copy(invoiceDiscountValue = it.toDoubleOrNull() ?: 0.0)) },
                        label = { Text("Bill Discount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = if (bill.options.shippingCharges == 0.0) "" else trimDouble(bill.options.shippingCharges),
                        onValueChange = { bill = bill.copy(options = bill.options.copy(shippingCharges = it.toDoubleOrNull() ?: 0.0)) },
                        label = { Text("Shipping ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("invoice_shipping_input")
                    )
                }
                if (!isZeroTaxDoc && bill.options.invoiceDiscountValue > 0) {
                    Spacer(Modifier.height(6.dp))
                    FilterChip(
                        selected = bill.options.invoiceDiscountBeforeGst,
                        onClick = { bill = bill.copy(options = bill.options.copy(invoiceDiscountBeforeGst = !bill.options.invoiceDiscountBeforeGst)) },
                        shape = RoundedCornerShape(50),
                        label = { Text(if (bill.options.invoiceDiscountBeforeGst) "Discount Before GST" else "Discount After GST") }
                    )
                }
            }
        }

        // Payment Status (Unpaid / Partially Received / Fully Received) & Cash vs Bank Auto-Sync
        item {
            SectionCard(
                title = "Payment Received & Account",
                subtitle = "Mark if payment is received now (Cash or Bank). Bank payments automatically credit your Bank Balance."
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = payStatusChoice == "unpaid",
                        onClick = { payStatusChoice = "unpaid"; paymentTouched = true },
                        shape = RoundedCornerShape(50),
                        label = { Text("Unpaid") },
                        modifier = Modifier.testTag("pay_status_unpaid")
                    )
                    FilterChip(
                        selected = payStatusChoice == "partial",
                        onClick = { payStatusChoice = "partial"; paymentTouched = true },
                        shape = RoundedCornerShape(50),
                        label = { Text("Partially Received") },
                        modifier = Modifier.testTag("pay_status_partial")
                    )
                    FilterChip(
                        selected = payStatusChoice == "paid",
                        onClick = { payStatusChoice = "paid"; paymentTouched = true },
                        shape = RoundedCornerShape(50),
                        label = { Text("Fully Received") },
                        modifier = Modifier.testTag("pay_status_paid")
                    )
                }

                if (payStatusChoice != "unpaid") {
                    Spacer(Modifier.height(10.dp))
                    if (payStatusChoice == "partial") {
                        OutlinedTextField(
                            value = partialPaidText,
                            onValueChange = { partialPaidText = it; paymentTouched = true },
                            label = { Text("Amount Received ($currency) *") },
                            placeholder = { Text("Max ${trimDouble(liveTotals.total)}") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("partial_received_input")
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Text("Received Into Account", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = paymentAccount == "bank",
                            onClick = {
                                paymentAccount = "bank"
                                if (paymentMethod == "cash") paymentMethod = "bank-transfer"
                                paymentTouched = true
                            },
                            shape = RoundedCornerShape(50),
                            leadingIcon = { Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Bank / UPI") },
                            modifier = Modifier.weight(1f).testTag("pay_account_bank")
                        )
                        FilterChip(
                            selected = paymentAccount == "cash",
                            onClick = {
                                paymentAccount = "cash"
                                paymentMethod = "cash"
                                paymentTouched = true
                            },
                            shape = RoundedCornerShape(50),
                            leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Cash") },
                            modifier = Modifier.weight(1f).testTag("pay_account_cash")
                        )
                    }

                    if (paymentAccount == "bank") {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GstEngine.PAYMENT_MODES.filter { it.first != "cash" }.forEach { (key, label) ->
                                FilterChip(
                                    selected = paymentMethod == key,
                                    onClick = { paymentMethod = key; paymentTouched = true },
                                    shape = RoundedCornerShape(50),
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    val previewAmt = if (payStatusChoice == "paid") liveTotals.total else (partialPaidText.toDoubleOrNull() ?: 0.0)
                    if (previewAmt > 0.0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (paymentAccount == "bank") {
                                "✓ ${GstEngine.formatCurrency(previewAmt, currency)} will automatically credit Bank Balance."
                            } else {
                                "✓ ${GstEngine.formatCurrency(previewAmt, currency)} will automatically credit Cash in Hand."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusPaid,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Live Totals Breakdown Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                isExportInvoice -> "Export Summary"
                                isNonGstSale -> "Non-GST Summary"
                                else -> "Tax Summary"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            when {
                                isExportInvoice -> "Export • No GST"
                                isNonGstSale -> "Non-GST • Excluded from GSTR"
                                !effectiveOptions.showGst -> "No GST"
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
                    if (liveTotals.shippingCharges > 0) SummaryLine("Shipping / Freight", GstEngine.formatCurrency(liveTotals.shippingCharges, currency))
                    if (!isZeroTaxDoc) {
                        SummaryLine("Taxable Value", GstEngine.formatCurrency(liveTotals.taxableAmount, currency))
                        if (liveTotals.cgst > 0) SummaryLine("CGST", GstEngine.formatCurrency(liveTotals.cgst, currency))
                        if (liveTotals.sgst > 0) SummaryLine("SGST", GstEngine.formatCurrency(liveTotals.sgst, currency))
                        if (liveTotals.utgst > 0) SummaryLine("UTGST", GstEngine.formatCurrency(liveTotals.utgst, currency))
                        if (liveTotals.igst > 0) SummaryLine("IGST", GstEngine.formatCurrency(liveTotals.igst, currency))
                        if (liveTotals.cess > 0) SummaryLine("Cess", GstEngine.formatCurrency(liveTotals.cess, currency))
                        if (liveTotals.tcsAmount > 0) SummaryLine("TCS", GstEngine.formatCurrency(liveTotals.tcsAmount, currency))
                    }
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
                    if (currency != "INR" && effectiveOptions.exchangeRate > 0) {
                        SummaryLine(
                            "INR Equivalent (@ ${trimDouble(effectiveOptions.exchangeRate)})",
                            GstEngine.formatCurrency(GstEngine.r2(liveTotals.total * effectiveOptions.exchangeRate), "INR"),
                            bold = true
                        )
                    }
                    if (!isZeroTaxDoc && liveTotals.tdsAmount > 0) {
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
                    if (!isZeroTaxDoc) {
                        liveTotals.warnings.forEach { warn ->
                            Text(warn, style = MaterialTheme.typography.bodySmall, color = StatusOverdue)
                        }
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
                        viewModel.saveInvoice(buildBillForSave()) { onDone() }
                    },
                    shape = RoundedCornerShape(50),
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
                        viewModel.saveInvoice(buildBillForSave()) { saved ->
                            runCatching {
                                val file = InvoicePdfGenerator.generateInvoicePdf(context, saved, profile)
                                InvoicePdfGenerator.shareFile(context, file, "application/pdf", "Share Invoice ${saved.invoiceNumber}")
                            }.onFailure { viewModel.notify("PDF error: ${it.message}") }
                        }
                    },
                    shape = RoundedCornerShape(50),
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
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (isExportInvoice) "Select Overseas Buyer" else "Select Client") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(clients) { _, c ->
                        ListItem(
                            headlineContent = { Text(c.name, fontWeight = FontWeight.Medium) },
                            supportingContent = {
                                val info = if (isExportInvoice) {
                                    listOf(c.country.takeIf { !it.equals("India", true) }.orEmpty(), c.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                } else {
                                    listOf(c.gstin, c.state, c.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                }
                                Text(info)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            trailingContent = {
                                TextButton(onClick = {
                                    val countryVal = if (isExportInvoice) {
                                        if (c.country.equals("India", true)) "" else c.country
                                    } else c.country.ifBlank { "India" }
                                    bill = bill.copy(
                                        clientId = c.id,
                                        clientName = c.name,
                                        clientGstin = if (isExportInvoice) "" else c.gstin,
                                        clientState = if (isExportInvoice) "" else c.state,
                                        clientCountry = countryVal,
                                        clientAddress = c.address,
                                        clientPhone = c.phone,
                                        clientIsSez = if (isExportInvoice) false else c.isSez,
                                        orderDetails = bill.orderDetails.copy(
                                            placeOfSupply = if (isExportInvoice) "" else c.state,
                                            countryOfDestination = if (isExportInvoice) countryVal else bill.orderDetails.countryOfDestination
                                        )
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
