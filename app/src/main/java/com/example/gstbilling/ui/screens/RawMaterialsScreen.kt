package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import com.example.gstbilling.domain.ClientRecord
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.ProductRecord
import com.example.gstbilling.domain.RawMaterialItem
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.ui.theme.StatusUnpaid
import java.util.UUID

@Composable
fun RawMaterialsScreen(viewModel: BillingViewModel) {
    val rawMaterials by viewModel.rawMaterials.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var selectedProductId by remember { mutableStateOf("all") } // "all" or specific product id

    var editingItem by remember { mutableStateOf<RawMaterialItem?>(null) }
    var adjustStockItem by remember { mutableStateOf<RawMaterialItem?>(null) }
    var produceProductId by remember { mutableStateOf<String?>(null) }

    val manufacturedProducts = remember(products) {
        products.filter { it.kind != "service" }
    }

    val filteredList = remember(rawMaterials, search, selectedProductId) {
        val q = search.trim().lowercase()
        rawMaterials.filter { rm ->
            val matchProduct = selectedProductId == "all" || rm.finalProductId == selectedProductId
            val matchQuery = q.isEmpty() ||
                rm.rawMaterialName.lowercase().contains(q) ||
                rm.itemCode.lowercase().contains(q) ||
                rm.finalProductName.lowercase().contains(q) ||
                rm.supplierName.lowercase().contains(q)
            matchProduct && matchQuery
        }
    }

    val totalItemsCount = rawMaterials.size
    val totalStockSum = rawMaterials.sumOf { it.stock }
    val lowStockCount = rawMaterials.count { it.stock <= 5.0 }
    val totalEstimatedValue = rawMaterials.sumOf { it.stock * it.purchasePrice }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // KPI Summary Cards
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
            ) {
                StatKpiCard(
                    label = "Total Raw Materials",
                    value = totalItemsCount.toString(),
                    subtitle = "${trimDouble(totalStockSum)} total stock",
                    icon = Icons.Default.Build,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                StatKpiCard(
                    label = "Inventory Value",
                    value = GstEngine.formatCurrency(totalEstimatedValue),
                    subtitle = if (lowStockCount > 0) "$lowStockCount items low" else "Healthy inventory",
                    accentColor = if (lowStockCount > 0) StatusUnpaid else StatusPaid,
                    icon = Icons.Default.Inventory2,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        // Search Bar & Add Button
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SearchBarField(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search raw material, item code, supplier...",
                        modifier = Modifier.weight(1f),
                        tag = "raw_materials_search"
                    )
                    FilledIconButton(
                        onClick = {
                            val defaultProd = manufacturedProducts.firstOrNull { it.id == selectedProductId }
                                ?: manufacturedProducts.firstOrNull()
                            editingItem = RawMaterialItem(
                                finalProductId = defaultProd?.id.orEmpty(),
                                finalProductName = defaultProd?.name.orEmpty(),
                                purchaseDate = GstEngine.localToday()
                            )
                        },
                        modifier = Modifier.size(52.dp).testTag("add_raw_material_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Raw Material")
                    }
                }

                // Final Manufactured Product Filter Chips
                if (manufacturedProducts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CrmSegmentedPill(
                            selected = selectedProductId == "all",
                            label = "All Products (${rawMaterials.size})",
                            onClick = { selectedProductId = "all" }
                        )
                        manufacturedProducts.forEach { prod ->
                            val count = rawMaterials.count { it.finalProductId == prod.id }
                            CrmSegmentedPill(
                                selected = selectedProductId == prod.id,
                                label = "${prod.name} ($count)",
                                onClick = { selectedProductId = prod.id }
                            )
                        }
                    }
                }
            }
        }

        if (filteredList.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Build,
                    title = "No Raw Materials Found",
                    subtitle = "Select a final manufactured product from the dropdown and add raw materials one by one (item code, purchase date, stock, unit, supplier) to track inventory automatically.",
                    actionLabel = "Add Raw Material",
                    onAction = {
                        val defaultProd = manufacturedProducts.firstOrNull { it.id == selectedProductId }
                            ?: manufacturedProducts.firstOrNull()
                        editingItem = RawMaterialItem(
                            finalProductId = defaultProd?.id.orEmpty(),
                            finalProductName = defaultProd?.name.orEmpty(),
                            purchaseDate = GstEngine.localToday()
                        )
                    }
                )
            }
        } else {
            items(filteredList, key = { it.id }) { rm ->
                val isOut = rm.stock <= 0.0
                val isLow = rm.stock > 0.0 && rm.stock <= 5.0
                val stockColor = when {
                    isOut -> StatusOverdue
                    isLow -> StatusUnpaid
                    else -> StatusPaid
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (isOut || isLow) stockColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        rm.rawMaterialName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (rm.itemCode.isNotBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                rm.itemCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (rm.finalProductName.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Settings,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "For: ${rm.finalProductName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                val metaLines = listOfNotNull(
                                    rm.purchaseDate.takeIf { it.isNotBlank() }?.let { "Purchased: ${GstEngine.formatDisplayDate(it)}" },
                                    rm.supplierName.takeIf { it.isNotBlank() }?.let { "Supplier: $it" }
                                ).joinToString(" • ")
                                if (metaLines.isNotBlank()) {
                                    Text(
                                        metaLines,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${trimDouble(rm.stock)} ${rm.unit}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = stockColor
                                )
                                Text(
                                    when {
                                        isOut -> "Out of Stock"
                                        isLow -> "Low Stock"
                                        else -> "In Stock"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = stockColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (rm.purchasePrice > 0.0) {
                                    Text(
                                        "₹${trimDouble(rm.purchasePrice)} / ${rm.unit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "BOM: ${trimDouble(rm.qtyRequiredPerUnit)} ${rm.unit} per 1 unit",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row {
                                TextButton(onClick = { adjustStockItem = rm }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Adjust")
                                }
                                IconButton(onClick = { editingItem = rm }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit raw material")
                                }
                                IconButton(onClick = { viewModel.deleteRawMaterial(rm.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete raw material", tint = StatusOverdue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Raw Material Dialog
    editingItem?.let { item ->
        RawMaterialEditorDialog(
            initial = item,
            products = manufacturedProducts,
            suppliers = clients,
            onDismiss = { editingItem = null },
            onSave = { updated ->
                viewModel.saveRawMaterial(updated)
                editingItem = null
            }
        )
    }

    // 2-Box Neumorphic Adjust Stock Dialog (+ / -)
    adjustStockItem?.let { item ->
        var adjustMode by remember { mutableStateOf("add") } // "add" or "remove"
        var qtyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustStockItem = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Adjust Stock: ${item.rawMaterialName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                NeumorphicStockAdjustBoxes(
                    currentStock = item.stock,
                    unit = item.unit,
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
                            viewModel.adjustRawMaterialStock(item.id, delta)
                        }
                        adjustStockItem = null
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("confirm_adjust_raw_material_button")
                ) {
                    Text(if (adjustMode == "add") "Add to Stock" else "Deduct from Stock")
                }
            },
            dismissButton = {
                TextButton(onClick = { adjustStockItem = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RawMaterialEditorDialog(
    initial: RawMaterialItem,
    products: List<ProductRecord>,
    suppliers: List<ClientRecord>,
    onDismiss: () -> Unit,
    onSave: (RawMaterialItem) -> Unit
) {
    var finalProductId by remember { mutableStateOf(initial.finalProductId) }
    var finalProductName by remember { mutableStateOf(initial.finalProductName) }
    var rawMaterialName by remember { mutableStateOf(initial.rawMaterialName) }
    var itemCode by remember { mutableStateOf(initial.itemCode) }
    var stockText by remember { mutableStateOf(if (initial.stock > 0) trimDouble(initial.stock) else "") }
    var unit by remember { mutableStateOf(initial.unit.ifBlank { "Pcs" }) }
    var purchaseDate by remember { mutableStateOf(initial.purchaseDate.ifBlank { GstEngine.localToday() }) }
    var purchasePriceText by remember { mutableStateOf(if (initial.purchasePrice > 0) trimDouble(initial.purchasePrice) else "") }
    var qtyPerUnitText by remember { mutableStateOf(if (initial.qtyRequiredPerUnit > 0) trimDouble(initial.qtyRequiredPerUnit) else "1.0") }
    var supplierName by remember { mutableStateOf(initial.supplierName) }
    var notes by remember { mutableStateOf(initial.notes) }

    var supplierDropdownExpanded by remember { mutableStateOf(false) }

    val matchingSuppliers = remember(supplierName, suppliers) {
        if (supplierName.isBlank()) suppliers.take(6)
        else suppliers.filter {
            it.name.contains(supplierName.trim(), ignoreCase = true) ||
                it.phone.contains(supplierName.trim(), ignoreCase = true)
        }.take(8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (initial.id.isBlank()) "Add Raw Material" else "Edit Raw Material", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Final Manufactured Product Dropdown
                if (products.isNotEmpty()) {
                    val currentSelectedProd = products.firstOrNull { it.id == finalProductId }
                    DropdownSelector(
                        label = "Final / Manufactured Product *",
                        selectedLabel = currentSelectedProd?.name ?: finalProductName.ifBlank { "Select Final Product" },
                        options = products.map { it.id to it.name },
                        onSelect = { pid ->
                            finalProductId = pid
                            finalProductName = products.firstOrNull { it.id == pid }?.name.orEmpty()
                        }
                    )
                } else {
                    OutlinedTextField(
                        value = finalProductName,
                        onValueChange = { finalProductName = it },
                        label = { Text("Final Product Name *") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Raw Material Name
                OutlinedTextField(
                    value = rawMaterialName,
                    onValueChange = { rawMaterialName = it },
                    label = { Text("Raw Material Name *", maxLines = 1) },
                    placeholder = { Text("e.g. Brass Cylinder, Steel Spring...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("raw_material_name_input")
                )

                // Item Code & Current Stock
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = itemCode,
                        onValueChange = { itemCode = it.uppercase() },
                        label = { Text("Item Code *", maxLines = 1) },
                        placeholder = { Text("e.g. RM-102") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it },
                        label = { Text("Stock Qty *", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Unit & Purchase Price
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownSelector(
                        label = "Unit",
                        selectedLabel = unit,
                        options = GstEngine.DEFAULT_UNITS.map { it to it },
                        onSelect = { unit = it },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purchasePriceText,
                        onValueChange = { purchasePriceText = it },
                        label = { Text("Purchase Price", maxLines = 1) },
                        placeholder = { Text("₹ 0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Qty Required per 1 Final Product & Purchase Date
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyPerUnitText,
                        onValueChange = { qtyPerUnitText = it },
                        label = { Text("Qty Per Unit", maxLines = 1) },
                        placeholder = { Text("e.g. 1.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purchaseDate,
                        onValueChange = { purchaseDate = it },
                        label = { Text("Purchase Date", maxLines = 1) },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Supplier with Recommendations Dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = supplierName,
                        onValueChange = {
                            supplierName = it
                            supplierDropdownExpanded = true
                        },
                        label = { Text("Supplier Name (optional)", maxLines = 1) },
                        placeholder = { Text("Search or type supplier...") },
                        trailingIcon = {
                            if (suppliers.isNotEmpty()) {
                                IconButton(onClick = { supplierDropdownExpanded = !supplierDropdownExpanded }) {
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Show suppliers")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = supplierDropdownExpanded && matchingSuppliers.isNotEmpty(),
                        onDismissRequest = { supplierDropdownExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(0.85f).heightIn(max = 240.dp)
                    ) {
                        matchingSuppliers.forEach { sup ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(sup.name, fontWeight = FontWeight.Bold)
                                        if (sup.phone.isNotBlank() || sup.state.isNotBlank()) {
                                            Text(
                                                listOf(sup.phone, sup.state).filter { it.isNotBlank() }.joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    supplierName = sup.name
                                    supplierDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Specifications", maxLines = 1) },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (rawMaterialName.isNotBlank()) {
                        val parsedStock = stockText.toDoubleOrNull() ?: 0.0
                        val parsedPrice = purchasePriceText.toDoubleOrNull() ?: 0.0
                        val parsedQtyPer = qtyPerUnitText.toDoubleOrNull() ?: 1.0
                        onSave(
                            initial.copy(
                                id = initial.id.ifBlank { "rm_${UUID.randomUUID().toString().take(8)}" },
                                finalProductId = finalProductId,
                                finalProductName = finalProductName,
                                rawMaterialName = rawMaterialName.trim(),
                                itemCode = itemCode.trim(),
                                stock = parsedStock,
                                unit = unit,
                                purchaseDate = purchaseDate.trim(),
                                purchasePrice = parsedPrice,
                                qtyRequiredPerUnit = parsedQtyPer,
                                supplierName = supplierName.trim(),
                                notes = notes.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_raw_material_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun trimDouble(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(java.util.Locale.US, "%.2f", v)
