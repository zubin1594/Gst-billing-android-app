package com.example.gstbilling.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import com.example.gstbilling.domain.BillDocument
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.PackingBoxItem
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import java.util.UUID

val PACKAGE_TYPES = listOf("Box", "Bag", "Carton", "Pallet", "Crate", "Drum")

@Composable
fun PackingListEditorContent(
    packingList: List<PackingBoxItem>,
    onChange: (List<PackingBoxItem>) -> Unit,
    onExportPackingPdf: (() -> Unit)? = null
) {
    val totalPackages = packingList.size
    val totalNet = GstEngine.r2(packingList.sumOf { it.netWeightKg })
    val totalGross = GstEngine.r2(packingList.sumOf { it.grossWeightKg })

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Live Weight & Box Summary Strip
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Total Boxes/Bags", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$totalPackages", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Net Weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${trimNum(totalNet)} kg", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Gross Weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${trimNum(totalGross)} kg", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StatusPaid)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val nextIndex = packingList.size + 1
                    onChange(
                        packingList + PackingBoxItem(
                            id = "pkg_${UUID.randomUUID().toString().take(6)}",
                            boxNumber = "Box #$nextIndex",
                            packageType = "Box",
                            quantity = 1.0
                        )
                    )
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_packing_box_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Box / Bag")
            }
            if (onExportPackingPdf != null && packingList.isNotEmpty()) {
                OutlinedButton(
                    onClick = onExportPackingPdf,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("export_packing_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Packing PDF")
                }
            }
        }

        if (packingList.isEmpty()) {
            Text(
                "No boxes or bags added yet. Tap \"Add Box / Bag\" to record box numbers, contents, and individual net/gross weights.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            packingList.forEachIndexed { idx, box ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CrmPillBadge(
                                text = box.boxNumber.ifBlank { "Package #${idx + 1}" },
                                icon = Icons.Default.Inventory2
                            )
                            IconButton(
                                onClick = { onChange(packingList.filterIndexed { i, _ -> i != idx }) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove box", tint = StatusOverdue)
                            }
                        }

                        // Package type selector pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PACKAGE_TYPES.forEach { pType ->
                                FilterChip(
                                    selected = box.packageType == pType,
                                    onClick = {
                                        val updated = box.copy(
                                            packageType = pType,
                                            boxNumber = if (box.boxNumber.startsWith("Box #") || box.boxNumber.startsWith("Bag #") || box.boxNumber.startsWith("Carton #") || box.boxNumber.isBlank()) "$pType #${idx + 1}" else box.boxNumber
                                        )
                                        onChange(packingList.mapIndexed { i, b -> if (i == idx) updated else b })
                                    },
                                    shape = RoundedCornerShape(50),
                                    label = { Text(pType) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = box.boxNumber,
                                onValueChange = { v ->
                                    onChange(packingList.mapIndexed { i, b -> if (i == idx) b.copy(boxNumber = v) else b })
                                },
                                label = { Text("Box / Bag No *") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (box.quantity == 0.0) "" else trimNum(box.quantity),
                                onValueChange = { v ->
                                    onChange(packingList.mapIndexed { i, b -> if (i == idx) b.copy(quantity = v.toDoubleOrNull() ?: 0.0) else b })
                                },
                                label = { Text("Qty") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(0.65f)
                            )
                        }

                        OutlinedTextField(
                            value = box.itemDescription,
                            onValueChange = { v ->
                                onChange(packingList.mapIndexed { i, b -> if (i == idx) b.copy(itemDescription = v) else b })
                            },
                            label = { Text("Contents / Item Description") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = if (box.netWeightKg == 0.0) "" else trimNum(box.netWeightKg),
                                onValueChange = { v ->
                                    onChange(packingList.mapIndexed { i, b -> if (i == idx) b.copy(netWeightKg = v.toDoubleOrNull() ?: 0.0) else b })
                                },
                                label = { Text("Net Wt (kg)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (box.grossWeightKg == 0.0) "" else trimNum(box.grossWeightKg),
                                onValueChange = { v ->
                                    onChange(packingList.mapIndexed { i, b -> if (i == idx) b.copy(grossWeightKg = v.toDoubleOrNull() ?: 0.0) else b })
                                },
                                label = { Text("Gross Wt (kg)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = box.dimensions,
                            onValueChange = { v ->
                                onChange(packingList.mapIndexed { i, b -> if (i == idx) b.copy(dimensions = v) else b })
                            },
                            label = { Text("Dimensions L×W×H cm (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PackingListModalDialog(
    bill: BillDocument,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: (BillDocument) -> Unit,
    onExportPdf: (BillDocument) -> Unit
) {
    var boxes by remember(bill.id, bill.packingList) { mutableStateOf(bill.packingList) }

    fun buildUpdatedBill(): BillDocument {
        val totalNet = GstEngine.r2(boxes.sumOf { it.netWeightKg })
        val totalGross = GstEngine.r2(boxes.sumOf { it.grossWeightKg })
        return bill.copy(
            packingList = boxes,
            orderDetails = bill.orderDetails.copy(
                totalPackages = if (boxes.isNotEmpty()) "${boxes.size} Pkg(s)" else bill.orderDetails.totalPackages,
                netWeight = if (totalNet > 0) "${trimNum(totalNet)} kg" else bill.orderDetails.netWeight,
                grossWeight = if (totalGross > 0) "${trimNum(totalGross)} kg" else bill.orderDetails.grossWeight
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text("Packing List", fontWeight = FontWeight.Bold)
                Text(
                    "${bill.invoiceNumber} • ${bill.clientName.ifBlank { "Overseas Buyer" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                PackingListEditorContent(
                    packingList = boxes,
                    onChange = { if (canEdit) boxes = it },
                    onExportPackingPdf = { onExportPdf(buildUpdatedBill()) }
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (boxes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val updated = buildUpdatedBill()
                            if (canEdit) onSave(updated)
                            onExportPdf(updated)
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("PDF")
                    }
                }
                if (canEdit) {
                    Button(
                        onClick = { onSave(buildUpdatedBill()) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("save_packing_list_button")
                    ) {
                        Text("Save List")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun trimNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format("%.2f", v)
