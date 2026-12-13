package com.example.gstbilling.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gstbilling.domain.AppUser
import com.example.gstbilling.domain.CommissionSlab
import com.example.gstbilling.domain.GstEngine
import com.example.gstbilling.domain.UserPermissions
import com.example.gstbilling.domain.UserRole
import com.example.gstbilling.ui.BillingViewModel
import com.example.gstbilling.ui.components.CrmGlassBackdrop
import com.example.gstbilling.ui.components.CrmPillBadge
import com.example.gstbilling.ui.components.DropdownSelector
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.ui.theme.StatusPartial
import java.util.UUID

@Composable
fun LoginGateScreen(viewModel: BillingViewModel) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val syncSettings by viewModel.syncSettings.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    var selectedUsername by remember(users) { mutableStateOf(users.firstOrNull { it.active }?.username ?: "admin") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedUser = users.firstOrNull { it.username.equals(selectedUsername, ignoreCase = true) }

    CrmGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Security,
                                    contentDescription = "Workspace Sign-In",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile.businessName.ifBlank { "CRM Billing Workspace" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Sign in with your Admin or Staff account",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Quick account chips
                    val activeUsers = users.filter { it.active }
                    if (activeUsers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Select Account",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                activeUsers.take(4).forEach { u ->
                                    val chosen = u.username.equals(selectedUsername, ignoreCase = true)
                                    FilterChip(
                                        selected = chosen,
                                        onClick = {
                                            selectedUsername = u.username
                                            errorMsg = null
                                        },
                                        shape = RoundedCornerShape(50),
                                        label = {
                                            Text(
                                                "${u.displayName.substringBefore(" ")} (${if (u.role == UserRole.ADMIN) "Admin" else "Staff"})",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = selectedUsername,
                        onValueChange = { selectedUsername = it; errorMsg = null },
                        label = { Text("Username") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("login_username_input")
                    )

                    if (selectedUser == null || selectedUser.passwordHash.isNotBlank()) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; errorMsg = null },
                            label = { Text("Password / PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = "No password set on '${selectedUser.username}' yet. Tap Sign In and set a password in Team & Users.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusOverdue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.login(selectedUsername, password) { res ->
                                res.onFailure { errorMsg = it.message ?: "Invalid credentials" }
                                    .onSuccess { password = "" }
                            }
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("login_submit_button")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign In to Workspace")
                    }

                    if (syncSettings.enabled) {
                        OutlinedButton(
                            onClick = { viewModel.syncNow(pushLocal = false) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (syncStatus.isSyncing) "Syncing team accounts..." else "Pull Team Accounts from Cloud")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeamUsersScreen(viewModel: BillingViewModel) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()

    val monthOptions = remember { GstEngine.getMonthOptions(12).map { it.value to it.label } }
    var selectedMonth by remember { mutableStateOf(monthOptions.firstOrNull()?.first ?: GstEngine.localToday().take(7)) }

    var editingUser by remember { mutableStateOf<AppUser?>(null) }
    var isCreating by remember { mutableStateOf(false) }

    if (!isAdmin) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            SectionCard(title = "Admin Access Only") {
                Text(
                    "Only Administrators can add or delete users and modify role permissions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val adminCount = users.count { it.role == UserRole.ADMIN && it.active }
    val staffCount = users.count { it.role == UserRole.USER && it.active }
    val anyPasswordProtected = users.any { it.passwordHash.isNotBlank() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header CRM Banner
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Team, Admins & Permissions",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Admins have full access. Control exactly what Staff users can create, delete, or view (e.g. hide Cash in Bank & Profit & Loss).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CrmPillBadge(
                            text = "$adminCount Admin${if (adminCount == 1) "" else "s"}",
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                        CrmPillBadge(
                            text = "$staffCount Staff User${if (staffCount == 1) "" else "s"}",
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                        CrmPillBadge(
                            text = if (anyPasswordProtected) "Password Lock Active" else "Set Password",
                            containerColor = if (anyPasswordProtected) StatusPaid.copy(alpha = 0.16f) else StatusPartial.copy(alpha = 0.18f),
                            contentColor = if (anyPasswordProtected) StatusPaid else StatusPartial
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                isCreating = true
                                editingUser = AppUser(
                                    id = "",
                                    displayName = "",
                                    username = "",
                                    role = UserRole.USER,
                                    permissions = UserPermissions.defaultStaff(),
                                    active = true
                                )
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(46.dp).testTag("add_team_user_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add User / Admin")
                        }
                        OutlinedButton(
                            onClick = { viewModel.switchUserLock() },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.height(46.dp).testTag("switch_account_button")
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Switch")
                        }
                    }
                }
            }
        }

        // Security tip if Admin hasn't set a password yet
        if (!anyPasswordProtected) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Tip: Edit your Owner (Admin) account below to set a password before adding Staff users so only Admins can unlock full financial data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Admin-Only Monthly Staff Commission Calculator (Net Sales excl. GST & Shipping)
        item {
            val monthLabel = monthOptions.firstOrNull { it.first == selectedMonth }?.second ?: selectedMonth
            val monthSalesBills = remember(bills, selectedMonth) {
                bills.filter { b ->
                    b.invoiceDate.startsWith(selectedMonth) && GstEngine.salesSign(b) != 0
                }
            }
            val commissionRows = remember(users, monthSalesBills) {
                // Commission rules strictly apply to staff created invoices only (No commission for Owner or Manager)
                users.filter { it.role == UserRole.USER }.map { u ->
                    val uBills = monthSalesBills.filter { b ->
                        (b.createdByUserId.isNotBlank() && b.createdByUserId == u.id) ||
                            (b.createdByUserId.isBlank() && b.createdByUserName.equals(u.displayName, ignoreCase = true))
                    }
                    val netSales = GstEngine.r2(
                        uBills.sumOf { b -> GstEngine.netSalesForCommission(b) }
                    ).coerceAtLeast(0.0)
                    val calc = GstEngine.computeStaffCommission(
                        netSales = netSales,
                        billCount = uBills.size,
                        slabs = u.commissionSlabs,
                        mode = u.commissionMode
                    )
                    u to calc
                }
            }
            val totalTeamNetSales = GstEngine.r2(commissionRows.sumOf { it.second.netSalesExclGstAndShipping })
            val totalTeamCommission = GstEngine.r2(commissionRows.sumOf { it.second.commissionAmount })

            SectionCard(
                title = "Monthly Staff Commission (Admin Only)",
                subtitle = "Calculated on Net Sales (excluding GST & shipping) using each staff member's slab rates."
            ) {
                DropdownSelector(
                    label = "Commission Month",
                    selectedLabel = monthLabel,
                    options = monthOptions,
                    onSelect = { selectedMonth = it }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Team Net Sales", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(GstEngine.formatCurrency(totalTeamNetSales), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Total Commission Payable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(GstEngine.formatCurrency(totalTeamCommission), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StatusPaid)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                commissionRows.forEach { (u, calc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${calc.billCount} bill(s) • Net Sales: ${GstEngine.formatCurrency(calc.netSalesExclGstAndShipping)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (u.commissionSlabs.isEmpty()) "No slabs set — tap user below to configure" else calc.matchedSlabLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (u.commissionSlabs.isEmpty()) StatusPartial else MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                GstEngine.formatCurrency(calc.commissionAmount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (calc.commissionAmount > 0) StatusPaid else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (calc.appliedPercent > 0) {
                                Text("${String.format("%.1f", calc.appliedPercent)}%", style = MaterialTheme.typography.labelSmall, color = StatusPaid)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        items(users, key = { it.id }) { user ->
            UserRowCard(
                user = user,
                isCurrent = user.id == currentUser?.id,
                canDelete = !(user.role == UserRole.ADMIN && adminCount <= 1) && user.id != currentUser?.id,
                onEdit = {
                    isCreating = false
                    editingUser = user
                },
                onDelete = { viewModel.deleteTeamUser(user.id) }
            )
        }
    }

    editingUser?.let { draftTarget ->
        UserEditorDialog(
            initialUser = draftTarget,
            isNew = isCreating,
            onDismiss = { editingUser = null },
            onSave = { updated, newPassword ->
                viewModel.saveTeamUser(updated, newPassword) { ok ->
                    if (ok) editingUser = null
                }
            }
        )
    }
}

@Composable
private fun UserRowCard(
    user: AppUser,
    isCurrent: Boolean,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val perms = user.effectivePermissions
    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
        border = BorderStroke(
            1.dp,
            if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("user_card_${user.username}")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = CircleShape,
                        color = if (user.role == UserRole.ADMIN) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (user.role == UserRole.ADMIN) Icons.Default.AdminPanelSettings else Icons.Default.People,
                                contentDescription = null,
                                tint = if (user.role == UserRole.ADMIN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isCurrent) {
                                CrmPillBadge(
                                    text = "You",
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        val aadharStr = if (user.aadharNumber.isNotBlank()) " • Aadhaar: ${user.aadharNumber}" else ""
                        Text(
                            "@${user.username} • ${if (user.passwordHash.isBlank()) "No password" else "Password set"}$aadharStr" +
                                if (!user.active) " • Disabled" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                CrmPillBadge(
                    text = user.role.label,
                    containerColor = when (user.role) {
                        UserRole.ADMIN -> MaterialTheme.colorScheme.primary
                        UserRole.MANAGER -> MaterialTheme.colorScheme.secondaryContainer
                        UserRole.USER -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when (user.role) {
                        UserRole.ADMIN -> MaterialTheme.colorScheme.onPrimary
                        UserRole.MANAGER -> MaterialTheme.colorScheme.onSecondaryContainer
                        UserRole.USER -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Permission summary pills
            if (user.role == UserRole.ADMIN) {
                Text(
                    "Full Admin Access: All billing, export, Cash & Bank, Profit & Loss, team & cloud sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusPaid,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val allowed = buildList {
                        if (perms.canCreateBills) add("Create Bills")
                        if (perms.canEditBills) add("Edit Bills")
                        if (perms.canDeleteBills) add("Delete Bills")
                        if (perms.canViewExportInvoices) add("Exports")
                        if (perms.canViewCashAndBank) add("Cash & Bank")
                        if (perms.canViewProfitAndLoss) add("P&L")
                        if (perms.canViewGstAndReports) add("Reports")
                    }
                    val hidden = buildList {
                        if (!perms.canDeleteBills) add("No Delete")
                        if (!perms.canViewCashAndBank) add("No Cash/Bank")
                        if (!perms.canViewProfitAndLoss) add("No P&L")
                        if (!perms.canManageSettings) add("No Settings")
                    }
                    Text(
                        "Allowed: ${if (allowed.isEmpty()) "View Only" else allowed.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (hidden.isNotEmpty()) {
                        Text(
                            "Restricted: ${hidden.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusOverdue
                        )
                    }
                }
            }

            if (user.commissionSlabs.isNotEmpty()) {
                val slabText = user.commissionSlabs.sortedBy { it.minAmount }.joinToString(" • ") { s ->
                    val maxStr = s.maxAmount?.let { "₹${it.toLong()}" } ?: "+"
                    "₹${s.minAmount.toLong()}–$maxStr: ${s.percent}%"
                }
                Text(
                    "Commission Slabs: $slabText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit, Permissions & Slabs")
                }
                if (canDelete) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = StatusOverdue)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }
        }
    }
}

@Composable
private fun UserEditorDialog(
    initialUser: AppUser,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (AppUser, String?) -> Unit
) {
    var displayName by remember(initialUser.id) { mutableStateOf(initialUser.displayName) }
    var username by remember(initialUser.id) { mutableStateOf(initialUser.username) }
    var aadharNumber by remember(initialUser.id) { mutableStateOf(initialUser.aadharNumber) }
    var password by remember(initialUser.id) { mutableStateOf("") }
    var role by remember(initialUser.id) { mutableStateOf(initialUser.role) }
    var active by remember(initialUser.id) { mutableStateOf(initialUser.active) }
    var perms by remember(initialUser.id) { mutableStateOf(initialUser.permissions) }
    var commissionMode by remember(initialUser.id) { mutableStateOf(initialUser.commissionMode.ifBlank { "flat_slab" }) }
    var slabs by remember(initialUser.id) { mutableStateOf(initialUser.commissionSlabs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                if (isNew) "Add Team Member / Manager" else "Edit ${initialUser.displayName}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("user_editor_name")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.replace(" ", "").lowercase() },
                    label = { Text("Username (login ID) *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("user_editor_username")
                )
                OutlinedTextField(
                    value = aadharNumber,
                    onValueChange = { clean -> aadharNumber = clean.filter { it.isDigit() }.take(12) },
                    label = { Text("Aadhaar Card Number (12 digits)") },
                    placeholder = { Text("e.g. 1234 5678 9012") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("user_editor_aadhar")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (initialUser.passwordHash.isBlank()) "Set Password / PIN" else "New Password (leave blank to keep)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("user_editor_password")
                )

                Text("Account Role", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = role == UserRole.USER,
                        onClick = {
                            role = UserRole.USER
                            perms = UserPermissions.defaultStaff()
                        },
                        shape = RoundedCornerShape(50),
                        label = { Text("Staff") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = role == UserRole.MANAGER,
                        onClick = {
                            role = UserRole.MANAGER
                            perms = UserPermissions.defaultManager()
                        },
                        shape = RoundedCornerShape(50),
                        label = { Text("Manager") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = role == UserRole.ADMIN,
                        onClick = {
                            role = UserRole.ADMIN
                            perms = UserPermissions.fullAdmin()
                        },
                        shape = RoundedCornerShape(50),
                        label = { Text("Owner/Admin") },
                        modifier = Modifier.weight(1f)
                    )
                }

                PermissionSwitchRow("Account Active", active) { active = it }

                // Sales Commission Slabs Section (Visible & Editable by Admin)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Commission Slabs (Net Sales)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            slabs = listOf(
                                CommissionSlab("s1", 0.0, 100000.0, 1.0),
                                CommissionSlab("s2", 100000.0, 250000.0, 2.0),
                                CommissionSlab("s3", 250000.0, null, 3.0)
                            )
                        }
                    ) { Text("Preset") }
                }
                Text(
                    "Monthly commission on Net Sales (excluding GST & shipping). Shown to Admins only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = commissionMode == "flat_slab",
                        onClick = { commissionMode = "flat_slab" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Flat Slab %") }
                    )
                    FilterChip(
                        selected = commissionMode == "tiered",
                        onClick = { commissionMode = "tiered" },
                        shape = RoundedCornerShape(50),
                        label = { Text("Tiered Progressive") }
                    )
                }

                slabs.forEachIndexed { idx, slab ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = if (slab.minAmount == 0.0) "0" else slab.minAmount.toLong().toString(),
                            onValueChange = { v ->
                                val list = slabs.toMutableList()
                                list[idx] = slab.copy(minAmount = v.toDoubleOrNull() ?: 0.0)
                                slabs = list
                            },
                            label = { Text("Min ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = slab.maxAmount?.toLong()?.toString().orEmpty(),
                            onValueChange = { v ->
                                val list = slabs.toMutableList()
                                list[idx] = slab.copy(maxAmount = v.toDoubleOrNull())
                                slabs = list
                            },
                            label = { Text("Max ₹") },
                            placeholder = { Text("∞") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = if (slab.percent == 0.0) "" else slab.percent.toString(),
                            onValueChange = { v ->
                                val list = slabs.toMutableList()
                                list[idx] = slab.copy(percent = v.toDoubleOrNull() ?: 0.0)
                                slabs = list
                            },
                            label = { Text("%") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.75f)
                        )
                        IconButton(onClick = { slabs = slabs.filterIndexed { i, _ -> i != idx } }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove slab", tint = StatusOverdue)
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        val lastMax = slabs.lastOrNull()?.maxAmount ?: 0.0
                        slabs = slabs + CommissionSlab(
                            id = "slab_${UUID.randomUUID().toString().take(6)}",
                            minAmount = lastMax,
                            maxAmount = null,
                            percent = 2.0
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().testTag("add_commission_slab_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Commission Slab")
                }

                if (role == UserRole.USER) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        "Granular Staff Permissions",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    PermissionSwitchRow("Create Bills & Proformas", perms.canCreateBills) { perms = perms.copy(canCreateBills = it) }
                    PermissionSwitchRow("Edit Bills & Record Payments", perms.canEditBills) { perms = perms.copy(canEditBills = it) }
                    PermissionSwitchRow("Delete / Trash Bills", perms.canDeleteBills) { perms = perms.copy(canDeleteBills = it) }
                    PermissionSwitchRow("Export Invoices & Packing Lists", perms.canViewExportInvoices) { perms = perms.copy(canViewExportInvoices = it) }
                    PermissionSwitchRow("Clients & Products / Stock", perms.canManageClientsProducts) { perms = perms.copy(canManageClientsProducts = it) }
                    PermissionSwitchRow("Purchases & Expenses", perms.canManagePurchasesExpenses) { perms = perms.copy(canManagePurchasesExpenses = it) }
                    PermissionSwitchRow("View Cash in Bank & Bank Statement", perms.canViewCashAndBank) { perms = perms.copy(canViewCashAndBank = it) }
                    PermissionSwitchRow("View Profit & Loss & Balance Sheet", perms.canViewProfitAndLoss) { perms = perms.copy(canViewProfitAndLoss = it) }
                    PermissionSwitchRow("GST Returns & General Reports", perms.canViewGstAndReports) { perms = perms.copy(canViewGstAndReports = it) }
                    PermissionSwitchRow("Manage Business Settings", perms.canManageSettings) { perms = perms.copy(canManageSettings = it) }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Text(
                            "Admins automatically have full access to all bills, deletions, Cash in Bank, Profit & Loss, team management, and Cloud Sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = initialUser.copy(
                        displayName = displayName.trim().ifBlank { username.trim() },
                        username = username.trim().lowercase(),
                        aadharNumber = aadharNumber.trim(),
                        role = role,
                        active = active,
                        permissions = when (role) {
                            UserRole.ADMIN -> UserPermissions.fullAdmin()
                            UserRole.MANAGER -> perms.copy(
                                canCreateBills = true,
                                canEditBills = true,
                                canDeleteBills = true,
                                canViewCashAndBank = true
                            )
                            UserRole.USER -> perms
                        },
                        commissionSlabs = if (role == UserRole.USER) slabs.sortedBy { it.minAmount } else emptyList(),
                        commissionMode = commissionMode
                    )
                    onSave(updated, password.takeIf { it.isNotBlank() })
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("save_team_user_button")
            ) {
                Text(if (isNew) "Create User" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PermissionSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
