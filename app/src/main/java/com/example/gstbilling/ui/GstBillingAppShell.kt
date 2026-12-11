package com.example.gstbilling.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import com.example.gstbilling.ui.screens.*
import com.example.gstbilling.utils.LogoUtils
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes
@Serializable object RouteDashboard
@Serializable object RouteNewInvoice
@Serializable object RouteExportInvoice
@Serializable object RouteClients
@Serializable object RouteProducts
@Serializable object RoutePurchases
@Serializable object RouteExpenses
@Serializable object RouteReceipts
@Serializable object RouteCashBook
@Serializable object RouteRecurring
@Serializable object RouteGstReturns
@Serializable object RouteReports
@Serializable object RouteIncomeTax
@Serializable object RouteSettings

private data class NavDestination(
    val route: Any,
    val routeClassName: String,
    val label: String,
    val icon: ImageVector,
    val group: String
)

private val ALL_DESTINATIONS = listOf(
    NavDestination(RouteDashboard, RouteDashboard::class.qualifiedName!!, "Dashboard", Icons.Default.Home, "Billing"),
    NavDestination(RouteNewInvoice, RouteNewInvoice::class.qualifiedName!!, "New Invoice", Icons.Default.AddCircleOutline, "Billing"),
    NavDestination(RouteExportInvoice, RouteExportInvoice::class.qualifiedName!!, "Export Invoice", Icons.Default.FlightTakeoff, "Billing"),
    NavDestination(RouteClients, RouteClients::class.qualifiedName!!, "Clients", Icons.Default.People, "Billing"),
    NavDestination(RouteProducts, RouteProducts::class.qualifiedName!!, "Products", Icons.Default.Inventory2, "Billing"),
    NavDestination(RoutePurchases, RoutePurchases::class.qualifiedName!!, "Purchases", Icons.Default.ShoppingCart, "Money & Books"),
    NavDestination(RouteExpenses, RouteExpenses::class.qualifiedName!!, "Expenses", Icons.Default.AccountBalanceWallet, "Money & Books"),
    NavDestination(RouteReceipts, RouteReceipts::class.qualifiedName!!, "Receipts", Icons.Default.Receipt, "Money & Books"),
    NavDestination(RouteCashBook, RouteCashBook::class.qualifiedName!!, "Cash & Bank", Icons.Default.AccountBalance, "Money & Books"),
    NavDestination(RouteRecurring, RouteRecurring::class.qualifiedName!!, "Recurring", Icons.Default.Autorenew, "Money & Books"),
    NavDestination(RouteGstReturns, RouteGstReturns::class.qualifiedName!!, "GST", Icons.Default.MenuBook, "Tax & Reports"),
    NavDestination(RouteReports, RouteReports::class.qualifiedName!!, "Reports", Icons.Default.BarChart, "Tax & Reports"),
    NavDestination(RouteIncomeTax, RouteIncomeTax::class.qualifiedName!!, "Income Tax", Icons.Default.Calculate, "Tax & Reports"),
    NavDestination(RouteSettings, RouteSettings::class.qualifiedName!!, "Settings", Icons.Default.Settings, "System")
)

private val BOTTOM_DESTINATIONS = listOf(
    ALL_DESTINATIONS[0],  // Dashboard
    ALL_DESTINATIONS[2],  // Export Invoice
    ALL_DESTINATIONS[5],  // Purchases
    ALL_DESTINATIONS[10], // GST
    ALL_DESTINATIONS[11]  // Reports
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GstBillingAppShell(viewModel: BillingViewModel) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val attention by viewModel.attention.collectAsStateWithLifecycle()
    var showAttentionDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = backStackEntry?.destination?.route
    val currentDest = ALL_DESTINATIONS.firstOrNull { currentRouteName?.contains(it.routeClassName) == true } ?: ALL_DESTINATIONS[0]
    val isInvoiceEditor = currentDest.route == RouteNewInvoice

    fun navigateTo(route: Any) {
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
            ModalDrawerSheet(modifier = Modifier.widthIn(max = 300.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp)
                ) {
                    // Brand Header (with optional Business Logo)
                    val drawerLogo = remember(activeProfile.logoBase64) { LogoUtils.decodeBase64ToBitmap(activeProfile.logoBase64) }
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (drawerLogo != null) {
                            Image(
                                bitmap = drawerLogo.asImageBitmap(),
                                contentDescription = "Business Logo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile.businessName.ifBlank { "GST Billing" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeProfile.gstin.ifBlank { "Offline GST Billing & Books" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

                    val grouped = ALL_DESTINATIONS.groupBy { it.group }
                    grouped.forEach { (groupName, items) ->
                        Text(
                            text = groupName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                        items.forEach { dest ->
                            val selected = currentDest.route == dest.route
                            NavigationDrawerItem(
                                icon = { Icon(dest.icon, contentDescription = null) },
                                label = { Text(dest.label) },
                                selected = selected,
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
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = currentDest.label,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeProfile.businessName.isNotBlank()) {
                                Text(
                                    text = activeProfile.businessName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
                        IconButton(
                            onClick = { navigateTo(RouteSettings) },
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )
            },
            bottomBar = {
                if (!isInvoiceEditor) {
                    NavigationBar {
                        BOTTOM_DESTINATIONS.forEach { dest ->
                            val selected = currentDest.route == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentDest.route == RouteDashboard) {
                    ExtendedFloatingActionButton(
                        onClick = { navigateTo(RouteNewInvoice) },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("New Invoice") },
                        modifier = Modifier.testTag("fab_new_invoice")
                    )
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
                    composable<RoutePurchases> { PurchasesScreen(viewModel) }
                    composable<RouteExpenses> { ExpensesScreen(viewModel) }
                    composable<RouteReceipts> { ReceiptsScreen(viewModel) }
                    composable<RouteCashBook> { CashBookScreen(viewModel) }
                    composable<RouteRecurring> { RecurringScreen(viewModel) }
                    composable<RouteGstReturns> { GstReturnsScreen(viewModel) }
                    composable<RouteReports> { ReportsScreen(viewModel) }
                    composable<RouteIncomeTax> { IncomeTaxScreen(viewModel) }
                    composable<RouteSettings> { SettingsScreen(viewModel) }
                }
            }
        }
    }

    if (showAttentionDialog) {
        AlertDialog(
            onDismissRequest = { showAttentionDialog = false },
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
