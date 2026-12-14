package com.example.gstbilling.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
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
import com.example.gstbilling.ui.components.CrmSegmentedPill
import com.example.gstbilling.ui.components.DropdownSelector
import com.example.gstbilling.ui.components.SectionCard
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.ui.theme.StatusPartial
import com.example.gstbilling.utils.CloudSyncManager
import java.util.UUID

@Composable
fun LoginGateScreen(viewModel: BillingViewModel) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val syncSettings by viewModel.syncSettings.collectAsStateWithLifecycle()

    val hasLocalAdminPassword = remember(users) {
        users.any { it.role == UserRole.ADMIN && it.passwordHash.isNotBlank() }
    }

    var selectedRole by remember { mutableStateOf(UserRole.ADMIN) }
    var offlineSetupMode by remember { mutableStateOf(false) }

    var ownerName by remember { mutableStateOf("Owner (Admin)") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var serverUrl by remember(syncSettings.serverUrl) { mutableStateOf(syncSettings.serverUrl) }
    var companyCode by remember(syncSettings.workspaceId) { mutableStateOf(syncSettings.workspaceId.uppercase()) }
    var showServerField by remember(syncSettings.serverUrl) { mutableStateOf(syncSettings.serverUrl.isBlank()) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val hasServerUrl = serverUrl.isNotBlank() &&
        CloudSyncManager.validateServerAndWorkspace(serverUrl, companyCode.ifBlank { "check01" }) == null

    val roleUsersOnDevice = remember(users, selectedRole) {
        users.filter { it.active && it.role == selectedRole && it.passwordHash.isNotBlank() }
    }

    CrmGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when (selectedRole) {
                                        UserRole.ADMIN -> Icons.Default.AdminPanelSettings
                                        UserRole.MANAGER -> Icons.Default.Security
                                        UserRole.USER -> Icons.Default.Person
                                    },
                                    contentDescription = "Company Sign-In",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile.businessName.takeIf { it.isNotBlank() && it != "My Business" }
                                    ?: "GST Billing CRM",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (offlineSetupMode) "Offline local business setup"
                                else "Sign in with your Company Code & credentials",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Role Selector: Admin | Manager | Staff
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Login As",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CrmSegmentedPill(
                                selected = selectedRole == UserRole.ADMIN,
                                label = "Admin",
                                onClick = {
                                    selectedRole = UserRole.ADMIN
                                    errorMsg = null
                                },
                                modifier = Modifier.weight(1f).testTag("login_role_admin")
                            )
                            CrmSegmentedPill(
                                selected = selectedRole == UserRole.MANAGER,
                                label = "Manager",
                                onClick = {
                                    selectedRole = UserRole.MANAGER
                                    offlineSetupMode = false
                                    errorMsg = null
                                },
                                modifier = Modifier.weight(1f).testTag("login_role_manager")
                            )
                            CrmSegmentedPill(
                                selected = selectedRole == UserRole.USER,
                                label = "Staff",
                                onClick = {
                                    selectedRole = UserRole.USER
                                    offlineSetupMode = false
                                    errorMsg = null
                                },
                                modifier = Modifier.weight(1f).testTag("login_role_staff")
                            )
                        }
                    }

                    if (offlineSetupMode && selectedRole == UserRole.ADMIN && !hasLocalAdminPassword) {
                        // ---- Offline Local Setup (Optional) ----
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it; errorMsg = null },
                            label = { Text("Owner / Admin Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("setup_admin_name")
                        )
                        OutlinedTextField(
                            value = username.ifBlank { "admin" },
                            onValueChange = { username = it.replace(" ", "").lowercase(); errorMsg = null },
                            label = { Text("Admin Username") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("setup_admin_username")
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; errorMsg = null },
                            label = { Text("Create Admin Password (min 4 chars) *") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("setup_admin_password")
                        )
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; errorMsg = null },
                            label = { Text("Confirm Password *") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("setup_admin_confirm_password")
                        )

                        errorMsg?.takeIf { it.isNotBlank() }?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusOverdue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                val chosenUser = username.ifBlank { "admin" }.trim().lowercase()
                                if (password.length < 4) {
                                    errorMsg = "Password must be at least 4 characters"
                                    return@Button
                                }
                                if (password != confirmPassword) {
                                    errorMsg = "Passwords do not match"
                                    return@Button
                                }
                                isLoading = true
                                errorMsg = null
                                viewModel.setupFirstTimeAdmin(ownerName, chosenUser, password) { res ->
                                    isLoading = false
                                    res.onFailure { errorMsg = it.message ?: "Setup failed" }
                                        .onSuccess {
                                            password = ""
                                            confirmPassword = ""
                                        }
                                }
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("setup_admin_submit_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("Create Local Admin")
                        }

                        TextButton(
                            onClick = { offlineSetupMode = false; errorMsg = null },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Back to Company Cloud Login")
                        }
                    } else {
                        // ---- Standard Commercial Company Login (Admin / Manager / Staff) ----

                        // Compact Server Status or Admin Panel URL field
                        if (hasServerUrl && !showServerField) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StatusPaid.copy(alpha = 0.11f),
                                border = BorderStroke(1.dp, StatusPaid.copy(alpha = 0.32f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.CloudDone,
                                            contentDescription = "Cloud Server Ready",
                                            tint = StatusPaid,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = serverUrl.removePrefix("https://").removePrefix("http://").substringBefore("/"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = StatusPaid,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { showServerField = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("Server", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { raw ->
                                    errorMsg = null
                                    val decoded = CloudSyncManager.decodeTeamLinkCode(raw)
                                    if (decoded != null) {
                                        serverUrl = decoded.first
                                        companyCode = decoded.second.uppercase()
                                        showServerField = false
                                    } else {
                                        serverUrl = raw.trim()
                                    }
                                },
                                label = { Text("SQL Admin Panel URL *") },
                                placeholder = { Text("https://yourdomain.com/gst-admin/sync.php") },
                                singleLine = true,
                                trailingIcon = if (hasServerUrl) {
                                    {
                                        TextButton(onClick = { showServerField = false }) {
                                            Text("Done", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                } else null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("login_server_url_input")
                            )
                        }

                        // Company Code input (multi-company commercial identifier)
                        OutlinedTextField(
                            value = companyCode,
                            onValueChange = { raw ->
                                errorMsg = null
                                val decoded = CloudSyncManager.decodeTeamLinkCode(raw)
                                if (decoded != null) {
                                    serverUrl = decoded.first
                                    companyCode = decoded.second.uppercase()
                                    showServerField = false
                                } else {
                                    companyCode = raw.replace(" ", "").uppercase()
                                }
                            },
                            label = { Text("Company Code *") },
                            placeholder = { Text("e.g. APEX01") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("login_workspace_id_input")
                        )

                        // Quick saved account pills for this device (if already signed in before)
                        if (roleUsersOnDevice.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                roleUsersOnDevice.take(3).forEach { u ->
                                    val chosen = u.username.equals(username, ignoreCase = true)
                                    FilterChip(
                                        selected = chosen,
                                        onClick = {
                                            username = u.username
                                            errorMsg = null
                                        },
                                        shape = RoundedCornerShape(50),
                                        label = {
                                            Text(
                                                u.displayName.substringBefore(" "),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it.replace(" ", "").lowercase(); errorMsg = null },
                            label = {
                                Text(
                                    when (selectedRole) {
                                        UserRole.ADMIN -> "Admin Username *"
                                        UserRole.MANAGER -> "Manager Username *"
                                        UserRole.USER -> "Staff Username *"
                                    }
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("login_username_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; errorMsg = null },
                            label = { Text("Password *") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                        )

                        errorMsg?.takeIf { it.isNotBlank() }?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusOverdue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                val cleanUser = username.trim().lowercase()
                                val cleanCode = companyCode.trim().lowercase()
                                if (cleanUser.isBlank() || password.isBlank()) {
                                    errorMsg = "Enter both Username and Password"
                                    return@Button
                                }
                                val normalizedServer = CloudSyncManager.normalizeServerUrl(serverUrl)
                                val hasValidCloud = normalizedServer.isNotBlank() && cleanCode.isNotBlank() &&
                                    CloudSyncManager.validateServerAndWorkspace(normalizedServer, cleanCode) == null
                                val localMatchExists = users.any {
                                    it.username.equals(cleanUser, ignoreCase = true) && it.passwordHash.isNotBlank()
                                }

                                isLoading = true
                                errorMsg = null

                                if (hasValidCloud) {
                                    viewModel.loginWithCloud(
                                        serverUrl = normalizedServer,
                                        workspaceId = cleanCode,
                                        username = cleanUser,
                                        password = password,
                                        expectedRole = selectedRole
                                    ) { cloudRes ->
                                        if (cloudRes.isSuccess) {
                                            isLoading = false
                                            password = ""
                                        } else {
                                            val errText = cloudRes.exceptionOrNull()?.message.orEmpty()
                                            val networkFailure = errText.contains("Cannot reach", ignoreCase = true)
                                            if (networkFailure && localMatchExists) {
                                                viewModel.login(cleanUser, password, selectedRole) { localRes ->
                                                    isLoading = false
                                                    localRes.onSuccess { password = "" }
                                                        .onFailure { errorMsg = it.message ?: errText }
                                                }
                                            } else {
                                                isLoading = false
                                                errorMsg = errText.ifBlank { "Sign-in failed" }
                                            }
                                        }
                                    }
                                } else if (localMatchExists && normalizedServer.isBlank()) {
                                    viewModel.login(cleanUser, password, selectedRole) { localRes ->
                                        isLoading = false
                                        localRes.onSuccess { password = "" }
                                            .onFailure { errorMsg = it.message ?: "Invalid credentials" }
                                    }
                                } else {
                                    isLoading = false
                                    errorMsg = CloudSyncManager.validateServerAndWorkspace(normalizedServer, cleanCode)
                                        ?: "Enter your SQL Admin Panel URL and Company Code"
                                    if (normalizedServer.isBlank()) showServerField = true
                                }
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("login_submit_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                when (selectedRole) {
                                    UserRole.ADMIN -> if (isLoading) "Signing in & syncing..." else "Sign In as Admin"
                                    UserRole.MANAGER -> if (isLoading) "Signing in & syncing..." else "Sign In as Manager"
                                    UserRole.USER -> if (isLoading) "Signing in & syncing..." else "Sign In as Staff"
                                }
                            )
                        }

                        if (selectedRole == UserRole.ADMIN && !hasLocalAdminPassword) {
                            TextButton(
                                onClick = { offlineSetupMode = true; errorMsg = null },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    "Use offline without server (Local Admin Setup)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeamUsersScreen(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val users by viewModel.users.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val syncSettings by viewModel.syncSettings.collectAsStateWithLifecycle()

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
    val staffCount = users.count { it.role != UserRole.ADMIN && it.active }
    val anyPasswordProtected = users.any { it.passwordHash.isNotBlank() }
    val teamLinkCode = remember(syncSettings.serverUrl, syncSettings.workspaceId) {
        CloudSyncManager.encodeTeamLinkCode(syncSettings.serverUrl, syncSettings.workspaceId)
    }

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

        // Company Code & Team Multi-Device Sync Invite Card
        item {
            val displayCompanyCode = syncSettings.workspaceId.trim().uppercase()
            SectionCard(
                title = "Company Code & Team Login",
                subtitle = if (displayCompanyCode.isNotBlank() && syncSettings.serverUrl.isNotBlank())
                    "Share this Company Code with your Manager & Staff. They open the app, enter this Company Code + their Username & Password, and all bills sync automatically."
                else
                    "Connect your SQL Admin Panel in Settings & Sync so Manager & Staff phones can log in with your Company Code and sync all bills."
            ) {
                if (displayCompanyCode.isNotBlank() && syncSettings.serverUrl.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "COMPANY CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                            Text(
                                text = displayCompanyCode,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Company Code", displayCompanyCode))
                                viewModel.notify("Company Code $displayCompanyCode copied!")
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("copy_team_link_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Code")
                        }
                        Button(
                            onClick = {
                                val inviteText = buildString {
                                    appendLine("GST Billing App — Team Login Details")
                                    appendLine("1. Open the app and choose Manager or Staff.")
                                    appendLine("2. Company Code: $displayCompanyCode")
                                    if (syncSettings.serverUrl.isNotBlank()) {
                                        appendLine("3. Server URL (if asked): ${CloudSyncManager.normalizeServerUrl(syncSettings.serverUrl)}")
                                    }
                                    appendLine("4. Sign in with the Username & Password given by Admin.")
                                }
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, inviteText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Team Login"))
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(44.dp).testTag("share_team_link_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Invite")
                        }
                    }
                } else {
                    Text(
                        text = "Tip: Create your company & staff users in your SQL Web Admin Panel — every account syncs straight to the mobile app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    label = {
                        Text(
                            if (isNew || initialUser.passwordHash.isBlank()) "Set Password (min 4 chars) *"
                            else "New Password (leave blank to keep)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("user_editor_password")
                )

                Text("Account Role", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CrmSegmentedPill(
                        selected = role == UserRole.USER,
                        label = "Staff",
                        onClick = {
                            role = UserRole.USER
                            perms = UserPermissions.defaultStaff()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CrmSegmentedPill(
                        selected = role == UserRole.MANAGER,
                        label = "Manager",
                        onClick = {
                            role = UserRole.MANAGER
                            perms = UserPermissions.defaultManager()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CrmSegmentedPill(
                        selected = role == UserRole.ADMIN,
                        label = "Owner",
                        onClick = {
                            role = UserRole.ADMIN
                            perms = UserPermissions.fullAdmin()
                        },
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
            val passwordRequiredMissing = (isNew || initialUser.passwordHash.isBlank()) && password.trim().length < 4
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
                enabled = username.trim().length >= 3 && !passwordRequiredMissing,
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
