package com.example.gstbilling.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.gstbilling.domain.UserPermissions
import com.example.gstbilling.domain.UserRole
import com.example.gstbilling.ui.components.CrmGlassBackdrop
import com.example.gstbilling.ui.components.CrmPillBadge
import com.example.gstbilling.ui.screens.*
import com.example.gstbilling.ui.theme.StatusOverdue
import com.example.gstbilling.ui.theme.StatusPaid
import com.example.gstbilling.utils.LogoUtils
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes
@Serializable object RouteDashboard
@Serializable object RouteNewInvoice
@Serializable object RouteNonGstSales
@Serializable object RouteExportInvoice
@Serializable object RouteClients
@Serializable object RouteProducts
@Serializable object RouteRawMaterials
@Serializable object RoutePurchases
@Serializable object RouteExpenses
@Serializable object RouteReceipts
@Serializable object RouteCashBook
@Serializable object RouteRecurring
@Serializable object RouteGstReturns
@Serializable object RouteReports
@Serializable object RouteIncomeTax
@Serializable object RouteTeamUsers
@Serializable object RouteSettings

private data class NavDestination(
    val route: Any,
    val routeClassName: String,
    val label: String,
    val icon: ImageVector,
    val group: String
)

private val ALL_DESTINATIONS = listOf(
    NavDestination(RouteDashboard, "RouteDashboard", "Dashboard", Icons.Default.Home, "CRM Billing"),
    NavDestination(RouteNewInvoice, "RouteNewInvoice", "New Invoice", Icons.Default.AddCircleOutline, "CRM Billing"),
    NavDestination(RouteNonGstSales, "RouteNonGstSales", "Non-GST Sales", Icons.Default.ReceiptLong, "CRM Billing"),
    NavDestination(RouteExportInvoice, "RouteExportInvoice", "Export Invoice", Icons.Default.FlightTakeoff, "CRM Billing"),
    NavDestination(RouteClients, "RouteClients", "Clients", Icons.Default.People, "CRM Billing"),
    NavDestination(RouteProducts, "RouteProducts", "Products", Icons.Default.Inventory2, "CRM Billing"),
    NavDestination(RouteRawMaterials, "RouteRawMaterials", "Raw Materials", Icons.Default.Build, "CRM Billing"),
    NavDestination(RoutePurchases, "RoutePurchases", "Purchases", Icons.Default.ShoppingCart, "Money & Books"),
    NavDestination(RouteExpenses, "RouteExpenses", "Expenses", Icons.Default.AccountBalanceWallet, "Money & Books"),
    NavDestination(RouteReceipts, "RouteReceipts", "Receipts", Icons.Default.Receipt, "Money & Books"),
    NavDestination(RouteCashBook, "RouteCashBook", "Cash & Bank", Icons.Default.AccountBalance, "Money & Books"),
    NavDestination(RouteRecurring, "RouteRecurring", "Recurring", Icons.Default.Autorenew, "Money & Books"),
    NavDestination(RouteGstReturns, "RouteGstReturns", "GST", Icons.Default.MenuBook, "Tax & Reports"),
    NavDestination(RouteReports, "RouteReports", "Reports", Icons.Default.BarChart, "Tax & Reports"),
    NavDestination(RouteIncomeTax, "RouteIncomeTax", "Income Tax", Icons.Default.Calculate, "Tax & Reports"),
    NavDestination(RouteTeamUsers, "RouteTeamUsers", "Team & Users", Icons.Default.AdminPanelSettings, "Workspace"),
    NavDestination(RouteSettings, "RouteSettings", "Settings & Sync", Icons.Default.Settings, "Workspace")
)

