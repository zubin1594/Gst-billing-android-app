package com.example.gstbilling.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import com.example.gstbilling.domain.BillThemeColor
import com.example.gstbilling.domain.BusinessProfile
import com.example.gstbilling.domain.CloudSyncSettings
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.InvoiceNumberSettings
import com.example.gstbilling.domain.InvoiceType
import com.example.gstbilling.domain.StockAlertSettings
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.CrmPillBadge
import com.example.gstbilling.ui.components.DropdownSelector
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.CloudSyncManager
import com.example.gstbilling.utils.InvoicePdfGenerator
import com.example.gstbilling.utils.LogoUtils
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val allProfiles by viewModel.profiles.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val numSettings by viewModel.numberSettings.collectAsStateWithLifecycle()
    val stockSettings by viewModel.stockAlertSettings.collectAsStateWithLifecycle()
    val syncSettings by viewModel.syncSettings.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    var draftProfile by remember(
        profile.id,
        profile.businessName,
        profile.gstin,
        profile.logoBase64,
        profile.signatureBase64,
        profile.billThemeColor,
        profile.bankOpeningBalance
    ) { mutableStateOf(profile) }
    var bankOpeningText by remember(profile.id, profile.bankOpeningBalance) {
        mutableStateOf(if (profile.bankOpeningBalance == 0.0) "" else profile.bankOpeningBalance.toString())
    }
    var draftNum by remember(numSettings) { mutableStateOf(numSettings) }
    var draftStock by remember(stockSettings) { mutableStateOf(stockSettings) }
    var draftSync by remember(syncSettings.serverUrl, syncSettings.workspaceId, syncSettings.apiKey, syncSettings.enabled, syncSettings.autoSyncOnChanges) {
        mutableStateOf(syncSettings)
    }
    var showNewBusinessDialog by remember { mutableStateOf(false) }

    val logoBitmap = remember(draftProfile.logoBase64) {
        LogoUtils.decodeBase64ToBitmap(draftProfile.logoBase64)
    }
    val signatureBitmap = remember(draftProfile.signatureBase64) {
        LogoUtils.decodeBase64ToBitmap(draftProfile.signatureBase64)
    }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val encoded = LogoUtils.encodeUriToBase64(context, uri)
            if (encoded != null) {
                draftProfile = draftProfile.copy(logoBase64 = encoded)
                viewModel.saveProfile(draftProfile)
            } else {
                viewModel.notify("Could not load selected logo image")
            }
        }
    }

    val signaturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val encoded = LogoUtils.encodeUriToBase64(context, uri)
            if (encoded != null) {
                draftProfile = draftProfile.copy(signatureBase64 = encoded)
                viewModel.saveProfile(draftProfile)
            } else {
                viewModel.notify("Could not load selected signature image")
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.importBackupJson(raw)
            }.onFailure { viewModel.notify("Could not read backup file") }
        }
    }

    val decoded = remember(draftProfile.gstin) { GstEngine.decodeGstin(draftProfile.gstin) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Multi-Business Profile Switcher
        item {
            SectionCard(
                title = "Business Profiles (${allProfiles.size})",
                subtitle = "Keep separate books for multiple companies / GSTINs",
                trailing = {
                    TextButton(onClick = { showNewBusinessDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            ) {
                allProfiles.forEach { bp ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bp.businessName.ifBlank { "Default Business" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(bp.gstin.ifBlank { bp.state.ifBlank { "No GSTIN yet" } }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (bp.id == profile.id) {
                            AssistChip(onClick = {}, label = { Text("Active") })
                        } else {
                            Row {
                                TextButton(onClick = { viewModel.switchProfile(bp.id) }) { Text("Switch") }
                                if (allProfiles.size > 1) {
                                    IconButton(onClick = { viewModel.deleteProfile(bp.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete profile", tint = StatusOverdue)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Business Details Form
        item {
            SectionCard(title = "Business Logo, Details & Bank Info") {
                // Business Logo Picker (Zero-permission Android Photo Picker)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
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
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Storefront,
                                        contentDescription = "Default logo placeholder",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Business Logo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Shown on invoices, receipts, and exported PDF reports.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        logoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("pick_business_logo_button")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (logoBitmap == null) "Add Logo" else "Change")
                                }
                                if (logoBitmap != null) {
                                    TextButton(
                                        onClick = {
                                            draftProfile = draftProfile.copy(logoBase64 = "")
                                            viewModel.saveProfile(draftProfile)
                                        }
                                    ) {
                                        Text("Remove", color = StatusOverdue)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draftProfile.businessName,
                    onValueChange = { draftProfile = draftProfile.copy(businessName = it) },
                    label = { Text("Business / Trade Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_business_name")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftProfile.gstin,
                    onValueChange = { raw ->
                        val clean = raw.uppercase().take(15)
                        val dec = GstEngine.decodeGstin(clean)
                        draftProfile = draftProfile.copy(
                            gstin = clean,
                            state = if (dec.stateName.isNotEmpty()) dec.stateName else draftProfile.state,
                            pan = if (dec.pan.isNotEmpty()) dec.pan else draftProfile.pan
                        )
                    },
                    label = { Text("GSTIN (15 chars)") },
                    supportingText = {
                        if (draftProfile.gstin.isNotBlank()) {
                            Text(
                                if (decoded.valid) "Valid GSTIN • ${decoded.stateName}" else "Invalid GSTIN format",
                                color = if (decoded.valid) StatusPaid else StatusOverdue
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                DropdownSelector(
                    label = "Business State *",
                    selectedLabel = draftProfile.state.ifBlank { "Select State" },
                    options = GstEngine.INDIAN_STATES.map { it to it },
                    onSelect = { draftProfile = draftProfile.copy(state = it) }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftProfile.address,
                    onValueChange = { draftProfile = draftProfile.copy(address = it) },
                    label = { Text("Business Address") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftProfile.phone,
                        onValueChange = { draftProfile = draftProfile.copy(phone = it) },
                        label = { Text("Phone") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draftProfile.email,
                        onValueChange = { draftProfile = draftProfile.copy(email = it) },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Bank & UPI Details (Printed on Invoices)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = draftProfile.bankName,
                    onValueChange = { draftProfile = draftProfile.copy(bankName = it) },
                    label = { Text("Bank Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftProfile.accountNumber,
                        onValueChange = { draftProfile = draftProfile.copy(accountNumber = it) },
                        label = { Text("Account Number") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draftProfile.ifsc,
                        onValueChange = { draftProfile = draftProfile.copy(ifsc = it.uppercase()) },
                        label = { Text("IFSC Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftProfile.upiId,
                    onValueChange = { draftProfile = draftProfile.copy(upiId = it) },
                    label = { Text("UPI ID (Auto-syncs QR on every Bill PDF)") },
                    placeholder = { Text("e.g. business@upi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bankOpeningText,
                    onValueChange = { raw ->
                        bankOpeningText = raw
                        draftProfile = draftProfile.copy(bankOpeningBalance = raw.toDoubleOrNull() ?: 0.0)
                    },
                    label = { Text("Bank Opening Balance (₹)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bank_opening_balance_input")
                )
                Spacer(Modifier.height(10.dp))
                Text("Export Credentials (For Export Invoices)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftProfile.lutArn,
                        onValueChange = { draftProfile = draftProfile.copy(lutArn = it.uppercase()) },
                        label = { Text("LUT ARN") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draftProfile.iecCode,
                        onValueChange = { draftProfile = draftProfile.copy(iecCode = it.uppercase()) },
                        label = { Text("IEC Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftProfile.adCode,
                        onValueChange = { draftProfile = draftProfile.copy(adCode = it.uppercase()) },
                        label = { Text("AD Bank Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draftProfile.swiftCode,
                        onValueChange = { draftProfile = draftProfile.copy(swiftCode = it.uppercase()) },
                        label = { Text("SWIFT / BIC Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Owner Signature Upload (automatically printed on Invoices, Proformas, Challans, Receipts)
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(86.dp).height(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                if (signatureBitmap != null) {
                                    Image(
                                        bitmap = signatureBitmap.asImageBitmap(),
                                        contentDescription = "Owner Signature",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Signature placeholder",
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Owner Signature", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Auto-printed above Authorized Signatory on Final Bills, Proformas, Estimates & Challans.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        signaturePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("pick_owner_signature_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (signatureBitmap == null) "Upload Signature" else "Change")
                                }
                                if (signatureBitmap != null) {
                                    TextButton(
                                        onClick = {
                                            draftProfile = draftProfile.copy(signatureBase64 = "")
                                            viewModel.saveProfile(draftProfile)
                                        }
                                    ) { Text("Remove", color = StatusOverdue) }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.saveProfile(draftProfile) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_profile_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Business Profile")
                }
            }
        }

        // Bill PDF Theme Color Selector
        item {
            SectionCard(
                title = "Bill PDF Theme Color",
                subtitle = "Choose header & table accent color for Tax Invoices, Proformas, Estimates, Challans & Receipts."
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BillThemeColor.entries.forEach { themeColor ->
                        val selected = draftProfile.billThemeColor.equals(themeColor.key, ignoreCase = true)
                        val swatchColor = Color(android.graphics.Color.parseColor(themeColor.primaryHex))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) swatchColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) swatchColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .clickable {
                                    draftProfile = draftProfile.copy(billThemeColor = themeColor.key)
                                    viewModel.saveProfile(draftProfile)
                                }
                                .testTag("bill_theme_${themeColor.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Selected theme",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    themeColor.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Invoice Numbering Settings (including separate Non-GST Prefix)
        item {
            SectionCard(title = "Invoice & Non-GST Numbering") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftNum.brandPrefix,
                        onValueChange = { draftNum = draftNum.copy(brandPrefix = it.uppercase()) },
                        label = { Text("GST Prefix (blank = INV)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draftNum.startNumber.toString(),
                        onValueChange = { draftNum = draftNum.copy(startNumber = it.toIntOrNull()?.coerceAtLeast(1) ?: 1) },
                        label = { Text("Start From") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftNum.nonGstPrefix,
                    onValueChange = { draftNum = draftNum.copy(nonGstPrefix = it.uppercase()) },
                    label = { Text("Non-GST Bill Prefix (e.g. NGST, CASH, BILL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("non_gst_prefix_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Include Financial Year (e.g. 2026-27)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = draftNum.showFinYear, onCheckedChange = { draftNum = draftNum.copy(showFinYear = it) })
                }
                Text(
                    "GST Preview: ${GstEngine.formatDocNumber(draftNum, "INV", draftNum.startNumber)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Non-GST Preview: ${GstEngine.formatDocNumber(draftNum, InvoiceType.NON_GST_SALE.prefix, 1)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = StatusPaid
                )
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = { viewModel.saveNumberSettings(draftNum) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Numbering") }
            }
        }

        // Appearance & Alerts
        item {
            SectionCard(title = "Appearance & Stock Alerts") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dark Mode", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = darkMode,
                        onCheckedChange = { viewModel.setDarkMode(it) },
                        modifier = Modifier.testTag("settings_dark_mode_switch")
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Low-Stock Alerts", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = draftStock.enabled,
                        onCheckedChange = {
                            draftStock = draftStock.copy(enabled = it)
                            viewModel.saveStockAlertSettings(draftStock)
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = draftStock.threshold.toString(),
                    onValueChange = {
                        val t = it.toIntOrNull()?.coerceAtLeast(0) ?: 5
                        draftStock = draftStock.copy(threshold = t)
                        viewModel.saveStockAlertSettings(draftStock)
                    },
                    label = { Text("Low-Stock Alert Threshold") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Cloud Sync (Self-Hosted Multi-User Sync)
        item {
            SectionCard(
                title = "Cloud Sync (Multi-User Hosting)",
                subtitle = "Automatically sync bills, proformas, exports, packing lists, purchases, clients & team users across all devices using your own cloud hosting.",
                trailing = {
                    CrmPillBadge(
                        text = when {
                            syncStatus.isSyncing -> "Syncing..."
                            draftSync.enabled && syncStatus.lastSuccess == true -> "Synced"
                            draftSync.enabled && syncStatus.lastSuccess == false -> "Error"
                            draftSync.enabled -> "Enabled"
                            else -> "Off"
                        },
                        containerColor = when {
                            syncStatus.lastSuccess == true -> StatusPaid.copy(alpha = 0.16f)
                            syncStatus.lastSuccess == false -> StatusOverdue.copy(alpha = 0.16f)
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = when {
                            syncStatus.lastSuccess == true -> StatusPaid
                            syncStatus.lastSuccess == false -> StatusOverdue
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Cloud Sync", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            syncStatus.message.ifBlank { "Connect your PHP or Node.js sync server" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = draftSync.enabled,
                        onCheckedChange = {
                            draftSync = draftSync.copy(enabled = it)
                            viewModel.saveCloudSyncSettings(draftSync)
                        },
                        modifier = Modifier.testTag("settings_cloud_sync_switch")
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draftSync.serverUrl,
                    onValueChange = { draftSync = draftSync.copy(serverUrl = it.trim()) },
                    label = { Text("SQL Admin Panel Server URL *") },
                    placeholder = { Text("https://yourdomain.com/gst-admin/sync.php") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_sync_url_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftSync.workspaceId,
                        onValueChange = { draftSync = draftSync.copy(workspaceId = it.replace(" ", "").lowercase()) },
                        label = { Text("Company Code *") },
                        placeholder = { Text("APEX01") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("cloud_sync_workspace_input")
                    )
                    OutlinedTextField(
                        value = draftSync.apiKey,
                        onValueChange = { draftSync = draftSync.copy(apiKey = it.trim()) },
                        label = { Text("Session Token / Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("cloud_sync_key_input")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-sync whenever any user modifies data", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(
                        checked = draftSync.autoSyncOnChanges,
                        onCheckedChange = { draftSync = draftSync.copy(autoSyncOnChanges = it) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { viewModel.saveCloudSyncSettings(draftSync) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("save_cloud_sync_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Config")
                    }
                    Button(
                        onClick = {
                            viewModel.saveCloudSyncSettings(draftSync.copy(enabled = true))
                            draftSync = draftSync.copy(enabled = true)
                            viewModel.syncNow(pushLocal = true)
                        },
                        enabled = !syncStatus.isSyncing,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("sync_now_button")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (syncStatus.isSyncing) "Syncing..." else "Sync Now")
                    }
                }
                val linkCode = remember(draftSync.serverUrl, draftSync.workspaceId) {
                    CloudSyncManager.encodeTeamLinkCode(draftSync.serverUrl, draftSync.workspaceId)
                }
                if (linkCode.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Link Manager & Staff Phones (No Secret Key Exposed)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Team Link Code", linkCode))
                                viewModel.notify("Team Link Code copied!")
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("settings_copy_team_link")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Link Code")
                        }
                        FilledTonalButton(
                            onClick = {
                                val inviteText = "GST Billing App — Team Login Code:\n$linkCode\n\nOpen app -> choose Manager or Staff -> paste this code -> sign in with your Username & Password."
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, inviteText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Team Link Code"))
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("settings_share_team_link")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share Invite")
                        }
                    }
                }
            }
        }

        // Backup & Restore
        item {
            SectionCard(
                title = "Data Backup & Restore (Offline JSON)",
                subtitle = "Export or restore a local JSON snapshot of all invoices, clients, products, purchases, expenses, and users."
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            scope.launch {
                                val jsonStr = viewModel.exportBackupJson()
                                InvoicePdfGenerator.writeAndShareTextFile(
                                    context,
                                    "GST_Billing_Backup_${GstEngine.localToday()}.json",
                                    jsonStr
                                )
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_backup_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("import_backup_button")
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { viewModel.loadSampleBusinessData() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("load_sample_data_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Load Starter / Sample Business Data")
                }
            }
        }
    }

    if (showNewBusinessDialog) {
        var newName by remember { mutableStateOf("") }
        var newGstin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewBusinessDialog = false },
            title = { Text("Add Business Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Business Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newGstin, onValueChange = { newGstin = it.uppercase().take(15) }, label = { Text("GSTIN (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank()) {
                        val dec = GstEngine.decodeGstin(newGstin)
                        viewModel.saveProfile(
                            BusinessProfile(
                                id = "",
                                businessName = newName.trim(),
                                gstin = newGstin.trim(),
                                state = dec.stateName,
                                pan = dec.pan,
                                isActive = true
                            )
                        )
                        showNewBusinessDialog = false
                    }
                }) { Text("Create & Switch") }
            },
            dismissButton = { TextButton(onClick = { showNewBusinessDialog = false }) { Text("Cancel") } }
        )
    }
}
