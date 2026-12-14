package com.example.gstbilling.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.gstbilling.BuildConfig
import com.example.gstbilling.data.db.*
import com.example.gstbilling.domain.*
import com.example.gstbilling.utils.CloudSyncManager
import com.example.gstbilling.utils.CloudSyncOutcome
import com.example.gstbilling.utils.CloudSyncStatus
import com.example.gstbilling.utils.PasswordUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "gst_billing_prefs")

class BillingRepository(
    private val context: Context,
    private val dao: BillingDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val counterMutex = Mutex()
    private val syncMutex = Mutex()
    private val repoExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("BillingRepository", "Unhandled background coroutine error", throwable)
    }
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + repoExceptionHandler)
    private var autoSyncJob: Job? = null

    private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
    private val KEY_LOGGED_IN_USER_ID = stringPreferencesKey("logged_in_user_id")
    private val KEY_CLOUD_SYNC_SETTINGS = stringPreferencesKey("cloud_sync_settings_json")

    private val _syncStatus = MutableStateFlow(CloudSyncStatus())
    val syncStatusFlow: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    val darkModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DARK_MODE] ?: false
    }

    val loggedInUserIdFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_LOGGED_IN_USER_ID]?.takeIf { it.isNotBlank() }
    }

    val cloudSyncSettingsFlow: Flow<CloudSyncSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_CLOUD_SYNC_SETTINGS]
        if (raw.isNullOrBlank()) CloudSyncSettings()
        else runCatching { json.decodeFromString<CloudSyncSettings>(raw) }.getOrDefault(CloudSyncSettings())
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DARK_MODE] = enabled }
    }

    suspend fun setLoggedInUserId(userId: String?) {
        context.dataStore.edit { prefs ->
            if (userId.isNullOrBlank()) prefs.remove(KEY_LOGGED_IN_USER_ID)
            else prefs[KEY_LOGGED_IN_USER_ID] = userId
        }
    }

    suspend fun saveCloudSyncSettings(settings: CloudSyncSettings) {
        context.dataStore.edit { prefs ->
            prefs[KEY_CLOUD_SYNC_SETTINGS] = json.encodeToString(settings)
        }
        _syncStatus.value = _syncStatus.value.copy(
            message = if (settings.enabled) "Ready to sync" else "Cloud sync disabled",
            lastSyncedAt = settings.lastSyncedAt,
            revision = settings.lastSyncedRevision
        )
    }

    // ---- Reactive Flows ----
    val profilesFlow: Flow<List<BusinessProfile>> = dao.observeProfiles().map { list ->
        if (list.isEmpty()) listOf(BusinessProfile())
        else list.map { it.toDomain() }
    }

    val activeProfileFlow: Flow<BusinessProfile> = profilesFlow.map { list ->
        list.firstOrNull { it.isActive } ?: list.first()
    }

    val usersFlow: Flow<List<AppUser>> = dao.observeUsers().map { list ->
        list.map { it.toDomain(json) }
    }

    val billsFlow: Flow<List<BillDocument>> = dao.observeInvoices().map { list ->
        list.mapNotNull { entity ->
            runCatching {
                val doc = json.decodeFromString<BillDocument>(entity.payloadJson)
                doc.copy(
                    status = GstEngine.computePaymentStatus(doc, doc.paidAmount),
                    trashedAt = entity.trashedAt
                )
            }.getOrNull()
        }
    }

    val clientsFlow: Flow<List<ClientRecord>> = dao.observeClients().map { list ->
        list.map { it.toDomain() }
    }

    val productsFlow: Flow<List<ProductRecord>> = dao.observeProducts().map { list ->
        list.map { it.toDomain() }
    }

    val purchasesFlow: Flow<List<PurchaseRecord>> = dao.observePurchases().map { list ->
        list.mapNotNull { runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull() }
    }

    val expensesFlow: Flow<List<ExpenseRecord>> = dao.observeExpenses().map { list ->
        list.map { it.toDomain() }
    }

    val receiptsFlow: Flow<List<ReceiptRecord>> = dao.observeReceipts().map { list ->
        list.map { it.toDomain() }
    }

    val manualCashEntriesFlow: Flow<List<CashBookEntry>> = dao.observeCashEntries().map { list ->
        list.map { it.toDomain() }
    }

    val recurringFlow: Flow<List<RecurringTemplate>> = dao.observeRecurring().map { list ->
        list.mapNotNull { runCatching { json.decodeFromString<RecurringTemplate>(it.payloadJson) }.getOrNull() }
    }

    val rawMaterialsFlow: Flow<List<RawMaterialItem>> = dao.observeRawMaterials().map { list ->
        list.map { it.toDomain() }
    }

    val numberSettingsFlow: Flow<InvoiceNumberSettings> = dao.observeAllMeta().map { list ->
        val raw = list.firstOrNull { it.key == META_NUMBER_SETTINGS }?.value
        if (raw.isNullOrBlank()) InvoiceNumberSettings()
        else runCatching { json.decodeFromString<InvoiceNumberSettings>(raw) }.getOrDefault(InvoiceNumberSettings())
    }

    val stockAlertSettingsFlow: Flow<StockAlertSettings> = dao.observeAllMeta().map { list ->
        val raw = list.firstOrNull { it.key == META_STOCK_ALERTS }?.value
        if (raw.isNullOrBlank()) StockAlertSettings()
        else runCatching { json.decodeFromString<StockAlertSettings>(raw) }.getOrDefault(StockAlertSettings())
    }

    // ---- Initialization: Default Business Profile & Default Admin User ----
    suspend fun ensureInitialized() {
        // Safety Auto-Recovery: if database has no invoices or clients, check if local safety backup exists
        runCatching {
            val existingInvoices = dao.getAllInvoices()
            val existingClients = dao.getAllClients()
            if (existingInvoices.isEmpty() && existingClients.isEmpty()) {
                val backupFile = java.io.File(context.filesDir, "gst_billing_autobackup.json")
                if (backupFile.exists() && backupFile.length() > 0) {
                    val raw = backupFile.readText()
                    if (raw.isNotBlank()) {
                        importBackupJson(raw)
                    }
                }
            }
        }

        val existingProfiles = dao.getAllProfiles()
        if (existingProfiles.isEmpty()) {
            dao.upsertProfile(BusinessProfile(id = "default", isActive = true).toEntity())
        }
        val existingUsers = dao.getAllUsers()
        if (existingUsers.isEmpty()) {
            // Seed placeholder local admin WITHOUT auto-logging in, so fresh installs
            // always show the Admin / Manager / Staff start screen instead of opening Admin.
            val defaultAdmin = AppUser(
                id = DEFAULT_ADMIN_ID,
                displayName = "Owner (Admin)",
                username = "admin",
                passwordHash = "",
                passwordSalt = "",
                role = UserRole.ADMIN,
                permissions = UserPermissions.fullAdmin(),
                active = true
            )
            dao.upsertUser(defaultAdmin.toEntity(json))
        }

        // Pre-populate non-secret server URL / workspace if configured at build time
        var syncCfg = cloudSyncSettingsFlow.first()
        if (syncCfg.serverUrl.isBlank() && BuildConfig.DEFAULT_SYNC_SERVER_URL.isNotBlank()) {
            syncCfg = syncCfg.copy(
                serverUrl = BuildConfig.DEFAULT_SYNC_SERVER_URL.trim(),
                workspaceId = BuildConfig.DEFAULT_SYNC_WORKSPACE_ID.trim().ifBlank { syncCfg.workspaceId }
            )
            saveCloudSyncSettings(syncCfg)
        }

        if (syncCfg.enabled && syncCfg.apiKey.isNotBlank()) {
            _syncStatus.value = CloudSyncStatus(
                isSyncing = false,
                lastSuccess = if (syncCfg.lastSyncedAt > 0L) true else null,
                message = syncCfg.lastSyncMessage.ifBlank { "Cloud sync enabled" },
                lastSyncedAt = syncCfg.lastSyncedAt,
                revision = syncCfg.lastSyncedRevision
            )
            // Pull remote updates on startup
            repoScope.launch {
                try {
                    syncWithCloud(pushLocal = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e("BillingRepository", "Startup cloud pull failed", t)
                }
            }
        }
    }

    // ---- Users, Admins & Authentication ----
    suspend fun setupFirstTimeAdmin(
        displayName: String,
        username: String,
        plainPassword: String
    ): Result<AppUser> {
        val cleanUsername = username.trim().lowercase()
        if (cleanUsername.length < 3) {
            return Result.failure(IllegalArgumentException("Admin username must be at least 3 characters"))
        }
        if (plainPassword.length < 4) {
            return Result.failure(IllegalArgumentException("Please choose a password of at least 4 characters"))
        }
        val allUsers = dao.getAllUsers().map { it.toDomain(json) }
        val existingAdminWithPassword = allUsers.any { it.role == UserRole.ADMIN && it.passwordHash.isNotBlank() }
        if (existingAdminWithPassword) {
            return Result.failure(IllegalStateException("Admin password is already set. Please sign in with your password."))
        }
        val hashed = PasswordUtils.hashPassword(plainPassword)
        val now = System.currentTimeMillis()
        val existingDefault = allUsers.firstOrNull { it.role == UserRole.ADMIN }
        val adminUser = AppUser(
            id = existingDefault?.id ?: DEFAULT_ADMIN_ID,
            displayName = displayName.trim().ifBlank { "Owner (Admin)" },
            username = cleanUsername,
            passwordHash = hashed.hashBase64,
            passwordSalt = hashed.saltBase64,
            role = UserRole.ADMIN,
            permissions = UserPermissions.fullAdmin(),
            active = true,
            createdAt = existingDefault?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertUser(adminUser.toEntity(json))
        setLoggedInUserId(adminUser.id)
        scheduleAutoSync()
        return Result.success(adminUser)
    }

    suspend fun authenticateUser(
        username: String,
        plainPassword: String,
        expectedRole: UserRole? = null
    ): Result<AppUser> {
        val normalized = username.trim().lowercase()
        if (normalized.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your username"))
        }
        val users = dao.getAllUsers().map { it.toDomain(json) }
        val user = users.firstOrNull { it.username.trim().lowercase() == normalized }
            ?: return Result.failure(IllegalArgumentException("Account '$normalized' not found on this device. Connect to your Cloud Sync server to sign in."))
        if (!user.active) {
            return Result.failure(IllegalStateException("This user account is disabled by Admin"))
        }
        if (expectedRole != null && user.role != expectedRole) {
            return Result.failure(
                IllegalArgumentException("This account is ${user.role.label}, not ${expectedRole.label}. Please select the ${user.role.label} tab.")
            )
        }
        if (user.passwordHash.isBlank()) {
            return Result.failure(IllegalStateException("Password is not set on this account yet. Complete First-Time Admin Setup or ask Admin to set a password."))
        }
        if (!PasswordUtils.verifyPassword(plainPassword, user.passwordHash, user.passwordSalt)) {
            return Result.failure(IllegalArgumentException("Incorrect password"))
        }
        setLoggedInUserId(user.id)
        return Result.success(user)
    }

    /**
     * Authenticates Admin / Manager / Staff directly against the Cloud Sync server using the
     * username & password created by Admin, links this device automatically with a signed
     * session token, and imports all synced bills & business data.
     */
    suspend fun loginWithCloudServer(
        serverUrl: String,
        workspaceId: String,
        username: String,
        plainPassword: String,
        expectedRole: UserRole
    ): Result<AppUser> {
        val cleanUrl = serverUrl.trim()
        val cleanWs = workspaceId.trim()
        val outcome = CloudSyncManager.loginWithCredentials(
            serverUrl = cleanUrl,
            workspaceId = cleanWs,
            username = username,
            password = plainPassword,
            expectedRole = expectedRole
        )
        return when (outcome) {
            is CloudSyncOutcome.Error -> Result.failure(IllegalStateException(outcome.reason))
            is CloudSyncOutcome.Success -> {
                val res = outcome.value
                val now = System.currentTimeMillis()
                val statusMsg = "Linked • Rev #${res.revision}"
                val newSettings = CloudSyncSettings(
                    enabled = true,
                    serverUrl = cleanUrl,
                    workspaceId = res.workspaceId,
                    apiKey = res.token,
                    autoSyncOnChanges = true,
                    lastSyncedAt = now,
                    lastSyncedRevision = res.revision,
                    lastSyncMessage = statusMsg
                )
                saveCloudSyncSettings(newSettings)
                _syncStatus.value = CloudSyncStatus(
                    isSyncing = false,
                    lastSuccess = true,
                    message = statusMsg,
                    lastSyncedAt = now,
                    revision = res.revision
                )

                val remoteBundle = res.bundle
                if (remoteBundle != null) {
                    val hadLocalBills = dao.getAllInvoices().isNotEmpty()
                    if (!hadLocalBills) {
                        // Clean up fresh-install placeholder profile/admin if remote workspace uses different IDs
                        if (remoteBundle.profiles.isNotEmpty() && remoteBundle.profiles.none { it.id == "default" }) {
                            dao.deleteProfile("default")
                        }
                        if (remoteBundle.users.isNotEmpty() && remoteBundle.users.none { it.id == DEFAULT_ADMIN_ID }) {
                            dao.deleteUser(DEFAULT_ADMIN_ID)
                        }
                    }
                    applyMergedBundle(remoteBundle)
                    val remoteActive = remoteBundle.profiles.firstOrNull { it.isActive } ?: remoteBundle.profiles.firstOrNull()
                    if (remoteActive != null) {
                        dao.setActiveProfile(remoteActive.id)
                    }
                }

                // Resolve authenticated user from synced Room DB or create from login response
                val syncedUsers = dao.getAllUsers().map { it.toDomain(json) }
                val matched = syncedUsers.firstOrNull { it.id == res.user.id }
                    ?: syncedUsers.firstOrNull { it.username.equals(res.user.username, ignoreCase = true) }
                    ?: run {
                        val parsedRole = runCatching { UserRole.valueOf(res.user.role.uppercase()) }.getOrDefault(expectedRole)
                        val fallback = AppUser(
                            id = res.user.id.ifBlank { "usr_${UUID.randomUUID().toString().take(8)}" },
                            displayName = res.user.displayName.ifBlank { res.user.username },
                            username = res.user.username.lowercase(),
                            role = parsedRole,
                            permissions = when (parsedRole) {
                                UserRole.ADMIN -> UserPermissions.fullAdmin()
                                UserRole.MANAGER -> UserPermissions.defaultManager()
                                UserRole.USER -> UserPermissions.defaultStaff()
                            },
                            active = true
                        )
                        dao.upsertUser(fallback.toEntity(json))
                        fallback
                    }

                setLoggedInUserId(matched.id)
                Result.success(matched)
            }
        }
    }

    suspend fun logoutCurrentUser() {
        setLoggedInUserId(null)
        val cfg = cloudSyncSettingsFlow.first()
        // Revoke local per-user session token on sign-out while keeping Server URL & Workspace ID remembered
        if (cfg.apiKey.startsWith("gst1.")) {
            saveCloudSyncSettings(
                cfg.copy(
                    enabled = false,
                    apiKey = "",
                    lastSyncMessage = "Signed out — sign in to resume sync"
                )
            )
        }
    }

    suspend fun saveUser(user: AppUser, newPlainPassword: String? = null): Result<AppUser> {
        val cleanUsername = user.username.trim().lowercase()
        if (cleanUsername.length < 3) {
            return Result.failure(IllegalArgumentException("Username must be at least 3 characters"))
        }
        val allUsers = dao.getAllUsers().map { it.toDomain(json) }
        val id = user.id.ifBlank { "usr_${UUID.randomUUID().toString().take(8)}" }
        val duplicate = allUsers.any { it.id != id && it.username.trim().lowercase() == cleanUsername }
        if (duplicate) {
            return Result.failure(IllegalArgumentException("Username '$cleanUsername' already exists"))
        }
        val existing = allUsers.firstOrNull { it.id == id }
        val (hash, salt) = if (!newPlainPassword.isNullOrBlank()) {
            val hashed = PasswordUtils.hashPassword(newPlainPassword)
            hashed.hashBase64 to hashed.saltBase64
        } else {
            (existing?.passwordHash ?: user.passwordHash) to (existing?.passwordSalt ?: user.passwordSalt)
        }
        // Ensure at least one active admin remains
        if (existing?.role == UserRole.ADMIN && (user.role != UserRole.ADMIN || !user.active)) {
            val otherActiveAdmins = allUsers.count { it.id != id && it.role == UserRole.ADMIN && it.active }
            if (otherActiveAdmins == 0) {
                return Result.failure(IllegalStateException("At least one active Admin must remain"))
            }
        }
        val now = System.currentTimeMillis()
        val finalUser = user.copy(
            id = id,
            username = cleanUsername,
            displayName = user.displayName.trim().ifBlank { cleanUsername },
            passwordHash = hash,
            passwordSalt = salt,
            permissions = if (user.role == UserRole.ADMIN) UserPermissions.fullAdmin() else user.permissions,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertUser(finalUser.toEntity(json))
        clearTombstone("user", id)
        scheduleAutoSync()
        // Push new/updated team member to cloud server right away if sync is enabled
        val syncCfg = cloudSyncSettingsFlow.first()
        if (syncCfg.enabled && syncCfg.apiKey.isNotBlank()) {
            repoScope.launch {
                try {
                    syncWithCloud(pushLocal = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e("BillingRepository", "Immediate user sync failed", t)
                }
            }
        }
        return Result.success(finalUser)
    }

    suspend fun deleteUser(userId: String): Result<Unit> {
        val allUsers = dao.getAllUsers().map { it.toDomain(json) }
        val target = allUsers.firstOrNull { it.id == userId }
            ?: return Result.failure(IllegalArgumentException("User not found"))
        if (target.role == UserRole.ADMIN) {
            val remainingAdmins = allUsers.count { it.id != userId && it.role == UserRole.ADMIN && it.active }
            if (remainingAdmins == 0) {
                return Result.failure(IllegalStateException("Cannot delete the last active Admin"))
            }
        }
        dao.deleteUser(userId)
        recordTombstone("user", userId)
        scheduleAutoSync()
        return Result.success(Unit)
    }

    // ---- Deletion Tombstones for Clean Multi-Device Cloud Sync ----
    private suspend fun getDeletedIdsMap(): MutableMap<String, Long> {
        val raw = dao.getMeta(META_DELETED_IDS) ?: return mutableMapOf()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw).toMutableMap() }.getOrDefault(mutableMapOf())
    }

    private suspend fun recordTombstone(prefix: String, id: String) {
        val map = getDeletedIdsMap()
        map["$prefix:$id"] = System.currentTimeMillis()
        dao.putMeta(AppMetaEntity(META_DELETED_IDS, json.encodeToString(map)))
    }

    private suspend fun clearTombstone(prefix: String, id: String) {
        val map = getDeletedIdsMap()
        if (map.remove("$prefix:$id") != null) {
            dao.putMeta(AppMetaEntity(META_DELETED_IDS, json.encodeToString(map)))
        }
    }

    private suspend fun saveDeletedIdsMap(map: Map<String, Long>) {
        dao.putMeta(AppMetaEntity(META_DELETED_IDS, json.encodeToString(map)))
    }

    // ---- Profiles ----
    suspend fun saveProfile(profile: BusinessProfile): BusinessProfile {
        val id = profile.id.ifBlank { "prof_${UUID.randomUUID().toString().take(8)}" }
        val saved = profile.copy(id = id)
        dao.upsertProfile(saved.toEntity())
        if (saved.isActive) {
            dao.setActiveProfile(saved.id)
        }
        clearTombstone("profile", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun switchActiveProfile(profileId: String) {
        dao.setActiveProfile(profileId)
    }

    suspend fun deleteProfile(profileId: String) {
        val all = dao.getAllProfiles()
        if (all.size <= 1) return
        dao.deleteProfile(profileId)
        recordTombstone("profile", profileId)
        val remaining = dao.getAllProfiles()
        if (remaining.none { it.isActive } && remaining.isNotEmpty()) {
            dao.setActiveProfile(remaining.first().id)
        }
        scheduleAutoSync()
    }

    // ---- Atomic Document Numbering ----
    suspend fun peekNextDocNumber(
        prefix: String,
        profileId: String,
        invoiceType: InvoiceType? = null,
        dateIso: String = GstEngine.localToday()
    ): String {
        val settings = numberSettingsFlow.first()
        val counterKey = "counter_${profileId}_${prefix}"
        val current = dao.getMeta(counterKey)?.toIntOrNull() ?: 0
        val start = if (invoiceType == InvoiceType.TAX_INVOICE) maxOf(1, settings.startNumber) else 1
        val next = maxOf(current + 1, start)
        return GstEngine.formatDocNumber(settings, prefix, next, dateIso)
    }

    suspend fun reserveNextDocNumber(
        prefix: String,
        profileId: String,
        invoiceType: InvoiceType? = null,
        dateIso: String = GstEngine.localToday()
    ): String = counterMutex.withLock {
        val settings = numberSettingsFlow.first()
        val counterKey = "counter_${profileId}_${prefix}"
        val current = dao.getMeta(counterKey)?.toIntOrNull() ?: 0
        val start = if (invoiceType == InvoiceType.TAX_INVOICE) maxOf(1, settings.startNumber) else 1
        val next = maxOf(current + 1, start)
        dao.putMeta(AppMetaEntity(counterKey, next.toString()))
        GstEngine.formatDocNumber(settings, prefix, next, dateIso)
    }

    suspend fun saveNumberSettings(settings: InvoiceNumberSettings) {
        dao.putMeta(AppMetaEntity(META_NUMBER_SETTINGS, json.encodeToString(settings)))
        scheduleAutoSync()
    }

    suspend fun saveStockAlertSettings(settings: StockAlertSettings) {
        dao.putMeta(AppMetaEntity(META_STOCK_ALERTS, json.encodeToString(settings)))
        scheduleAutoSync()
    }

    // ---- Invoices / Bills with Automatic Stock Sync ----
    suspend fun saveBill(bill: BillDocument, isNew: Boolean): BillDocument {
        val now = System.currentTimeMillis()
        val id = bill.id.ifBlank { "bill_${UUID.randomUUID().toString().take(10)}" }
        val existingDoc = dao.getInvoiceById(id)?.let {
            runCatching { json.decodeFromString<BillDocument>(it.payloadJson) }.getOrNull()
        }
        val prevStock = existingDoc?.stockApplied ?: emptyMap()
        val invoiceNo = if (isNew && bill.invoiceNumber.isBlank()) {
            val type = InvoiceType.fromKey(bill.invoiceType)
            reserveNextDocNumber(type.prefix, bill.profileId, type, bill.invoiceDate)
        } else {
            bill.invoiceNumber
        }

        val nextStock = GstEngine.stockEffect(bill.items, bill.invoiceType, bill.status)
        val delta = GstEngine.stockDelta(prevStock, nextStock)
        applyStockDelta(delta)

        val paid = GstEngine.r2(bill.payments.sumOf { it.amount })
        val computedStatus = GstEngine.computePaymentStatus(bill, paid)
        val finalDoc = bill.copy(
            id = id,
            invoiceNumber = invoiceNo,
            paidAmount = paid,
            status = computedStatus,
            stockApplied = nextStock,
            createdAt = existingDoc?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertInvoice(finalDoc.toEntity(json.encodeToString(finalDoc)))
        clearTombstone("bill", id)

        // Automatically save new client into clients repository if not already saved
        val trimmedClientName = bill.clientName.trim()
        if (trimmedClientName.isNotBlank()) {
            val allExisting = dao.getAllClients()
            val alreadyExists = allExisting.any { it.name.trim().equals(trimmedClientName, ignoreCase = true) }
            if (!alreadyExists) {
                val newCli = ClientRecord(
                    id = "cli_${UUID.randomUUID().toString().take(8)}",
                    name = trimmedClientName,
                    gstin = bill.clientGstin.trim(),
                    phone = bill.clientPhone.trim(),
                    address = bill.clientAddress.trim(),
                    state = bill.clientState.trim(),
                    country = bill.clientCountry.ifBlank { "India" },
                    isSez = bill.clientIsSez,
                    partyType = "customer"
                )
                dao.upsertClient(newCli.toEntity())
            }
        }

        scheduleAutoSync()
        return finalDoc
    }

    suspend fun recordBillPayment(
        bill: BillDocument,
        amount: Double,
        mode: String,
        date: String,
        note: String,
        alsoCreateReceipt: Boolean = true
    ): BillDocument {
        val cleanAmt = GstEngine.r2(amount)
        if (cleanAmt <= 0.0) return bill
        val receiptNo = if (alsoCreateReceipt) {
            reserveNextDocNumber("RCP", bill.profileId, null, date)
        } else ""
        val payment = InvoicePayment(
            id = "pay_${UUID.randomUUID().toString().take(8)}",
            amount = cleanAmt,
            date = date,
            mode = mode,
            note = note,
            receiptNo = receiptNo,
            recordedAt = System.currentTimeMillis()
        )
        val updated = bill.copy(payments = bill.payments + payment)
        val saved = saveBill(updated, isNew = false)
        if (alsoCreateReceipt) {
            saveReceipt(
                ReceiptRecord(
                    profileId = bill.profileId,
                    receiptNo = receiptNo,
                    date = date,
                    clientName = bill.clientName,
                    clientPhone = bill.clientPhone,
                    clientAddress = bill.clientAddress,
                    invoiceId = bill.id,
                    invoiceNumber = bill.invoiceNumber,
                    amount = cleanAmt,
                    paymentMode = mode,
                    referenceNote = note
                )
            )
        }
        return saved
    }

    suspend fun markBillPaid(bill: BillDocument, mode: String = "bank-transfer"): BillDocument {
        val due = GstEngine.amountDue(bill)
        val remaining = GstEngine.r2((due - bill.paidAmount).coerceAtLeast(0.0))
        if (remaining <= 0.005) return bill
        val payment = InvoicePayment(
            id = "pay_${UUID.randomUUID().toString().take(8)}",
            amount = remaining,
            date = GstEngine.localToday(),
            mode = mode,
            note = "Marked paid",
            auto = true
        )
        return saveBill(bill.copy(payments = bill.payments + payment), isNew = false)
    }

    suspend fun markBillUnpaid(bill: BillDocument): BillDocument {
        val kept = bill.payments.filterNot { it.auto }
        return saveBill(bill.copy(payments = kept, status = "unpaid"), isNew = false)
    }

    suspend fun toggleCancelBill(bill: BillDocument): BillDocument {
        val nextStatus = if (bill.status == "cancelled") {
            GstEngine.computePaymentStatus(bill.copy(status = "unpaid"), bill.paidAmount)
        } else {
            "cancelled"
        }
        return saveBill(bill.copy(status = nextStatus), isNew = false)
    }

    suspend fun trashBill(bill: BillDocument) {
        if (bill.stockApplied.isNotEmpty()) {
            val restoreDelta = bill.stockApplied.mapValues { -it.value }
            applyStockDelta(restoreDelta)
        }
        val trashed = bill.copy(trashedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        dao.upsertInvoice(trashed.toEntity(json.encodeToString(trashed)))
        scheduleAutoSync()
    }

    suspend fun restoreBillFromTrash(bill: BillDocument) {
        val restored = bill.copy(trashedAt = null, updatedAt = System.currentTimeMillis())
        val nextStock = GstEngine.stockEffect(restored.items, restored.invoiceType, restored.status)
        if (nextStock.isNotEmpty()) {
            applyStockDelta(nextStock)
        }
        val finalDoc = restored.copy(stockApplied = nextStock)
        dao.upsertInvoice(finalDoc.toEntity(json.encodeToString(finalDoc)))
        scheduleAutoSync()
    }

    suspend fun purgeBill(billId: String) {
        dao.purgeInvoice(billId)
        recordTombstone("bill", billId)
        scheduleAutoSync()
    }

    private suspend fun applyStockDelta(delta: Map<String, Double>) {
        if (delta.isEmpty()) return
        for ((productId, change) in delta) {
            val prod = dao.getProductById(productId) ?: continue
            if (prod.kind == "service" || prod.stock == null) continue
            val newStock = GstEngine.r2(prod.stock + change)
            dao.upsertProduct(prod.copy(stock = newStock))
        }
    }

    // ---- Clients ----
    suspend fun saveClient(client: ClientRecord): ClientRecord {
        val id = client.id.ifBlank { "cli_${UUID.randomUUID().toString().take(8)}" }
        val saved = client.copy(id = id)
        dao.upsertClient(saved.toEntity())
        clearTombstone("client", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun deleteClient(id: String) {
        dao.deleteClient(id)
        recordTombstone("client", id)
        scheduleAutoSync()
    }

    // ---- Products ----
    suspend fun saveProduct(product: ProductRecord): ProductRecord {
        val id = product.id.ifBlank { "prod_${UUID.randomUUID().toString().take(8)}" }
        val saved = product.copy(
            id = id,
            stock = if (product.kind == "service") null else product.stock
        )
        dao.upsertProduct(saved.toEntity())
        clearTombstone("product", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun adjustProductStock(productId: String, deltaQty: Double) {
        val prod = dao.getProductById(productId) ?: return
        if (prod.kind == "service") return
        val current = prod.stock ?: 0.0
        dao.upsertProduct(prod.copy(stock = GstEngine.r2(current + deltaQty)))
        scheduleAutoSync()
    }

    suspend fun deleteProduct(id: String) {
        dao.deleteProduct(id)
        recordTombstone("product", id)
        scheduleAutoSync()
    }

    // ---- Purchases (with automatic stock sync for linked products) ----
    suspend fun savePurchase(purchase: PurchaseRecord): PurchaseRecord {
        val id = purchase.id.ifBlank { "pur_${UUID.randomUUID().toString().take(8)}" }
        val existing = dao.getPurchaseById(id)?.let {
            runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull()
        }
        val isDebit = purchase.purchaseType == "debit_note"
        val sign = if (isDebit) -1.0 else 1.0
        val nextStock = mutableMapOf<String, Double>()
        purchase.items.forEach { item ->
            if (item.productId.isNotBlank() && item.quantity > 0.0) {
                nextStock[item.productId] = GstEngine.r2((nextStock[item.productId] ?: 0.0) + sign * item.quantity)
            }
        }
        val prevStock = existing?.stockApplied ?: emptyMap()
        val delta = GstEngine.stockDelta(prevStock, nextStock)
        applyStockDelta(delta)

        val saved = purchase.copy(id = id, stockApplied = nextStock)
        dao.upsertPurchase(saved.toEntity(json.encodeToString(saved)))
        clearTombstone("purchase", id)

        // Automatically save supplier into clients directory if not already saved
        val trimmedSupplier = purchase.supplierName.trim()
        if (trimmedSupplier.isNotBlank()) {
            val allExisting = dao.getAllClients()
            val alreadyExists = allExisting.any { it.name.trim().equals(trimmedSupplier, ignoreCase = true) }
            if (!alreadyExists) {
                val newSupplier = ClientRecord(
                    id = "cli_${UUID.randomUUID().toString().take(8)}",
                    name = trimmedSupplier,
                    gstin = purchase.supplierGstin.trim(),
                    phone = purchase.supplierPhone.trim(),
                    address = purchase.supplierAddress.trim(),
                    state = purchase.supplierState.trim(),
                    partyType = "supplier"
                )
                dao.upsertClient(newSupplier.toEntity())
            }
        }

        scheduleAutoSync()
        return saved
    }

    // ---- Raw Materials (BOM) ----
    suspend fun saveRawMaterial(item: RawMaterialItem): RawMaterialItem {
        val id = item.id.ifBlank { "rm_${UUID.randomUUID().toString().take(8)}" }
        val saved = item.copy(id = id)
        dao.upsertRawMaterial(saved.toEntity())
        clearTombstone("raw_material", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun deleteRawMaterial(id: String) {
        dao.deleteRawMaterial(id)
        recordTombstone("raw_material", id)
        scheduleAutoSync()
    }

    suspend fun adjustRawMaterialStock(id: String, delta: Double) {
        dao.updateRawMaterialStock(id, delta)
        scheduleAutoSync()
    }

    suspend fun recordManufacturing(finalProductId: String, unitsToProduce: Double) {
        if (unitsToProduce <= 0.0) return
        val rawList = dao.getAllRawMaterials().filter { it.finalProductId == finalProductId }
        rawList.forEach { rm ->
            val needed = GstEngine.r2(rm.qtyRequiredPerUnit * unitsToProduce)
            if (needed > 0.0) {
                dao.updateRawMaterialStock(rm.id, -needed)
            }
        }
        adjustProductStock(finalProductId, unitsToProduce)
        scheduleAutoSync()
    }

    suspend fun deletePurchase(id: String) {
        val existing = dao.getPurchaseById(id)?.let {
            runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull()
        }
        if (existing != null && existing.stockApplied.isNotEmpty()) {
            applyStockDelta(existing.stockApplied.mapValues { -it.value })
        }
        dao.deletePurchase(id)
        recordTombstone("purchase", id)
        scheduleAutoSync()
    }

    // ---- Expenses ----
    suspend fun saveExpense(expense: ExpenseRecord): ExpenseRecord {
        val id = expense.id.ifBlank { "exp_${UUID.randomUUID().toString().take(8)}" }
        val saved = expense.copy(id = id)
        dao.upsertExpense(saved.toEntity())
        clearTombstone("expense", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun deleteExpense(id: String) {
        dao.deleteExpense(id)
        recordTombstone("expense", id)
        scheduleAutoSync()
    }

    // ---- Receipts ----
    suspend fun saveReceipt(receipt: ReceiptRecord): ReceiptRecord {
        val id = receipt.id.ifBlank { "rcp_${UUID.randomUUID().toString().take(8)}" }
        val rcpNo = receipt.receiptNo.ifBlank {
            reserveNextDocNumber("RCP", receipt.profileId, null, receipt.date.ifBlank { GstEngine.localToday() })
        }
        val saved = receipt.copy(id = id, receiptNo = rcpNo)
        dao.upsertReceipt(saved.toEntity())
        clearTombstone("receipt", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun deleteReceipt(id: String) {
        dao.deleteReceipt(id)
        recordTombstone("receipt", id)
        scheduleAutoSync()
    }

    // ---- Cash Book ----
    suspend fun saveCashEntry(entry: CashBookEntry): CashBookEntry {
        val id = entry.id.ifBlank { "cash_${UUID.randomUUID().toString().take(8)}" }
        val saved = entry.copy(id = id, source = "manual", readOnly = false)
        dao.upsertCashEntry(saved.toEntity())
        clearTombstone("cash", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun deleteCashEntry(id: String) {
        dao.deleteCashEntry(id)
        recordTombstone("cash", id)
        scheduleAutoSync()
    }

    // ---- Recurring Templates ----
    suspend fun saveRecurring(template: RecurringTemplate): RecurringTemplate {
        val id = template.id.ifBlank { "rec_${UUID.randomUUID().toString().take(8)}" }
        val saved = template.copy(id = id)
        dao.upsertRecurring(saved.toEntity(json.encodeToString(saved)))
        clearTombstone("recurring", id)
        scheduleAutoSync()
        return saved
    }

    suspend fun deleteRecurring(id: String) {
        dao.deleteRecurring(id)
        recordTombstone("recurring", id)
        scheduleAutoSync()
    }

    suspend fun generateFromRecurring(template: RecurringTemplate, profile: BusinessProfile): BillDocument {
        val today = GstEngine.localToday()
        val type = InvoiceType.fromKey(template.invoiceType)
        val options = InvoiceOptions(showGst = type.defaultShowGst)
        val totals = GstEngine.computeInvoiceTotals(
            items = template.items,
            profile = profile,
            clientState = template.clientState,
            clientGstin = template.clientGstin,
            clientCountry = "India",
            clientIsSez = false,
            placeOfSupply = template.clientState,
            options = options
        )
        val bill = BillDocument(
            profileId = profile.id,
            invoiceType = template.invoiceType,
            invoiceDate = today,
            dueDate = LocalDate.now().plusDays(15).toString(),
            clientName = template.clientName,
            clientState = template.clientState,
            clientGstin = template.clientGstin,
            clientAddress = template.clientAddress,
            items = template.items,
            options = options,
            orderDetails = InvoiceOrderDetails(placeOfSupply = template.clientState, dueDate = LocalDate.now().plusDays(15).toString()),
            totals = totals,
            notes = template.notes,
            terms = profile.termsDefault
        )
        val saved = saveBill(bill, isNew = true)

        val baseDate = GstEngine.parseDateOrNull(template.nextDate) ?: LocalDate.now()
        val interval = template.interval.coerceAtLeast(1).toLong()
        val nextDate = when (template.frequency) {
            "weekly" -> baseDate.plusWeeks(interval)
            "quarterly" -> baseDate.plusMonths(3L * interval)
            "yearly" -> baseDate.plusYears(interval)
            else -> baseDate.plusMonths(interval)
        }.toString()
        saveRecurring(template.copy(nextDate = nextDate, occurrencesGenerated = template.occurrencesGenerated + 1))
        return saved
    }

    // ---- Cloud Sync Engine (Pull + Tombstone Merge + Push) ----
    private fun scheduleAutoSync() {
        autoSyncJob?.cancel()
        autoSyncJob = repoScope.launch {
            delay(1_200L)
            // Always persist local safety backup atomically to protect user billing records
            try {
                val bundle = buildSnapshotBundle()
                val backupFile = java.io.File(context.filesDir, "gst_billing_autobackup.json")
                val tmpFile = java.io.File(context.filesDir, "gst_billing_autobackup.json.tmp")
                tmpFile.writeText(json.encodeToString(bundle))
                if (!tmpFile.renameTo(backupFile)) {
                    backupFile.writeText(tmpFile.readText())
                    tmpFile.delete()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e("BillingRepository", "Local auto-backup failed", t)
            }
            try {
                val cfg = cloudSyncSettingsFlow.first()
                if (cfg.enabled && cfg.autoSyncOnChanges) {
                    syncWithCloud(pushLocal = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e("BillingRepository", "Auto cloud sync failed", t)
            }
        }
    }

    suspend fun buildSnapshotBundle(): BackupBundle {
        val cfg = cloudSyncSettingsFlow.first()
        val activeUserId = loggedInUserIdFlow.first()
        val activeUsername = activeUserId?.let { dao.getUserById(it)?.username }.orEmpty()
        return BackupBundle(
            revision = cfg.lastSyncedRevision,
            exportedAt = System.currentTimeMillis(),
            lastModifiedBy = activeUsername,
            profiles = dao.getAllProfiles().map { it.toDomain() },
            bills = dao.getAllInvoices().mapNotNull { runCatching { json.decodeFromString<BillDocument>(it.payloadJson) }.getOrNull() },
            clients = dao.getAllClients().map { it.toDomain() },
            products = dao.getAllProducts().map { it.toDomain() },
            purchases = dao.getAllPurchases().mapNotNull { runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull() },
            expenses = dao.getAllExpenses().map { it.toDomain() },
            receipts = dao.getAllReceipts().map { it.toDomain() },
            cashEntries = dao.getAllCashEntries().map { it.toDomain() },
            recurring = dao.getAllRecurring().mapNotNull { runCatching { json.decodeFromString<RecurringTemplate>(it.payloadJson) }.getOrNull() },
            users = dao.getAllUsers().map { it.toDomain(json) },
            rawMaterials = dao.getAllRawMaterials().map { it.toDomain() },
            deletedIds = getDeletedIdsMap(),
            numberSettings = numberSettingsFlow.first(),
            stockAlertSettings = stockAlertSettingsFlow.first()
        )
    }

    private suspend fun applyMergedBundle(bundle: BackupBundle) {
        val deleted = bundle.deletedIds
        // Apply deletions locally first
        deleted.keys.forEach { key ->
            val parts = key.split(":", limit = 2)
            if (parts.size == 2) {
                val (prefix, id) = parts
                when (prefix) {
                    "bill" -> dao.purgeInvoice(id)
                    "client" -> dao.deleteClient(id)
                    "product" -> dao.deleteProduct(id)
                    "raw_material" -> dao.deleteRawMaterial(id)
                    "purchase" -> dao.deletePurchase(id)
                    "expense" -> dao.deleteExpense(id)
                    "receipt" -> dao.deleteReceipt(id)
                    "cash" -> dao.deleteCashEntry(id)
                    "recurring" -> dao.deleteRecurring(id)
                    "user" -> dao.deleteUser(id)
                }
            }
        }
        bundle.profiles.forEach { dao.upsertProfile(it.toEntity()) }
        bundle.clients.forEach { dao.upsertClient(it.toEntity()) }
        bundle.products.forEach { dao.upsertProduct(it.toEntity()) }
        bundle.rawMaterials.forEach { dao.upsertRawMaterial(it.toEntity()) }
        bundle.bills.forEach { dao.upsertInvoice(it.toEntity(json.encodeToString(it))) }
        bundle.purchases.forEach { dao.upsertPurchase(it.toEntity(json.encodeToString(it))) }
        bundle.expenses.forEach { dao.upsertExpense(it.toEntity()) }
        bundle.receipts.forEach { dao.upsertReceipt(it.toEntity()) }
        bundle.cashEntries.forEach { dao.upsertCashEntry(it.toEntity()) }
        bundle.recurring.forEach { dao.upsertRecurring(it.toEntity(json.encodeToString(it))) }
        bundle.users.forEach { dao.upsertUser(it.toEntity(json)) }
        dao.putMeta(AppMetaEntity(META_NUMBER_SETTINGS, json.encodeToString(bundle.numberSettings)))
        dao.putMeta(AppMetaEntity(META_STOCK_ALERTS, json.encodeToString(bundle.stockAlertSettings)))
        saveDeletedIdsMap(deleted)
    }

    suspend fun syncWithCloud(pushLocal: Boolean = true): CloudSyncOutcome<String> = syncMutex.withLock {
        try {
            val cfg = cloudSyncSettingsFlow.first()
            if (!cfg.enabled) {
                return@withLock CloudSyncOutcome.Error("Cloud sync is turned off in Settings")
            }
            val validationError = CloudSyncManager.validateSettings(cfg)
            if (validationError != null) {
                _syncStatus.value = _syncStatus.value.copy(isSyncing = false, lastSuccess = false, message = validationError)
                return@withLock CloudSyncOutcome.Error(validationError)
            }

            _syncStatus.value = _syncStatus.value.copy(isSyncing = true, message = "Syncing with cloud...")
            val localBundle = buildSnapshotBundle()

            // Step 1: Pull remote snapshot first so we never overwrite another user's changes
            val pullResult = CloudSyncManager.pullSnapshot(cfg)
            if (pullResult is CloudSyncOutcome.Error) {
                _syncStatus.value = _syncStatus.value.copy(isSyncing = false, lastSuccess = false, message = pullResult.reason)
                return@withLock pullResult
            }
            val remoteBundle = (pullResult as CloudSyncOutcome.Success).value

            val merged = if (remoteBundle != null) {
                CloudSyncManager.mergeBundles(localBundle, remoteBundle)
            } else {
                localBundle.copy(revision = maxOf(1L, localBundle.revision + 1L))
            }

            // Apply merged data to local Room DB
            applyMergedBundle(merged)

            // Step 2: Push merged state if pushLocal == true or server was empty
            if (pushLocal || remoteBundle == null) {
                when (val pushResult = CloudSyncManager.pushSnapshot(cfg, merged)) {
                    is CloudSyncOutcome.Error -> {
                        _syncStatus.value = _syncStatus.value.copy(isSyncing = false, lastSuccess = false, message = pushResult.reason)
                        return@withLock pushResult
                    }
                    is CloudSyncOutcome.Success -> {
                        val now = System.currentTimeMillis()
                        val msg = "Synced • Rev #${pushResult.revision}"
                        saveCloudSyncSettings(
                            cfg.copy(
                                lastSyncedAt = now,
                                lastSyncedRevision = pushResult.revision,
                                lastSyncMessage = msg
                            )
                        )
                        _syncStatus.value = CloudSyncStatus(
                            isSyncing = false,
                            lastSuccess = true,
                            message = msg,
                            lastSyncedAt = now,
                            revision = pushResult.revision
                        )
                        return@withLock CloudSyncOutcome.Success(msg, pushResult.revision, msg)
                    }
                }
            } else {
                val now = System.currentTimeMillis()
                val rev = remoteBundle.revision
                val msg = "Up to date • Rev #$rev"
                saveCloudSyncSettings(
                    cfg.copy(
                        lastSyncedAt = now,
                        lastSyncedRevision = rev,
                        lastSyncMessage = msg
                    )
                )
                _syncStatus.value = CloudSyncStatus(
                    isSyncing = false,
                    lastSuccess = true,
                    message = msg,
                    lastSyncedAt = now,
                    revision = rev
                )
                return@withLock CloudSyncOutcome.Success(msg, rev, msg)
            }
        } catch (e: CancellationException) {
            _syncStatus.value = _syncStatus.value.copy(isSyncing = false)
            throw e
        } catch (t: Throwable) {
            Log.e("BillingRepository", "Cloud sync error", t)
            val errMsg = t.message?.takeIf { it.isNotBlank() } ?: "Cloud sync failed"
            _syncStatus.value = _syncStatus.value.copy(isSyncing = false, lastSuccess = false, message = errMsg)
            CloudSyncOutcome.Error(errMsg)
        }
    }

    // ---- Full JSON Backup Export & Restore ----
    suspend fun exportBackupJson(): String {
        val bundle = buildSnapshotBundle()
        return json.encodeToString(bundle)
    }

    suspend fun importBackupJson(rawJson: String): Int {
        val bundle = json.decodeFromString<BackupBundle>(rawJson)
        var count = 0
        bundle.profiles.forEach { dao.upsertProfile(it.toEntity()); count++ }
        bundle.clients.forEach { dao.upsertClient(it.toEntity()); count++ }
        bundle.products.forEach { dao.upsertProduct(it.toEntity()); count++ }
        bundle.rawMaterials.forEach { dao.upsertRawMaterial(it.toEntity()); count++ }
        bundle.bills.forEach { dao.upsertInvoice(it.toEntity(json.encodeToString(it))); count++ }
        bundle.purchases.forEach { dao.upsertPurchase(it.toEntity(json.encodeToString(it))); count++ }
        bundle.expenses.forEach { dao.upsertExpense(it.toEntity()); count++ }
        bundle.receipts.forEach { dao.upsertReceipt(it.toEntity()); count++ }
        bundle.cashEntries.forEach { dao.upsertCashEntry(it.toEntity()); count++ }
        bundle.recurring.forEach { dao.upsertRecurring(it.toEntity(json.encodeToString(it))); count++ }
        bundle.users.forEach { dao.upsertUser(it.toEntity(json)); count++ }
        saveNumberSettings(bundle.numberSettings)
        saveStockAlertSettings(bundle.stockAlertSettings)
        scheduleAutoSync()
        return count
    }

    suspend fun loadSampleBusinessData() {
        val prof = activeProfileFlow.first()
        val today = GstEngine.localToday()

        val sampleProducts = listOf(
            ProductRecord(
                id = "prod_sample_1",
                kind = "goods",
                name = "Industrial Brass Valve 1/2\"",
                hsn = "848180",
                sellingPrice = 450.0,
                purchasePrice = 320.0,
                taxPercent = 18.0,
                unit = "Pcs",
                stock = 150.0,
                category = "Hardware",
                isManufactured = true
            ),
            ProductRecord(
                id = "prod_sample_2",
                kind = "goods",
                name = "Stainless Steel Screws M6 (Box of 100)",
                hsn = "731815",
                sellingPrice = 280.0,
                purchasePrice = 190.0,
                taxPercent = 18.0,
                unit = "Box",
                stock = 85.0,
                category = "Fasteners"
            ),
            ProductRecord(
                id = "prod_sample_3",
                kind = "service",
                name = "Machine Service & Annual Maintenance",
                hsn = "998719",
                sellingPrice = 2500.0,
                taxPercent = 18.0,
                unit = "Hours",
                category = "Services"
            ),
            ProductRecord(
                id = "prod_sample_4",
                kind = "goods",
                name = "Precision Aluminum Sheet 5mm",
                hsn = "760612",
                sellingPrice = 1250.0,
                purchasePrice = 850.0,
                taxPercent = 18.0,
                unit = "Pcs",
                stock = 40.0,
                category = "Raw Metal"
            )
        )
        sampleProducts.forEach { dao.upsertProduct(it.toEntity()) }

        val sampleClients = listOf(
            ClientRecord(
                id = "client_sample_1",
                name = "Apex Engineering Works",
                gstin = "27AAACA1234A1Z5",
                phone = "9820011223",
                email = "contact@apexengineering.com",
                address = "Plot 42, MIDC Industrial Area",
                state = "Maharashtra",
                partyType = "customer"
            ),
            ClientRecord(
                id = "client_sample_2",
                name = "Bharat Metals & Alloys",
                gstin = "24AABCB5678B1Z2",
                phone = "9898012345",
                email = "orders@bharatalloys.com",
                address = "GIDC Estate, Phase 2",
                state = "Gujarat",
                partyType = "supplier"
            ),
            ClientRecord(
                id = "client_sample_3",
                name = "Shree Krishna Traders",
                gstin = "27AADCS9988C1Z1",
                phone = "9819098765",
                email = "info@shreekrishnatraders.com",
                address = "Shop 12, Market Yard",
                state = "Maharashtra",
                partyType = "both"
            )
        )
        sampleClients.forEach { dao.upsertClient(it.toEntity()) }

        val sampleRawMaterials = listOf(
            RawMaterialItem(
                id = "rm_sample_1",
                finalProductId = "prod_sample_1",
                finalProductName = "Industrial Brass Valve 1/2\"",
                rawMaterialName = "Brass Hex Rod 20mm",
                itemCode = "RM-BRS-20",
                stock = 250.0,
                unit = "Kg",
                purchaseDate = today,
                purchasePrice = 480.0,
                qtyRequiredPerUnit = 0.35,
                supplierName = "Bharat Metals & Alloys"
            ),
            RawMaterialItem(
                id = "rm_sample_2",
                finalProductId = "prod_sample_1",
                finalProductName = "Industrial Brass Valve 1/2\"",
                rawMaterialName = "Rubber O-Ring Seal 12mm",
                itemCode = "RM-ORG-12",
                stock = 600.0,
                unit = "Pcs",
                purchaseDate = today,
                purchasePrice = 5.0,
                qtyRequiredPerUnit = 1.0,
                supplierName = "Bharat Metals & Alloys"
            )
        )
        sampleRawMaterials.forEach { dao.upsertRawMaterial(it.toEntity()) }

        val line1 = InvoiceLineItem(
            id = "line_sample_1",
            productId = "prod_sample_1",
            name = "Industrial Brass Valve 1/2\"",
            hsn = "848180",
            quantity = 10.0,
            unit = "Pcs",
            rate = 450.0,
            taxPercent = 18.0
        )
        val totals = GstEngine.computeInvoiceTotals(
            items = listOf(line1),
            profile = prof,
            clientState = "Maharashtra",
            clientGstin = "27AAACA1234A1Z5",
            clientCountry = "India",
            clientIsSez = false,
            placeOfSupply = "Maharashtra",
            options = InvoiceOptions()
        )
        val sampleBill = BillDocument(
            id = "bill_sample_1",
            profileId = prof.id,
            invoiceNumber = "INV-001",
            invoiceType = InvoiceType.TAX_INVOICE.key,
            invoiceDate = today,
            dueDate = today,
            status = "paid",
            clientId = "client_sample_1",
            clientName = "Apex Engineering Works",
            clientGstin = "27AAACA1234A1Z5",
            clientState = "Maharashtra",
            clientAddress = "Plot 42, MIDC Industrial Area",
            clientPhone = "9820011223",
            items = listOf(line1),
            totals = totals,
            paidAmount = totals.total,
            payments = listOf(
                InvoicePayment(
                    id = "pay_sample_1",
                    amount = totals.total,
                    date = today,
                    mode = "bank-transfer"
                )
            )
        )
        dao.upsertInvoice(sampleBill.toEntity(json.encodeToString(sampleBill)))

        val sampleExpense = ExpenseRecord(
            id = "exp_sample_1",
            profileId = prof.id,
            date = today,
            description = "Workshop Electricity & Power Bill",
            category = "Utilities",
            itrHead = "business",
            amount = 4500.0,
            gstAmount = 810.0,
            paymentMode = "Bank Transfer",
            paymentStatus = "paid",
            paidAmount = 4500.0,
            vendorName = "State Electricity Board"
        )
        dao.upsertExpense(sampleExpense.toEntity())

        scheduleAutoSync()
    }

    companion object {
        const val DEFAULT_ADMIN_ID = "admin_default"
        private const val META_NUMBER_SETTINGS = "invoice_number_settings"
        private const val META_STOCK_ALERTS = "stock_alert_settings"
        private const val META_DELETED_IDS = "sync_deleted_tombstones"
    }
}

// ---- Mappers ----
private fun BusinessProfileEntity.toDomain() = BusinessProfile(
    id = id,
    businessName = businessName,
    address = address,
    state = state,
    country = country,
    gstin = gstin,
    pan = pan,
    email = email,
    phone = phone,
    bankName = bankName,
    accountNumber = accountNumber,
    ifsc = ifsc,
    upiId = upiId,
    lutArn = lutArn,
    termsDefault = termsDefault,
    isActive = isActive,
    logoBase64 = logoBase64,
    signatureBase64 = signatureBase64,
    billThemeColor = billThemeColor,
    bankOpeningBalance = bankOpeningBalance,
    iecCode = iecCode,
    adCode = adCode,
    swiftCode = swiftCode
)

private fun BusinessProfile.toEntity() = BusinessProfileEntity(
    id = id,
    businessName = businessName,
    address = address,
    state = state,
    country = country,
    gstin = gstin,
    pan = pan,
    email = email,
    phone = phone,
    bankName = bankName,
    accountNumber = accountNumber,
    ifsc = ifsc,
    upiId = upiId,
    lutArn = lutArn,
    termsDefault = termsDefault,
    isActive = isActive,
    logoBase64 = logoBase64,
    signatureBase64 = signatureBase64,
    billThemeColor = billThemeColor,
    bankOpeningBalance = bankOpeningBalance,
    iecCode = iecCode,
    adCode = adCode,
    swiftCode = swiftCode
)

private fun BillDocument.toEntity(payload: String) = InvoiceEntity(
    id, profileId, invoiceNumber, invoiceType, invoiceDate, dueDate, status,
    clientId, clientName, totals.total, paidAmount, payload, trashedAt, createdAt, updatedAt
)

private fun ClientEntity.toDomain() = ClientRecord(
    id = id,
    name = name,
    gstin = gstin,
    phone = phone,
    email = email,
    address = address,
    state = state,
    country = country,
    isSez = isSez,
    creditLimit = creditLimit,
    openingBalance = openingBalance,
    partyType = partyType.ifBlank { "customer" },
    notes = notes
)

private fun ClientRecord.toEntity() = ClientEntity(
    id = id,
    name = name,
    gstin = gstin,
    phone = phone,
    email = email,
    address = address,
    state = state,
    country = country,
    isSez = isSez,
    creditLimit = creditLimit,
    openingBalance = openingBalance,
    partyType = partyType.ifBlank { "customer" },
    notes = notes
)

private fun ProductEntity.toDomain() = ProductRecord(
    id = id,
    kind = kind,
    name = name,
    description = description,
    hsn = hsn,
    purchasePrice = purchasePrice,
    sellingPrice = sellingPrice,
    mrp = mrp,
    taxPercent = taxPercent,
    cessPercent = cessPercent,
    unit = unit,
    stock = stock,
    category = category,
    brand = brand,
    batchNo = batchNo,
    mfgDate = mfgDate,
    expiryDate = expiryDate,
    serialNo = serialNo,
    isManufactured = isManufactured,
    isTaxInclusive = isTaxInclusive,
    rawMaterialNotes = rawMaterialNotes
)

private fun ProductRecord.toEntity() = ProductEntity(
    id = id,
    kind = kind,
    name = name,
    description = description,
    hsn = hsn,
    purchasePrice = purchasePrice,
    sellingPrice = sellingPrice,
    mrp = mrp,
    taxPercent = taxPercent,
    cessPercent = cessPercent,
    unit = unit,
    stock = stock,
    category = category,
    brand = brand,
    batchNo = batchNo,
    mfgDate = mfgDate,
    expiryDate = expiryDate,
    serialNo = serialNo,
    isManufactured = isManufactured,
    isTaxInclusive = isTaxInclusive,
    rawMaterialNotes = rawMaterialNotes
)

private fun RawMaterialEntity.toDomain() = RawMaterialItem(
    id = id,
    finalProductId = finalProductId,
    finalProductName = finalProductName,
    rawMaterialName = rawMaterialName,
    itemCode = itemCode,
    stock = stock,
    unit = unit,
    purchaseDate = purchaseDate,
    purchasePrice = purchasePrice,
    qtyRequiredPerUnit = qtyRequiredPerUnit,
    supplierName = supplierName,
    notes = notes,
    createdAt = createdAt
)

private fun RawMaterialItem.toEntity() = RawMaterialEntity(
    id = id,
    finalProductId = finalProductId,
    finalProductName = finalProductName,
    rawMaterialName = rawMaterialName,
    itemCode = itemCode,
    stock = stock,
    unit = unit,
    purchaseDate = purchaseDate,
    purchasePrice = purchasePrice,
    qtyRequiredPerUnit = qtyRequiredPerUnit,
    supplierName = supplierName,
    notes = notes,
    createdAt = createdAt
)

private fun PurchaseRecord.toEntity(payload: String) = PurchaseEntity(
    id, profileId, date, supplierName, supplierGstin, invoiceNumber, totalAmount, totalTax, paymentStatus, payload, createdAt
)

private fun ExpenseEntity.toDomain() = ExpenseRecord(
    id, profileId, date, description, category, itrHead, amount, gstAmount, gstPercent, interstate,
    vendorName, vendorGstin, invoiceNo, paymentMode, paymentStatus, paidAmount, note, createdAt
)

private fun ExpenseRecord.toEntity() = ExpenseEntity(
    id, profileId, date, description, category, itrHead, amount, gstAmount, gstPercent, interstate,
    vendorName, vendorGstin, invoiceNo, paymentMode, paymentStatus, paidAmount, note, createdAt
)

private fun ReceiptEntity.toDomain() = ReceiptRecord(
    id, profileId, receiptNo, date, clientName, clientPhone, clientAddress,
    invoiceId, invoiceNumber, amount, paymentMode, referenceNote, createdAt
)

private fun ReceiptRecord.toEntity() = ReceiptEntity(
    id, profileId, receiptNo, date, clientName, clientPhone, clientAddress,
    invoiceId, invoiceNumber, amount, paymentMode, referenceNote, createdAt
)

private fun CashEntryEntity.toDomain() = CashBookEntry(
    id = id,
    profileId = profileId,
    date = date,
    type = type,
    amount = amount,
    name = name,
    category = category,
    note = note,
    source = "manual",
    account = account.ifBlank { "cash" },
    readOnly = false,
    createdAt = createdAt
)

private fun CashBookEntry.toEntity() = CashEntryEntity(
    id = id,
    profileId = profileId,
    date = date,
    type = type,
    amount = amount,
    name = name,
    category = category,
    note = note,
    account = account.ifBlank { "cash" },
    createdAt = createdAt
)

private fun RecurringTemplate.toEntity(payload: String) = RecurringEntity(
    id, profileId, clientName, frequency, nextDate, active, totalAmount, payload, createdAt
)

private fun UserEntity.toDomain(json: Json) = AppUser(
    id = id,
    displayName = displayName,
    username = username,
    aadharNumber = aadharNumber,
    passwordHash = passwordHash,
    passwordSalt = passwordSalt,
    role = runCatching { UserRole.valueOf(role) }.getOrDefault(UserRole.USER),
    permissions = runCatching { json.decodeFromString<UserPermissions>(permissionsJson) }
        .getOrDefault(UserPermissions.defaultStaff()),
    commissionSlabs = runCatching { json.decodeFromString<List<CommissionSlab>>(commissionSlabsJson) }
        .getOrDefault(emptyList()),
    commissionMode = commissionMode.ifBlank { "flat_slab" },
    active = active,
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun AppUser.toEntity(json: Json) = UserEntity(
    id = id,
    displayName = displayName,
    username = username,
    aadharNumber = aadharNumber,
    passwordHash = passwordHash,
    passwordSalt = passwordSalt,
    role = role.name,
    permissionsJson = json.encodeToString(permissions),
    commissionSlabsJson = json.encodeToString(commissionSlabs),
    commissionMode = commissionMode.ifBlank { "flat_slab" },
    active = active,
    createdAt = createdAt,
    updatedAt = updatedAt
)