private fun isDestinationAllowed(route: Any, perms: UserPermissions, isAdmin: Boolean): Boolean = when (route) {
    RouteDashboard -> true
    RouteNewInvoice -> perms.canCreateBills
    RouteNonGstSales -> perms.canCreateBills || perms.canEditBills
    RouteExportInvoice -> perms.canViewExportInvoices
    RouteClients, RouteProducts, RouteRawMaterials -> perms.canManageClientsProducts
    RoutePurchases, RouteExpenses -> perms.canManagePurchasesExpenses
    RouteReceipts, RouteRecurring -> perms.canCreateBills || perms.canEditBills
    RouteCashBook -> perms.canViewCashAndBank
    RouteGstReturns, RouteReports -> perms.canViewGstAndReports
    RouteIncomeTax -> perms.canViewProfitAndLoss
    RouteTeamUsers -> isAdmin
    RouteSettings -> isAdmin || perms.canManageSettings
    else -> true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GstBillingAppShell(viewModel: BillingViewModel) {
    val authGateState by viewModel.authGateState.collectAsStateWithLifecycle()
    when (authGateState) {
        AuthGateState.LOADING -> {
            CrmGlassBackdrop {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return
        }
        AuthGateState.LOGGED_OUT -> {
            LoginGateScreen(viewModel)
            return
        }
        AuthGateState.LOGGED_IN -> Unit
    }

    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val attention by viewModel.attention.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val perms by viewModel.currentPermissions.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val syncSettings by viewModel.syncSettings.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    var showAttentionDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    val allowedDestinations = remember(perms, isAdmin) {
        ALL_DESTINATIONS.filter { isDestinationAllowed(it.route, perms, isAdmin) }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = backStackEntry?.destination?.route
    val currentDest = ALL_DESTINATIONS.firstOrNull { currentRouteName?.contains(it.routeClassName, ignoreCase = true) == true } ?: ALL_DESTINATIONS[0]
    val isInvoiceEditor = currentDest.route == RouteNewInvoice

    fun navigateTo(route: Any) {
        if (!isDestinationAllowed(route, perms, isAdmin)) {
            viewModel.notify("Restricted: Admin permission required")
            return
        }
        if (route == RouteNewInvoice) {
            viewModel.startNewInvoice {
                navController.navigate(RouteNewInvoice) { launchSingleTop = true }
            }
        } else {
            navController.navigate(route) {
                popUpTo(RouteDashboard) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                modifier = Modifier.widthIn(max = 308.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp)
                ) {
                    // Brand CRM Header (with optional Business Logo)
                    val drawerLogo = remember(activeProfile.logoBase64) { LogoUtils.decodeBase64ToBitmap(activeProfile.logoBase64) }
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (drawerLogo != null) {
                            Image(
                                bitmap = drawerLogo.asImageBitmap(),
                                contentDescription = "Business Logo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile.businessName.ifBlank { "GST Billing CRM" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeProfile.gstin.ifBlank { "Cloud CRM & Accounting" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Active User Pill inside Drawer
                    currentUser?.let { u ->
                        Surface(
                            onClick = {
                                scope.launch { drawerState.close() }
                                showAccountSheet = true
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("@${u.username} • Tap to switch", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                CrmPillBadge(
                                    text = when (u.role) {
                                        UserRole.ADMIN -> "Admin"
                                        UserRole.MANAGER -> "Manager"
                                        UserRole.USER -> "Staff"
                                    },
                                    containerColor = when (u.role) {
                                        UserRole.ADMIN -> MaterialTheme.colorScheme.primary
                                        UserRole.MANAGER -> MaterialTheme.colorScheme.secondaryContainer
                                        UserRole.USER -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    contentColor = when (u.role) {
                                        UserRole.ADMIN -> MaterialTheme.colorScheme.onPrimary
                                        UserRole.MANAGER -> MaterialTheme.colorScheme.onSecondaryContainer
                                        UserRole.USER -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    val grouped = allowedDestinations.groupBy { it.group }
                    grouped.forEach { (groupName, items) ->
                        Text(
                            text = groupName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp)
                        )
                        items.forEach { dest ->
                            val selected = currentDest.route == dest.route
                            NavigationDrawerItem(
                                icon = { Icon(dest.icon, contentDescription = null) },
                                label = { Text(dest.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                                selected = selected,
                                shape = RoundedCornerShape(50),
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    navigateTo(dest.route)
                                },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }
                    }
                }
            }
        }
    ) {
        CrmGlassBackdrop {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                            scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        ),
                        title = {
                            Column {
                                Text(
                                    text = currentDest.label,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(activeProfile.businessName.ifBlank { "CRM Workspace" })
                                        currentUser?.let { append(" • ${if (it.role == UserRole.ADMIN) "Admin" else it.displayName}") }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        navigationIcon = {
                            if (isInvoiceEditor) {
                                IconButton(onClick = { navController.popBackStack() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
                                }
                            } else {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(Icons.Default.Menu, contentDescription = "Open navigation menu")
                                }
                            }
                        },
                        actions = {
                            // Live Cloud Sync Pill Button
                            if (syncSettings.enabled) {
                                IconButton(
                                    onClick = { viewModel.syncNow(pushLocal = true) },
                                    modifier = Modifier.testTag("topbar_sync_button")
                                ) {
                                    Icon(
                                        imageVector = when {
                                            syncStatus.isSyncing -> Icons.Default.Sync
                                            syncStatus.lastSuccess == false -> Icons.Default.CloudOff
                                            else -> Icons.Default.CloudDone
                                        },
                                        contentDescription = "Cloud sync now",
                                        tint = when {
                                            syncStatus.lastSuccess == true -> StatusPaid
                                            syncStatus.lastSuccess == false -> StatusOverdue
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            }
                            IconButton(onClick = { showAttentionDialog = true }) {
                                BadgedBox(
                                    badge = {
                                        if (attention.total > 0) {
                                            Badge { Text(attention.total.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                }
                            }
                            IconButton(
                                onClick = { viewModel.toggleDarkMode() },
                                modifier = Modifier.testTag("toggle_theme_button")
                            ) {
                                Icon(
                                    if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle dark mode"
                                )
                            }
                            // Account / Switch User pill avatar
                            IconButton(
                                onClick = { showAccountSheet = true },
                                modifier = Modifier.testTag("topbar_account_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = (currentUser?.displayName?.firstOrNull() ?: 'A').uppercase(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isInvoiceEditor && perms.canCreateBills) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = { navigateTo(RouteNewInvoice) },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 6.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .height(52.dp)
                                    .fillMaxWidth(0.78f)
                                    .testTag("bottom_new_invoice_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Default.AddCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "New Invoice",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = RouteDashboard
                    ) {
                        composable<RouteDashboard> {
                            DashboardScreen(
                                viewModel = viewModel,
                                onNewInvoice = { navigateTo(RouteNewInvoice) },
                                onEditBill = { bill ->
                                    viewModel.editExistingBill(bill) {
                                        navController.navigate(RouteNewInvoice) { launchSingleTop = true }
                                    }
                                }
                            )
                        }
                        composable<RouteNewInvoice> {
                            InvoiceEditorScreen(
                                viewModel = viewModel,
                                onDone = { navController.popBackStack() }
                            )
                        }
                        composable<RouteNonGstSales> {
                            NonGstSalesScreen(
                                viewModel = viewModel,
                                onCreateNonGstSale = {
                                    viewModel.startNewNonGstInvoice {
                                        navController.navigate(RouteNewInvoice) { launchSingleTop = true }
                                    }
                                },
                                onEditBill = { bill ->
                                    viewModel.editExistingBill(bill) {
                                        navController.navigate(RouteNewInvoice) { launchSingleTop = true }
                                    }
                                }
                            )
                        }
                        composable<RouteExportInvoice> {
                            ExportInvoiceScreen(
                                viewModel = viewModel,
                                onCreateExportInvoice = {
                                    viewModel.startNewExportInvoice {
                                        navController.navigate(RouteNewInvoice) { launchSingleTop = true }
                                    }
                                },
                                onEditBill = { bill ->
                                    viewModel.editExistingBill(bill) {
                                        navController.navigate(RouteNewInvoice) { launchSingleTop = true }
                                    }
                                }
                            )
                        }
                        composable<RouteClients> {
                            ClientsScreen(
                                viewModel = viewModel,
                                onNewInvoiceForClient = { client ->
                                    viewModel.startNewInvoice(prefillClient = client) {
                                        navController.navigate(RouteNewInvoice) { launchSingleTop = true }
                                    }
                                }
                            )
                        }
                        composable<RouteProducts> { ProductsScreen(viewModel) }
                        composable<RouteRawMaterials> { RawMaterialsScreen(viewModel) }
                        composable<RoutePurchases> { PurchasesScreen(viewModel) }
                        composable<RouteExpenses> { ExpensesScreen(viewModel) }
                        composable<RouteReceipts> { ReceiptsScreen(viewModel) }
                        composable<RouteCashBook> {
                            if (perms.canViewCashAndBank) {
                                CashBookScreen(viewModel)
                            } else {
                                RestrictedAccessCard("Cash & Bank access is disabled for your user role.")
                            }
                        }
                        composable<RouteRecurring> { RecurringScreen(viewModel) }
                        composable<RouteGstReturns> { GstReturnsScreen(viewModel) }
                        composable<RouteReports> { ReportsScreen(viewModel) }
                        composable<RouteIncomeTax> {
                            if (perms.canViewProfitAndLoss) {
                                IncomeTaxScreen(viewModel)
                            } else {
                                RestrictedAccessCard("Profit & Loss / Income Tax access is disabled for your user role.")
                            }
                        }
                        composable<RouteTeamUsers> { TeamUsersScreen(viewModel) }
                        composable<RouteSettings> {
                            if (isAdmin || perms.canManageSettings) {
                                SettingsScreen(viewModel)
                            } else {
                                RestrictedAccessCard("Business Settings & Cloud Sync are restricted to Administrators.")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountSheet) {
        AlertDialog(
            onDismissRequest = { showAccountSheet = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Active Account", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    currentUser?.let { u ->
                        Text("${u.displayName} (@${u.username})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        CrmPillBadge(
                            text = if (u.role == UserRole.ADMIN) "Administrator • Full Access" else "Staff User • Custom Permissions",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (syncSettings.enabled) {
                        Text(
                            "Cloud Sync: ${syncStatus.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isAdmin) {
                        FilledTonalButton(
                            onClick = {
                                showAccountSheet = false
                                navigateTo(RouteTeamUsers)
                            },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Manage Team")
                        }
                    }
                    Button(
                        onClick = {
                            showAccountSheet = false
                            viewModel.switchUserLock()
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Switch User")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountSheet = false }) { Text("Close") }
            }
        )
    }

    if (showAttentionDialog) {
        AlertDialog(
            onDismissRequest = { showAttentionDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Attention & Reminders") },
            text = {
                if (attention.total == 0) {
                    Text("Everything is up to date! No overdue invoices, low-stock alerts, or pending recurring bills.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (attention.overdueCount > 0) {
                            Text("• ${attention.overdueCount} overdue invoice(s) awaiting payment.")
                        }
                        if (attention.lowStockCount > 0) {
                            Text("• ${attention.lowStockCount} product(s) at or below low-stock threshold.")
                        }
                        if (attention.recurringDueCount > 0) {
                            Text("• ${attention.recurringDueCount} recurring invoice(s) ready to generate.")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAttentionDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun RestrictedAccessCard(message: String) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = StatusOverdue, modifier = Modifier.size(40.dp))
                Text("Access Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
