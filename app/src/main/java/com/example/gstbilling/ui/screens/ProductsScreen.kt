package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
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
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.ProductRecord
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.ui.theme.StatusUnpaid

@Composable
fun ProductsScreen(viewModel: BillingViewModel) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val stockCfg by viewModel.stockAlertSettings.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var lowStockOnly by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductRecord?>(null) }
    var adjustProduct by remember { mutableStateOf<ProductRecord?>(null) }

    val lowCount = remember(products, stockCfg) {
        products.count { it.kind != "service" && it.stock != null && it.stock <= stockCfg.threshold }
    }
    val stockValue = remember(products) {
        products.filter { it.kind != "service" && it.stock != null }.sumOf { (it.stock ?: 0.0) * (if (it.purchasePrice > 0) it.purchasePrice else it.sellingPrice) }
    }

    val filtered = remember(products, search, lowStockOnly, stockCfg) {
        val q = search.trim().lowercase()
        products.filter { p ->
            val matchesQ = q.isEmpty() || p.name.lowercase().contains(q) || p.hsn.lowercase().contains(q) || p.category.lowercase().contains(q)
            val matchesLow = !lowStockOnly || (p.kind != "service" && p.stock != null && p.stock <= stockCfg.threshold)
            matchesQ && matchesLow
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
            ) {
                StatKpiCard(
                    label = "Catalog Items",
                    value = products.size.toString(),
                    subtitle = "$lowCount low stock",
                    accentColor = if (lowCount > 0) StatusUnpaid else StatusPaid,
                    icon = Icons.Default.Inventory2,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                StatKpiCard(
                    label = "Stock Valuation",
                    value = GstEngine.formatCurrency(stockValue),
                    subtitle = "${products.count { it.kind != "service" }} goods tracked",
                    icon = Icons.Default.Assessment,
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
                        placeholder = "Search product, HSN/SAC, category...",
                        modifier = Modifier.weight(1f),
                        tag = "products_search"
                    )
                    FilledIconButton(
                        onClick = { editingProduct = ProductRecord() },
                        modifier = Modifier.size(52.dp).testTag("add_product_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Product")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrmSegmentedPill(
                        selected = !lowStockOnly,
                        label = "All (${products.size})",
                        onClick = { lowStockOnly = false }
                    )
                    CrmSegmentedPill(
                        selected = lowStockOnly,
                        label = "Low Stock ($lowCount)",
                        onClick = { lowStockOnly = true }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Inventory2,
                    title = "No products or services yet",
                    subtitle = "Add your catalog items with HSN/SAC codes, GST rates, and opening stock.",
                    actionLabel = "Add Product",
                    onAction = { editingProduct = ProductRecord() }
                )
            }
        } else {
            items(filtered, key = { it.id }) { p ->
                val isLow = p.kind != "service" && p.stock != null && p.stock <= stockCfg.threshold
                val isOut = p.kind != "service" && p.stock != null && p.stock <= 0.0
                NeumorphicCard(
                    shape = RoundedCornerShape(20.dp),
                    borderColor = if (isOut) StatusOverdue else MaterialTheme.colorScheme.outline.copy(alpha = 0.50f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        p.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (p.kind == "service") {
                                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(50)) {
                                            Text(
                                                "Service",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "HSN: ${p.hsn.ifBlank { "—" }} • GST ${p.taxPercent.toInt()}% • ${p.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    GstEngine.formatCurrency(p.sellingPrice),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    if (p.isTaxInclusive) "Incl. GST" else "Excl. GST",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (p.isTaxInclusive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (p.purchasePrice > 0) {
                                    Text(
                                        "Buy: ${GstEngine.formatCurrency(p.purchasePrice)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val stockText = when {
                                p.kind == "service" -> "Service (no stock)"
                                p.stock == null -> "Stock not tracked"
                                p.stock <= 0.0 -> "Out of stock (0 ${p.unit})"
                                else -> "In stock: ${p.stock} ${p.unit}"
                            }
                            Text(
                                stockText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isOut -> StatusOverdue
                                    isLow -> StatusUnpaid
                                    else -> StatusPaid
                                }
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (p.kind != "service") {
                                    TextButton(onClick = { adjustProduct = p }) {
                                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Adjust")
                                    }
                                }
                                IconButton(onClick = { editingProduct = p }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit product")
                                }
                                IconButton(onClick = { viewModel.deleteProduct(p.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete product", tint = StatusOverdue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProduct?.let { prod ->
        ProductFormDialog(
            initial = prod,
            onDismiss = { editingProduct = null },
            onSave = { viewModel.saveProduct(it); editingProduct = null }
        )
    }

    adjustProduct?.let { prod ->
        var adjustMode by remember { mutableStateOf("add") } // "add" or "remove"
        var qtyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustProduct = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Adjust Stock: ${prod.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                NeumorphicStockAdjustBoxes(
                    currentStock = prod.stock ?: 0.0,
                    unit = prod.unit,
                    selectedMode = adjustMode,
                    onSelectMode = { adjustMode = it },
                    qtyText = qtyText,
                    onQtyChange = { qtyText = it }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = qtyText.toDoubleOrNull() ?: 0.0
                        if (qty > 0.0) {
                            val delta = if (adjustMode == "add") qty else -qty
                            viewModel.adjustStock(prod.id, delta)
                        }
                        adjustProduct = null
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("confirm_adjust_stock_button")
                ) {
                    Text(if (adjustMode == "add") "Add to Stock" else "Deduct from Stock")
                }
            },
            dismissButton = {
                TextButton(onClick = { adjustProduct = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProductFormDialog(
    initial: ProductRecord,
    onDismiss: () -> Unit,
    onSave: (ProductRecord) -> Unit
) {
    var kind by remember { mutableStateOf(initial.kind) }
    var name by remember { mutableStateOf(initial.name) }
    var hsn by remember { mutableStateOf(initial.hsn) }
    var sellingPrice by remember { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString() else "") }
    var purchasePrice by remember { mutableStateOf(if (initial.purchasePrice > 0) initial.purchasePrice.toString() else "") }
    var mrp by remember { mutableStateOf(if (initial.mrp > 0) initial.mrp.toString() else "") }
    var taxPercent by remember { mutableStateOf(initial.taxPercent) }
    var unit by remember { mutableStateOf(initial.unit.ifBlank { "Pcs" }) }
    var stockText by remember { mutableStateOf(initial.stock?.toString() ?: "") }
    var category by remember { mutableStateOf(initial.category) }
    var batchNo by remember { mutableStateOf(initial.batchNo) }
    var mfgDate by remember { mutableStateOf(initial.mfgDate) }
    var expiryDate by remember { mutableStateOf(initial.expiryDate) }
    var serialNo by remember { mutableStateOf(initial.serialNo) }
    var isManufactured by remember { mutableStateOf(initial.isManufactured) }
    var isTaxInclusive by remember { mutableStateOf(initial.isTaxInclusive) }
    var rawMaterialNotes by remember { mutableStateOf(initial.rawMaterialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                if (initial.id.isBlank()) "Add Product / Service" else "Edit Item",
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
                // Item Type: Goods vs Service
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrmSegmentedPill(
                        selected = kind == "goods",
                        label = "Goods",
                        onClick = { kind = "goods" },
                        modifier = Modifier.weight(1f)
                    )
                    CrmSegmentedPill(
                        selected = kind == "service",
                        label = "Service",
                        onClick = { kind = "service" },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product / Service Name *", maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = hsn,
                        onValueChange = { hsn = it },
                        label = { Text(if (kind == "service") "SAC Code" else "HSN Code", maxLines = 1) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    DropdownSelector(
                        label = "Unit",
                        selectedLabel = unit,
                        options = GstEngine.DEFAULT_UNITS.map { it to it },
                        onSelect = { unit = it },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it },
                        label = { Text("Selling Price *", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it },
                        label = { Text("Purchase Price", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Tax Option (Inclusive vs Exclusive of GST)
                Text("Pricing Tax Structure", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrmSegmentedPill(
                        selected = !isTaxInclusive,
                        label = "Excl. GST",
                        onClick = { isTaxInclusive = false },
                        modifier = Modifier.weight(1f)
                    )
                    CrmSegmentedPill(
                        selected = isTaxInclusive,
                        label = "Incl. GST",
                        onClick = { isTaxInclusive = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    DropdownSelector(
                        label = "GST Rate",
                        selectedLabel = "${taxPercent.toInt()}%",
                        options = GstEngine.GST_RATES.map { it to "${if (it == it.toInt().toDouble()) it.toInt() else it}%" },
                        onSelect = { taxPercent = it },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mrp,
                        onValueChange = { mrp = it },
                        label = { Text("MRP (optional)", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (kind != "service") {
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it },
                        label = { Text("Opening Stock (optional)", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category / Department", maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (kind != "service") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = batchNo,
                            onValueChange = { batchNo = it },
                            label = { Text("Batch No", maxLines = 1) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = serialNo,
                            onValueChange = { serialNo = it },
                            label = { Text("Serial No", maxLines = 1) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { isManufactured = !isManufactured }
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isManufactured,
                            onCheckedChange = { isManufactured = it },
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Manufactured / Finished Goods", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (isManufactured) {
                        OutlinedTextField(
                            value = rawMaterialNotes,
                            onValueChange = { rawMaterialNotes = it },
                            label = { Text("Raw Materials / BOM Notes") },
                            maxLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            initial.copy(
                                kind = kind,
                                name = name.trim(),
                                hsn = hsn.trim(),
                                sellingPrice = sellingPrice.toDoubleOrNull() ?: 0.0,
                                purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                                mrp = mrp.toDoubleOrNull() ?: 0.0,
                                taxPercent = taxPercent,
                                unit = unit,
                                stock = if (kind == "service") null else stockText.toDoubleOrNull(),
                                category = category.trim(),
                                batchNo = batchNo.trim(),
                                mfgDate = mfgDate.trim(),
                                expiryDate = expiryDate.trim(),
                                serialNo = serialNo.trim(),
                                isManufactured = isManufactured,
                                isTaxInclusive = isTaxInclusive,
                                rawMaterialNotes = rawMaterialNotes.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_product_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
