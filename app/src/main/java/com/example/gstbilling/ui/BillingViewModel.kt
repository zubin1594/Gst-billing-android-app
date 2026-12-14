package com.example.gstbilling.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.gstbilling.data.repository.BillingRepository
import com.example.gstbilling.domain.*
import com.example.gstbilling.utils.CloudSyncManager
import com.example.gstbilling.utils.CloudSyncOutcome
import com.example.gstbilling.utils.CloudSyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AuthGateState {
    LOADING,
    LOGGED_OUT,
    LOGGED_IN
}

data class AttentionSummary(
    val overdueCount: Int = 0,
    val lowStockCount: Int = 0,
    val recurringDueCount: Int = 0
) {
    val total: Int get() = overdueCount + lowStockCount + recurringDueCount
}

class BillingViewModel(private val repo: BillingRepository) : ViewModel() {

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val safeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("BillingViewModel", "Unhandled ViewModel coroutine error", throwable)
        _snackbarMessage.tryEmit(throwable.message?.takeIf { it.isNotBlank() } ?: "Operation failed safely")
    }

    private fun launchSafe(block: suspend CoroutineScope.() -> Unit) {
        viewModelScope.launch(safeExceptionHandler, block = block)
    }

    private fun <T> Flow<T>.safeStateIn(initialValue: T): StateFlow<T> =
        catch { e -> Log.e("BillingViewModel", "Upstream Flow error", e) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initialValue)

    init {
        launchSafe {
            try {
                repo.ensureInitialized()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e("BillingViewModel", "Initialization error", t)
            }
        }
        // Fast background pull every 30s while app is open and cloud sync is enabled
        launchSafe {
            while (isActive) {
                delay(30_000L)
                try {
                    val cfg = syncSettings.value
                    if (cfg.enabled && cfg.apiKey.isNotBlank() && cfg.autoSyncOnChanges && !syncStatus.value.isSyncing) {
                        repo.syncWithCloud(pushLocal = false)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e("BillingViewModel", "Periodic cloud pull failed", t)
                }
            }
        }
        // Automatic full bidirectional cloud sync every 3 minutes across Admin, Manager & Staff
        launchSafe {
            while (isActive) {
                delay(3 * 60 * 1000L)
                try {
                    val cfg = syncSettings.value
                    if (cfg.enabled && cfg.apiKey.isNotBlank() && !syncStatus.value.isSyncing) {
                        repo.syncWithCloud(pushLocal = true)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e("BillingViewModel", "Periodic bidirectional sync failed", t)
                }
            }
        }
    }

    val darkMode: StateFlow<Boolean> = repo.darkModeFlow.safeStateIn(false)

    val profiles: StateFlow<List<BusinessProfile>> = repo.profilesFlow
        .safeStateIn(listOf(BusinessProfile()))

    val activeProfile: StateFlow<BusinessProfile> = repo.activeProfileFlow
        .safeStateIn(BusinessProfile())

    // ---- Users, Admins & Role-Based Permissions ----
    val users: StateFlow<List<AppUser>> = repo.usersFlow.safeStateIn(emptyList())

    val currentUser: StateFlow<AppUser?> = combine(users, repo.loggedInUserIdFlow) { list, id ->
        if (id.isNullOrBlank() || list.isEmpty()) null
        else list.firstOrNull { it.id == id && it.active }
    }.safeStateIn(null)

    val currentPermissions: StateFlow<UserPermissions> = currentUser.map { user ->
        user?.effectivePermissions ?: UserPermissions.defaultStaff()
    }.safeStateIn(UserPermissions.defaultStaff())

    val isAdmin: StateFlow<Boolean> = currentUser.map { user ->
        user?.role == UserRole.ADMIN
    }.safeStateIn(false)

    val authGateState: StateFlow<AuthGateState> = combine(users, repo.loggedInUserIdFlow) { list, id ->
        if (id.isNullOrBlank()) AuthGateState.LOGGED_OUT
        else if (list.isEmpty()) AuthGateState.LOADING
        else if (list.any { it.id == id && it.active }) AuthGateState.LOGGED_IN
        else AuthGateState.LOGGED_OUT
    }.safeStateIn(AuthGateState.LOADING)

    val requiresLogin: StateFlow<Boolean> = authGateState.map { it != AuthGateState.LOGGED_IN }
        .safeStateIn(true)

    // ---- Cloud Sync ----
    val syncSettings: StateFlow<CloudSyncSettings> = repo.cloudSyncSettingsFlow
        .safeStateIn(CloudSyncSettings())

    val syncStatus: StateFlow<CloudSyncStatus> = repo.syncStatusFlow

    val allBills: StateFlow<List<BillDocument>> = repo.billsFlow.safeStateIn(emptyList())

    val bills: StateFlow<List<BillDocument>> = combine(allBills, activeProfile) { list, prof ->
        list.filter { it.trashedAt == null && (it.profileId == prof.id || it.profileId.isBlank()) }
    }.safeStateIn(emptyList())

    val trashedBills: StateFlow<List<BillDocument>> = combine(allBills, activeProfile) { list, prof ->
        list.filter { it.trashedAt != null && (it.profileId == prof.id || it.profileId.isBlank()) }
    }.safeStateIn(emptyList())

    val clients: StateFlow<List<ClientRecord>> = repo.clientsFlow.safeStateIn(emptyList())

    val products: StateFlow<List<ProductRecord>> = repo.productsFlow.safeStateIn(emptyList())

    val purchases: StateFlow<List<PurchaseRecord>> = combine(repo.purchasesFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.safeStateIn(emptyList())

    val expenses: StateFlow<List<ExpenseRecord>> = combine(repo.expensesFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.safeStateIn(emptyList())

    val receipts: StateFlow<List<ReceiptRecord>> = combine(repo.receiptsFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.safeStateIn(emptyList())

    val recurring: StateFlow<List<RecurringTemplate>> = combine(repo.recurringFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.safeStateIn(emptyList())

    val rawMaterials: StateFlow<List<RawMaterialItem>> = repo.rawMaterialsFlow.safeStateIn(emptyList())

    val numberSettings: StateFlow<InvoiceNumberSettings> = repo.numberSettingsFlow
        .safeStateIn(InvoiceNumberSettings())

    val stockAlertSettings: StateFlow<StockAlertSettings> = repo.stockAlertSettingsFlow
        .safeStateIn(StockAlertSettings())

    // Unified Cash in Hand Book: manual cash entries + cash payments from invoices, expenses & purchases
    val cashBookEntries: StateFlow<List<CashBookEntry>> = combine(
        repo.manualCashEntriesFlow,
        bills,
        expenses,
        purchases,
        activeProfile
    ) { manual, billList, expList, purList, prof ->
        val ownManual = manual.filter {
            (it.profileId == prof.id || it.profileId.isBlank()) && it.account != "bank"
        }
        val fromBills = billList
            .filter { it.status != "cancelled" }
            .flatMap { b ->
                val fx = if (b.options.currency != "INR" && b.options.exchangeRate > 0) b.options.exchangeRate else 1.0
                b.payments.filter { GstEngine.isCashMode(it.mode) }.mapIndexed { idx, p ->
                    CashBookEntry(
                        id = "billpay_${b.id}_${p.id.ifBlank { idx.toString() }}_$idx",
                        profileId = prof.id,
                        date = p.date.ifBlank { b.invoiceDate },
                        type = "in",
                        amount = GstEngine.r2(p.amount * fx),
                        name = b.clientName.ifBlank { "Customer" },
                        category = "Bill ${b.invoiceNumber}",
                        note = p.note,
                        source = "invoice",
                        account = "cash",
                        readOnly = true,
                        createdAt = p.recordedAt
                    )
                }
            }
        val fromExpenses = expList
            .filter { GstEngine.isCashMode(it.paymentMode) && it.paymentStatus != "unpaid" }
            .map { e ->
                CashBookEntry(
                    id = "exppay_${e.id}",
                    profileId = prof.id,
                    date = e.date,
                    type = "out",
                    amount = if (e.paymentStatus == "partial" && e.paidAmount > 0) e.paidAmount else e.amount,
                    name = e.vendorName.ifBlank { e.description },
                    category = e.category,
                    note = e.note,
                    source = "expense",
                    account = "cash",
                    readOnly = true,
                    createdAt = e.createdAt
                )
            }
        val fromPurchases = purList
            .filter { GstEngine.isCashMode(it.paymentMode) && it.paymentStatus != "Unpaid" }
            .map { p ->
                CashBookEntry(
                    id = "purpay_${p.id}",
                    profileId = prof.id,
                    date = p.date,
                    type = "out",
                    amount = if (p.paymentStatus == "Partial" && p.paidAmount > 0) p.paidAmount else p.totalAmount,
                    name = p.supplierName,
                    category = "Purchase ${p.invoiceNumber}",
                    note = p.note,
                    source = "purchase",
                    account = "cash",
                    readOnly = true,
                    createdAt = p.createdAt
                )
            }
        (ownManual + fromBills + fromExpenses + fromPurchases)
            .distinctBy { it.id }
            .sortedWith(compareByDescending<CashBookEntry> { it.date }.thenByDescending { it.createdAt })
    }.safeStateIn(emptyList())

    // Unified Bank Book: Opening Balance + manual bank entries + Bank/UPI/Cheque/Card bill payments - bank expenses/salary/purchases
    val bankBookEntries: StateFlow<List<CashBookEntry>> = combine(
        repo.manualCashEntriesFlow,
        bills,
        expenses,
        purchases,
        activeProfile
    ) { manual, billList, expList, purList, prof ->
        val openingList = if (prof.bankOpeningBalance != 0.0) {
            listOf(
                CashBookEntry(
                    id = "bank_opening_${prof.id}",
                    profileId = prof.id,
                    date = "0000-01-01",
                    type = if (prof.bankOpeningBalance >= 0) "in" else "out",
                    amount = kotlin.math.abs(prof.bankOpeningBalance),
                    name = prof.bankName.ifBlank { "Bank Account" },
                    category = "Opening Balance",
                    note = "Configured in Business Settings",
                    source = "opening",
                    account = "bank",
                    readOnly = true,
                    createdAt = 0L
                )
            )
        } else emptyList()

        val ownManualBank = manual.filter {
            (it.profileId == prof.id || it.profileId.isBlank()) && it.account == "bank"
        }
        val fromBills = billList
            .filter { it.status != "cancelled" }
            .flatMap { b ->
                val fx = if (b.options.currency != "INR" && b.options.exchangeRate > 0) b.options.exchangeRate else 1.0
                b.payments.filter { GstEngine.isBankMode(it.mode) }.mapIndexed { idx, p ->
                    CashBookEntry(
                        id = "bank_bill_${b.id}_${p.id.ifBlank { idx.toString() }}_$idx",
                        profileId = prof.id,
                        date = p.date.ifBlank { b.invoiceDate },
                        type = "in",
                        amount = GstEngine.r2(p.amount * fx),
                        name = b.clientName.ifBlank { "Customer" },
                        category = "${GstEngine.paymentModeLabel(p.mode)} • ${b.invoiceNumber}",
                        note = p.note,
                        source = "invoice",
                        account = "bank",
                        readOnly = true,
                        createdAt = p.recordedAt
                    )
                }
            }
        val fromExpenses = expList
            .filter { GstEngine.isBankMode(it.paymentMode) && it.paymentStatus != "unpaid" }
            .map { e ->
                CashBookEntry(
                    id = "bank_exp_${e.id}",
                    profileId = prof.id,
                    date = e.date,
                    type = "out",
                    amount = if (e.paymentStatus == "partial" && e.paidAmount > 0) e.paidAmount else e.amount,
                    name = e.vendorName.ifBlank { e.description },
                    category = "${e.category} • ${GstEngine.paymentModeLabel(e.paymentMode)}",
                    note = e.note,
                    source = "expense",
                    account = "bank",
                    readOnly = true,
                    createdAt = e.createdAt
                )
            }
        val fromPurchases = purList
            .filter { GstEngine.isBankMode(it.paymentMode) && it.paymentStatus != "Unpaid" }
            .map { p ->
                CashBookEntry(
                    id = "bank_pur_${p.id}",
                    profileId = prof.id,
                    date = p.date,
                    type = "out",
                    amount = if (p.paymentStatus == "Partial" && p.paidAmount > 0) p.paidAmount else p.totalAmount,
                    name = p.supplierName,
                    category = "Purchase ${p.invoiceNumber} • ${GstEngine.paymentModeLabel(p.paymentMode)}",
                    note = p.note,
                    source = "purchase",
                    account = "bank",
                    readOnly = true,
                    createdAt = p.createdAt
                )
            }
        (ownManualBank + fromBills + fromExpenses + fromPurchases + openingList)
            .distinctBy { it.id }
            .sortedWith(compareByDescending<CashBookEntry> { it.date }.thenByDescending { it.createdAt })
    }.safeStateIn(emptyList())

    val cashBalance: StateFlow<Double> = cashBookEntries.map { list ->
        GstEngine.r2(list.sumOf { if (it.type == "in") it.amount else -it.amount })
    }.safeStateIn(0.0)

    val bankBalance: StateFlow<Double> = bankBookEntries.map { list ->
        GstEngine.r2(list.sumOf { if (it.type == "in") it.amount else -it.amount })
    }.safeStateIn(0.0)

    val attention: StateFlow<AttentionSummary> = combine(bills, products, recurring, stockAlertSettings) { bList, pList, rList, stockCfg ->
        val overdue = bList.count { it.status == "overdue" }
        val lowStock = if (stockCfg.enabled) {
            pList.count { it.kind != "service" && it.stock != null && it.stock <= stockCfg.threshold }
        } else 0
        val today = GstEngine.localToday()
        val recDue = rList.count { it.active && it.nextDate.isNotBlank() && it.nextDate <= today }
        AttentionSummary(overdue, lowStock, recDue)
    }.safeStateIn(AttentionSummary())

    // Draft / Editing Bill for InvoiceEditorScreen
    private val _editingBill = MutableStateFlow<BillDocument?>(null)
    val editingBill: StateFlow<BillDocument?> = _editingBill.asStateFlow()

    fun notify(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    private fun requirePermission(allowed: Boolean, actionLabel: String): Boolean {
        if (!allowed) {
            notify("Permission denied: Admin access required to $actionLabel")
            return false
        }
        return true
    }

    // ---- Auth & Team User Actions ----
    fun setupFirstTimeAdmin(
        displayName: String,
        username: String,
        password: String,
        onResult: (Result<AppUser>) -> Unit = {}
    ) {
        launchSafe {
            val result = repo.setupFirstTimeAdmin(displayName, username, password)
            result.onSuccess { user ->
                notify("Welcome ${user.displayName}! Admin workspace ready.")
            }.onFailure { err ->
                notify(err.message ?: "Admin setup failed")
            }
            onResult(result)
        }
    }

    fun login(
        username: String,
        password: String,
        expectedRole: UserRole? = null,
        onResult: (Result<AppUser>) -> Unit = {}
    ) {
        launchSafe {
            val result = repo.authenticateUser(username, password, expectedRole)
            result.onSuccess { user ->
                notify("Signed in as ${user.displayName} (${user.role.label})")
                if (syncSettings.value.enabled && syncSettings.value.apiKey.isNotBlank()) {
                    repo.syncWithCloud(pushLocal = false)
                }
            }.onFailure { err ->
                notify(err.message ?: "Sign-in failed")
            }
            onResult(result)
        }
    }

    fun loginWithCloud(
        serverUrl: String,
        workspaceId: String,
        username: String,
        password: String,
        expectedRole: UserRole,
        onResult: (Result<AppUser>) -> Unit = {}
    ) {
        launchSafe {
            val result = repo.loginWithCloudServer(
                serverUrl = serverUrl,
                workspaceId = workspaceId,
                username = username,
                plainPassword = password,
                expectedRole = expectedRole
            )
            result.onSuccess { user ->
                notify("Connected & signed in as ${user.displayName} (${user.role.label})")
            }.onFailure { err ->
                notify(err.message ?: "Cloud sign-in failed")
            }
            onResult(result)
        }
    }

    fun generateTeamLinkCode(): String {
        val cfg = syncSettings.value
        return CloudSyncManager.encodeTeamLinkCode(cfg.serverUrl, cfg.workspaceId)
    }

    fun switchUserLock() {
        launchSafe {
            repo.logoutCurrentUser()
            notify("Signed out — choose Admin, Manager, or Staff to sign in")
        }
    }

    fun saveTeamUser(user: AppUser, newPassword: String? = null, onDone: (Boolean) -> Unit = {}) {
        if (!requirePermission(isAdmin.value, "manage team users")) {
            onDone(false)
            return
        }
        launchSafe {
            repo.saveUser(user, newPassword)
                .onSuccess { saved ->
                    notify("Saved ${saved.displayName} (${saved.role.label})")
                    onDone(true)
                }
                .onFailure { err ->
                    notify(err.message ?: "Could not save user")
                    onDone(false)
                }
        }
    }

    fun deleteTeamUser(userId: String) {
        if (!requirePermission(isAdmin.value, "delete team users")) return
        launchSafe {
            repo.deleteUser(userId)
                .onSuccess { notify("User removed") }
                .onFailure { err -> notify(err.message ?: "Could not delete user") }
        }
    }

    // ---- Cloud Sync Actions ----
    fun saveCloudSyncSettings(settings: CloudSyncSettings) {
        if (!requirePermission(isAdmin.value || currentPermissions.value.canManageSettings, "configure cloud sync")) return
        launchSafe {
            repo.saveCloudSyncSettings(settings)
            notify(if (settings.enabled) "Cloud sync settings saved" else "Cloud sync paused")
        }
    }

    fun syncNow(pushLocal: Boolean = true) {
        launchSafe {
            when (val res = repo.syncWithCloud(pushLocal = pushLocal)) {
                is CloudSyncOutcome.Success -> notify(res.message)
                is CloudSyncOutcome.Error -> notify(res.reason)
            }
        }
    }

    fun toggleDarkMode() {
        launchSafe { repo.setDarkMode(!darkMode.value) }
    }

    fun setDarkMode(on: Boolean) {
        launchSafe { repo.setDarkMode(on) }
    }

    fun switchProfile(profileId: String) {
        launchSafe {
            repo.switchActiveProfile(profileId)
            notify("Switched business profile")
        }
    }

    fun saveProfile(profile: BusinessProfile) {
        if (!requirePermission(currentPermissions.value.canManageSettings, "update business profile")) return
        launchSafe {
            repo.saveProfile(profile)
            notify("Business profile saved")
        }
    }

    fun deleteProfile(profileId: String) {
        if (!requirePermission(currentPermissions.value.canManageSettings, "delete business profile")) return
        launchSafe {
            repo.deleteProfile(profileId)
            notify("Profile deleted")
        }
    }

    // ---- Invoice Actions ----
    fun startNewInvoice(
        type: InvoiceType = InvoiceType.TAX_INVOICE,
        prefillClient: ClientRecord? = null,
        onReady: () -> Unit = {}
    ) {
        if (!requirePermission(currentPermissions.value.canCreateBills, "create invoices")) return
        launchSafe {
            val prof = activeProfile.value
            val today = GstEngine.localToday()
            val nextNo = repo.peekNextDocNumber(type.prefix, prof.id, type, today)
            val isExport = type == InvoiceType.EXPORT_INVOICE
            val isNonGst = type == InvoiceType.NON_GST_SALE
            val actor = currentUser.value
            val options = InvoiceOptions(
                showGst = if (isExport || isNonGst) false else type.defaultShowGst,
                isLut = false,
                currency = if (isExport) "USD" else "INR",
                exchangeRate = if (isExport) 84.0 else 1.0
            )
            _editingBill.value = BillDocument(
                id = "",
                profileId = prof.id,
                invoiceNumber = nextNo,
                invoiceType = type.key,
                invoiceDate = today,
                dueDate = java.time.LocalDate.now().plusDays(if (isExport) 30 else 15).toString(),
                clientId = prefillClient?.id.orEmpty(),
                clientName = prefillClient?.name.orEmpty(),
                clientGstin = if (isExport || isNonGst) "" else prefillClient?.gstin.orEmpty(),
                clientState = if (isExport) "" else prefillClient?.state.orEmpty(),
                clientCountry = if (isExport) "" else (prefillClient?.country?.ifBlank { "India" } ?: "India"),
                clientAddress = prefillClient?.address.orEmpty(),
                clientPhone = prefillClient?.phone.orEmpty(),
                clientIsSez = if (isExport || isNonGst) false else (prefillClient?.isSez ?: false),
                items = listOf(InvoiceLineItem(id = "line_1", quantity = 1.0, taxPercent = if (!isExport && !isNonGst && type.defaultShowGst) 18.0 else 0.0)),
                packingList = if (isExport) listOf(PackingBoxItem(id = "box_1", boxNumber = "Box 1", packageType = "Box")) else emptyList(),
                options = options,
                orderDetails = InvoiceOrderDetails(
                    placeOfSupply = if (isExport) "" else prefillClient?.state.orEmpty(),
                    countryOfOrigin = "India",
                    countryOfDestination = "",
                    incoterms = if (isExport) "FOB" else "",
                    iecCode = if (isExport) prof.iecCode else "",
                    adCode = if (isExport) prof.adCode else "",
                    swiftCode = if (isExport) prof.swiftCode else ""
                ),
                terms = prof.termsDefault,
                createdByUserId = actor?.id.orEmpty(),
                createdByUserName = actor?.displayName.orEmpty()
            )
            onReady()
        }
    }

    fun startNewNonGstInvoice(onReady: () -> Unit = {}) {
        startNewInvoice(type = InvoiceType.NON_GST_SALE, onReady = onReady)
    }

    fun startNewExportInvoice(onReady: () -> Unit = {}) {
        if (!requirePermission(currentPermissions.value.canCreateBills && currentPermissions.value.canViewExportInvoices, "create export invoices")) return
        launchSafe {
            val prof = activeProfile.value
            val today = GstEngine.localToday()
            val type = InvoiceType.EXPORT_INVOICE
            val actor = currentUser.value
            val nextNo = repo.peekNextDocNumber(type.prefix, prof.id, type, today)
            val options = InvoiceOptions(
                showGst = false,
                isLut = false,
                lutArn = "",
                currency = "USD",
                exchangeRate = 84.0
            )
            _editingBill.value = BillDocument(
                id = "",
                profileId = prof.id,
                invoiceNumber = nextNo,
                invoiceType = type.key,
                invoiceDate = today,
                dueDate = java.time.LocalDate.now().plusDays(30).toString(),
                clientGstin = "",
                clientState = "",
                clientCountry = "",
                clientIsSez = false,
                items = listOf(InvoiceLineItem(id = "line_1", quantity = 1.0, taxPercent = 0.0, cessPercent = 0.0)),
                packingList = listOf(PackingBoxItem(id = "box_1", boxNumber = "Box 1", packageType = "Box")),
                options = options,
                orderDetails = InvoiceOrderDetails(
                    exportType = "EXPORT",
                    countryOfOrigin = "India",
                    countryOfDestination = "",
                    incoterms = "FOB",
                    iecCode = prof.iecCode,
                    adCode = prof.adCode,
                    swiftCode = prof.swiftCode
                ),
                terms = prof.termsDefault,
                createdByUserId = actor?.id.orEmpty(),
                createdByUserName = actor?.displayName.orEmpty()
            )
            onReady()
        }
    }

    fun editExistingBill(bill: BillDocument, onReady: () -> Unit = {}) {
        if (!requirePermission(currentPermissions.value.canEditBills, "edit invoices")) return
        _editingBill.value = bill
        onReady()
    }

    fun duplicateBill(bill: BillDocument, convertTo: InvoiceType? = null, onReady: () -> Unit = {}) {
        if (!requirePermission(currentPermissions.value.canCreateBills, "duplicate invoices")) return
        launchSafe {
            val prof = activeProfile.value
            val targetType = convertTo ?: InvoiceType.fromKey(bill.invoiceType)
            val isExport = targetType == InvoiceType.EXPORT_INVOICE
            val isNonGst = targetType == InvoiceType.NON_GST_SALE
            val actor = currentUser.value
            val today = GstEngine.localToday()
            val nextNo = repo.peekNextDocNumber(targetType.prefix, prof.id, targetType, today)
            _editingBill.value = bill.copy(
                id = "",
                invoiceNumber = nextNo,
                invoiceType = targetType.key,
                invoiceDate = today,
                status = "unpaid",
                payments = emptyList(),
                paidAmount = 0.0,
                stockApplied = emptyMap(),
                clientGstin = if (isExport || isNonGst) "" else bill.clientGstin,
                clientState = if (isExport) "" else bill.clientState,
                items = if (isExport || isNonGst) bill.items.map { it.copy(taxPercent = 0.0, cessPercent = 0.0) } else bill.items,
                options = bill.options.copy(showGst = if (isExport || isNonGst) false else targetType.defaultShowGst, isLut = false),
                createdByUserId = actor?.id.orEmpty(),
                createdByUserName = actor?.displayName.orEmpty()
            )
            onReady()
        }
    }

    fun saveInvoice(bill: BillDocument, onSaved: (BillDocument) -> Unit = {}) {
        val isNew = bill.id.isBlank()
        val allowed = if (isNew) currentPermissions.value.canCreateBills else currentPermissions.value.canEditBills
        if (!requirePermission(allowed, if (isNew) "create invoices" else "edit invoices")) return
        launchSafe {
            val type = InvoiceType.fromKey(bill.invoiceType)
            val isExport = type == InvoiceType.EXPORT_INVOICE
            val isNonGst = type == InvoiceType.NON_GST_SALE
            val prof = activeProfile.value
            val actor = currentUser.value
            val stamped = bill.copy(
                createdByUserId = bill.createdByUserId.ifBlank { actor?.id.orEmpty() },
                createdByUserName = bill.createdByUserName.ifBlank { actor?.displayName.orEmpty() }
            )
            val sanitizedBill = if (isExport || isNonGst) {
                val zeroItems = stamped.items.map { it.copy(taxPercent = 0.0, cessPercent = 0.0) }
                val cleanOpts = stamped.options.copy(showGst = false, isLut = false, showCess = false, reverseCharge = false)
                val totals = GstEngine.computeInvoiceTotals(
                    items = zeroItems,
                    profile = prof,
                    clientState = if (isExport) "" else stamped.clientState,
                    clientGstin = "",
                    clientCountry = if (isExport) stamped.orderDetails.countryOfDestination.ifBlank { stamped.clientCountry } else stamped.clientCountry,
                    clientIsSez = false,
                    placeOfSupply = if (isExport) "" else stamped.orderDetails.placeOfSupply,
                    options = cleanOpts
                )
                stamped.copy(
                    clientGstin = "",
                    clientState = if (isExport) "" else stamped.clientState,
                    clientIsSez = false,
                    items = zeroItems,
                    options = cleanOpts,
                    totals = totals
                )
            } else stamped

            val finalNo = if (isNew) {
                val peeked = repo.peekNextDocNumber(type.prefix, prof.id, type, sanitizedBill.invoiceDate)
                if (sanitizedBill.invoiceNumber.isBlank() || sanitizedBill.invoiceNumber == peeked) {
                    repo.reserveNextDocNumber(type.prefix, prof.id, type, sanitizedBill.invoiceDate)
                } else sanitizedBill.invoiceNumber
            } else sanitizedBill.invoiceNumber

            val saved = repo.saveBill(sanitizedBill.copy(profileId = prof.id, invoiceNumber = finalNo), isNew)
            _editingBill.value = saved
            notify("Saved ${saved.invoiceNumber}")
            onSaved(saved)
        }
    }

    fun recordPayment(bill: BillDocument, amount: Double, mode: String, date: String, note: String) {
        if (!requirePermission(currentPermissions.value.canEditBills, "record payments")) return
        launchSafe {
            repo.recordBillPayment(bill, amount, mode, date, note, alsoCreateReceipt = true)
            notify("Payment recorded for ${bill.invoiceNumber}")
        }
    }

    fun markBillPaid(bill: BillDocument, mode: String = "bank-transfer") {
        if (!requirePermission(currentPermissions.value.canEditBills, "update payment status")) return
        launchSafe {
            repo.markBillPaid(bill, mode)
            notify("Marked ${bill.invoiceNumber} as Paid")
        }
    }

    fun markBillUnpaid(bill: BillDocument) {
        if (!requirePermission(currentPermissions.value.canEditBills, "update payment status")) return
        launchSafe {
            repo.markBillUnpaid(bill)
            notify("Marked ${bill.invoiceNumber} as Unpaid")
        }
    }

    fun toggleCancelBill(bill: BillDocument) {
        if (!requirePermission(currentPermissions.value.canEditBills, "cancel invoices")) return
        launchSafe {
            val updated = repo.toggleCancelBill(bill)
            notify(if (updated.status == "cancelled") "Cancelled ${bill.invoiceNumber}" else "Restored ${bill.invoiceNumber}")
        }
    }

    fun trashBill(bill: BillDocument) {
        if (!requirePermission(currentPermissions.value.canDeleteBills, "delete bills")) return
        launchSafe {
            repo.trashBill(bill)
            notify("Moved ${bill.invoiceNumber} to Trash")
        }
    }

    fun restoreBill(bill: BillDocument) {
        if (!requirePermission(currentPermissions.value.canDeleteBills, "restore bills")) return
        launchSafe {
            repo.restoreBillFromTrash(bill)
            notify("Restored ${bill.invoiceNumber}")
        }
    }

    fun purgeBill(billId: String) {
        if (!requirePermission(currentPermissions.value.canDeleteBills, "permanently delete bills")) return
        launchSafe {
            repo.purgeBill(billId)
            notify("Deleted permanently")
        }
    }

    // ---- Clients ----
    fun saveClient(client: ClientRecord) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "save clients")) return
        launchSafe {
            repo.saveClient(client)
            notify("Saved client ${client.name}")
        }
    }

    fun deleteClient(id: String) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "delete clients")) return
        launchSafe {
            repo.deleteClient(id)
            notify("Deleted client")
        }
    }

    // ---- Products ----
    fun saveProduct(product: ProductRecord) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "save products")) return
        launchSafe {
            repo.saveProduct(product)
            notify("Saved ${product.name}")
        }
    }

    fun adjustStock(productId: String, delta: Double) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "adjust stock")) return
        launchSafe {
            repo.adjustProductStock(productId, delta)
            notify("Stock updated")
        }
    }

    fun deleteProduct(id: String) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "delete products")) return
        launchSafe {
            repo.deleteProduct(id)
            notify("Deleted product")
        }
    }

    // ---- Raw Materials (BOM) ----
    fun saveRawMaterial(item: RawMaterialItem) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "manage raw materials")) return
        launchSafe {
            repo.saveRawMaterial(item)
            notify("Saved raw material ${item.rawMaterialName}")
        }
    }

    fun deleteRawMaterial(id: String) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "delete raw materials")) return
        launchSafe {
            repo.deleteRawMaterial(id)
            notify("Deleted raw material")
        }
    }

    fun adjustRawMaterialStock(id: String, delta: Double) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "adjust raw material stock")) return
        launchSafe {
            repo.adjustRawMaterialStock(id, delta)
            notify("Raw material stock updated")
        }
    }

    fun recordManufacturing(finalProductId: String, unitsToProduce: Double) {
        if (!requirePermission(currentPermissions.value.canManageClientsProducts, "record manufacturing")) return
        launchSafe {
            repo.recordManufacturing(finalProductId, unitsToProduce)
            notify("Produced $unitsToProduce unit(s) • Raw materials deducted & finished stock updated")
        }
    }

    // ---- Purchases ----
    fun savePurchase(purchase: PurchaseRecord) {
        if (!requirePermission(currentPermissions.value.canManagePurchasesExpenses, "save purchases")) return
        launchSafe {
            repo.savePurchase(purchase.copy(profileId = activeProfile.value.id))
            notify("Saved purchase bill")
        }
    }

    fun deletePurchase(id: String) {
        if (!requirePermission(currentPermissions.value.canManagePurchasesExpenses, "delete purchases")) return
        launchSafe {
            repo.deletePurchase(id)
            notify("Deleted purchase")
        }
    }

    // ---- Expenses ----
    fun saveExpense(expense: ExpenseRecord) {
        if (!requirePermission(currentPermissions.value.canManagePurchasesExpenses, "save expenses")) return
        launchSafe {
            repo.saveExpense(expense.copy(profileId = activeProfile.value.id))
            notify("Saved expense")
        }
    }

    fun deleteExpense(id: String) {
        if (!requirePermission(currentPermissions.value.canManagePurchasesExpenses, "delete expenses")) return
        launchSafe {
            repo.deleteExpense(id)
            notify("Deleted expense")
        }
    }

    // ---- Receipts ----
    fun saveReceipt(receipt: ReceiptRecord) {
        if (!requirePermission(currentPermissions.value.canCreateBills, "save receipts")) return
        launchSafe {
            repo.saveReceipt(receipt.copy(profileId = activeProfile.value.id))
            notify("Saved receipt voucher")
        }
    }

    fun deleteReceipt(id: String) {
        if (!requirePermission(currentPermissions.value.canDeleteBills, "delete receipts")) return
        launchSafe {
            repo.deleteReceipt(id)
            notify("Deleted receipt")
        }
    }

    // ---- Cash Book ----
    fun saveCashEntry(entry: CashBookEntry) {
        if (!requirePermission(currentPermissions.value.canViewCashAndBank, "manage cash & bank")) return
        launchSafe {
            repo.saveCashEntry(entry.copy(profileId = activeProfile.value.id))
            notify("Saved cash entry")
        }
    }

    fun deleteCashEntry(id: String) {
        if (!requirePermission(currentPermissions.value.canViewCashAndBank, "delete cash entries")) return
        launchSafe {
            repo.deleteCashEntry(id)
            notify("Deleted cash entry")
        }
    }

    // ---- Recurring ----
    fun saveRecurring(template: RecurringTemplate) {
        if (!requirePermission(currentPermissions.value.canCreateBills, "save recurring schedules")) return
        launchSafe {
            repo.saveRecurring(template.copy(profileId = activeProfile.value.id))
            notify("Saved recurring schedule")
        }
    }

    fun deleteRecurring(id: String) {
        if (!requirePermission(currentPermissions.value.canDeleteBills, "delete recurring schedules")) return
        launchSafe {
            repo.deleteRecurring(id)
            notify("Deleted recurring schedule")
        }
    }

    fun generateRecurringNow(template: RecurringTemplate) {
        if (!requirePermission(currentPermissions.value.canCreateBills, "generate recurring invoices")) return
        launchSafe {
            val saved = repo.generateFromRecurring(template, activeProfile.value)
            notify("Generated invoice ${saved.invoiceNumber}")
        }
    }

    // ---- Settings & Backup ----
    fun saveNumberSettings(settings: InvoiceNumberSettings) {
        if (!requirePermission(currentPermissions.value.canManageSettings, "change numbering settings")) return
        launchSafe {
            repo.saveNumberSettings(settings)
            notify("Invoice numbering settings saved")
        }
    }

    fun saveStockAlertSettings(settings: StockAlertSettings) {
        if (!requirePermission(currentPermissions.value.canManageSettings, "change stock alert settings")) return
        launchSafe {
            repo.saveStockAlertSettings(settings)
            notify("Stock alert settings saved")
        }
    }

    suspend fun exportBackupJson(): String = repo.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        if (!requirePermission(currentPermissions.value.canManageSettings, "restore backup")) return
        launchSafe {
            runCatching { repo.importBackupJson(rawJson) }
                .onSuccess { count -> notify("Restored $count records from backup") }
                .onFailure { notify("Invalid backup file: ${it.message}") }
        }
    }

    fun loadSampleBusinessData(onComplete: (Boolean) -> Unit = {}) {
        launchSafe {
            runCatching { repo.loadSampleBusinessData() }
                .onSuccess {
                    notify("Sample business data loaded successfully")
                    onComplete(true)
                }
                .onFailure {
                    notify("Failed to load sample data: ${it.message}")
                    onComplete(false)
                }
        }
    }

    class Factory(private val repo: BillingRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BillingViewModel(repo) as T
    }
}
