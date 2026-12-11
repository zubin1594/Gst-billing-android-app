package com.example.gstbilling.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.gstbilling.data.db.*
import com.example.gstbilling.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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

    private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")

    val darkModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DARK_MODE] ?: false
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DARK_MODE] = enabled }
    }

    // ---- Reactive Flows ----
    val profilesFlow: Flow<List<BusinessProfile>> = dao.observeProfiles().map { list ->
        if (list.isEmpty()) listOf(BusinessProfile())
        else list.map { it.toDomain() }
    }

    val activeProfileFlow: Flow<BusinessProfile> = profilesFlow.map { list ->
        list.firstOrNull { it.isActive } ?: list.first()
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

    // ---- Ensure default business profile exists ----
    suspend fun ensureInitialized() {
        val existing = dao.getAllProfiles()
        if (existing.isEmpty()) {
            dao.upsertProfile(BusinessProfile(id = "default", isActive = true).toEntity())
        }
    }

    // ---- Profiles ----
    suspend fun saveProfile(profile: BusinessProfile): BusinessProfile {
        val id = profile.id.ifBlank { "prof_${UUID.randomUUID().toString().take(8)}" }
        val saved = profile.copy(id = id)
        dao.upsertProfile(saved.toEntity())
        if (saved.isActive) {
            dao.setActiveProfile(saved.id)
        }
        return saved
    }

    suspend fun switchActiveProfile(profileId: String) {
        dao.setActiveProfile(profileId)
    }

    suspend fun deleteProfile(profileId: String) {
        val all = dao.getAllProfiles()
        if (all.size <= 1) return
        dao.deleteProfile(profileId)
        val remaining = dao.getAllProfiles()
        if (remaining.none { it.isActive } && remaining.isNotEmpty()) {
            dao.setActiveProfile(remaining.first().id)
        }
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
    }

    suspend fun saveStockAlertSettings(settings: StockAlertSettings) {
        dao.putMeta(AppMetaEntity(META_STOCK_ALERTS, json.encodeToString(settings)))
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
        // Restore stock when moving to trash
        if (bill.stockApplied.isNotEmpty()) {
            val restoreDelta = bill.stockApplied.mapValues { -it.value }
            applyStockDelta(restoreDelta)
        }
        val trashed = bill.copy(trashedAt = System.currentTimeMillis())
        dao.upsertInvoice(trashed.toEntity(json.encodeToString(trashed)))
    }

    suspend fun restoreBillFromTrash(bill: BillDocument) {
        val restored = bill.copy(trashedAt = null)
        val nextStock = GstEngine.stockEffect(restored.items, restored.invoiceType, restored.status)
        if (nextStock.isNotEmpty()) {
            applyStockDelta(nextStock)
        }
        val finalDoc = restored.copy(stockApplied = nextStock)
        dao.upsertInvoice(finalDoc.toEntity(json.encodeToString(finalDoc)))
    }

    suspend fun purgeBill(billId: String) {
        dao.purgeInvoice(billId)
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
        return saved
    }

    suspend fun deleteClient(id: String) = dao.deleteClient(id)

    // ---- Products ----
    suspend fun saveProduct(product: ProductRecord): ProductRecord {
        val id = product.id.ifBlank { "prod_${UUID.randomUUID().toString().take(8)}" }
        val saved = product.copy(
            id = id,
            stock = if (product.kind == "service") null else product.stock
        )
        dao.upsertProduct(saved.toEntity())
        return saved
    }

    suspend fun adjustProductStock(productId: String, deltaQty: Double) {
        val prod = dao.getProductById(productId) ?: return
        if (prod.kind == "service") return
        val current = prod.stock ?: 0.0
        dao.upsertProduct(prod.copy(stock = GstEngine.r2(current + deltaQty)))
    }

    suspend fun deleteProduct(id: String) = dao.deleteProduct(id)

    // ---- Purchases (with automatic stock sync for linked products) ----
    suspend fun savePurchase(purchase: PurchaseRecord): PurchaseRecord {
        val id = purchase.id.ifBlank { "pur_${UUID.randomUUID().toString().take(8)}" }
        val existing = dao.getPurchaseById(id)?.let {
            runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull()
        }
        val prevStock = existing?.stockApplied ?: emptyMap()
        val nextStock = mutableMapOf<String, Double>()
        purchase.items.forEach { item ->
            if (item.productId.isNotBlank() && item.quantity > 0.0) {
                nextStock[item.productId] = GstEngine.r2((nextStock[item.productId] ?: 0.0) + item.quantity)
            }
        }
        val delta = GstEngine.stockDelta(prevStock, nextStock)
        applyStockDelta(delta)

        val saved = purchase.copy(id = id, stockApplied = nextStock)
        dao.upsertPurchase(saved.toEntity(json.encodeToString(saved)))
        return saved
    }

    suspend fun deletePurchase(id: String) {
        val existing = dao.getPurchaseById(id)?.let {
            runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull()
        }
        if (existing != null && existing.stockApplied.isNotEmpty()) {
            applyStockDelta(existing.stockApplied.mapValues { -it.value })
        }
        dao.deletePurchase(id)
    }

    // ---- Expenses ----
    suspend fun saveExpense(expense: ExpenseRecord): ExpenseRecord {
        val id = expense.id.ifBlank { "exp_${UUID.randomUUID().toString().take(8)}" }
        val saved = expense.copy(id = id)
        dao.upsertExpense(saved.toEntity())
        return saved
    }

    suspend fun deleteExpense(id: String) = dao.deleteExpense(id)

    // ---- Receipts ----
    suspend fun saveReceipt(receipt: ReceiptRecord): ReceiptRecord {
        val id = receipt.id.ifBlank { "rcp_${UUID.randomUUID().toString().take(8)}" }
        val rcpNo = receipt.receiptNo.ifBlank {
            reserveNextDocNumber("RCP", receipt.profileId, null, receipt.date.ifBlank { GstEngine.localToday() })
        }
        val saved = receipt.copy(id = id, receiptNo = rcpNo)
        dao.upsertReceipt(saved.toEntity())
        return saved
    }

    suspend fun deleteReceipt(id: String) = dao.deleteReceipt(id)

    // ---- Cash Book ----
    suspend fun saveCashEntry(entry: CashBookEntry): CashBookEntry {
        val id = entry.id.ifBlank { "cash_${UUID.randomUUID().toString().take(8)}" }
        val saved = entry.copy(id = id, source = "manual", readOnly = false)
        dao.upsertCashEntry(saved.toEntity())
        return saved
    }

    suspend fun deleteCashEntry(id: String) = dao.deleteCashEntry(id)

    // ---- Recurring Templates ----
    suspend fun saveRecurring(template: RecurringTemplate): RecurringTemplate {
        val id = template.id.ifBlank { "rec_${UUID.randomUUID().toString().take(8)}" }
        val saved = template.copy(id = id)
        dao.upsertRecurring(saved.toEntity(json.encodeToString(saved)))
        return saved
    }

    suspend fun deleteRecurring(id: String) = dao.deleteRecurring(id)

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

        // Advance nextDate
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

    // ---- Full JSON Backup Export & Restore ----
    suspend fun exportBackupJson(): String {
        val bundle = BackupBundle(
            profiles = dao.getAllProfiles().map { it.toDomain() },
            bills = dao.getAllInvoices().mapNotNull { runCatching { json.decodeFromString<BillDocument>(it.payloadJson) }.getOrNull() },
            clients = dao.getAllClients().map { it.toDomain() },
            products = dao.getAllProducts().map { it.toDomain() },
            purchases = dao.getAllPurchases().mapNotNull { runCatching { json.decodeFromString<PurchaseRecord>(it.payloadJson) }.getOrNull() },
            expenses = dao.getAllExpenses().map { it.toDomain() },
            receipts = dao.getAllReceipts().map { it.toDomain() },
            cashEntries = dao.getAllCashEntries().map { it.toDomain() },
            recurring = dao.getAllRecurring().mapNotNull { runCatching { json.decodeFromString<RecurringTemplate>(it.payloadJson) }.getOrNull() },
            numberSettings = numberSettingsFlow.first(),
            stockAlertSettings = stockAlertSettingsFlow.first()
        )
        return json.encodeToString(bundle)
    }

    suspend fun importBackupJson(rawJson: String): Int {
        val bundle = json.decodeFromString<BackupBundle>(rawJson)
        var count = 0
        bundle.profiles.forEach { dao.upsertProfile(it.toEntity()); count++ }
        bundle.clients.forEach { dao.upsertClient(it.toEntity()); count++ }
        bundle.products.forEach { dao.upsertProduct(it.toEntity()); count++ }
        bundle.bills.forEach { dao.upsertInvoice(it.toEntity(json.encodeToString(it))); count++ }
        bundle.purchases.forEach { dao.upsertPurchase(it.toEntity(json.encodeToString(it))); count++ }
        bundle.expenses.forEach { dao.upsertExpense(it.toEntity()); count++ }
        bundle.receipts.forEach { dao.upsertReceipt(it.toEntity()); count++ }
        bundle.cashEntries.forEach { dao.upsertCashEntry(it.toEntity()); count++ }
        bundle.recurring.forEach { dao.upsertRecurring(it.toEntity(json.encodeToString(it))); count++ }
        saveNumberSettings(bundle.numberSettings)
        saveStockAlertSettings(bundle.stockAlertSettings)
        return count
    }

    companion object {
        private const val META_NUMBER_SETTINGS = "invoice_number_settings"
        private const val META_STOCK_ALERTS = "stock_alert_settings"
    }
}

// ---- Mappers ----
private fun BusinessProfileEntity.toDomain() = BusinessProfile(
    id, businessName, address, state, country, gstin, pan, email, phone,
    bankName, accountNumber, ifsc, upiId, lutArn, termsDefault, isActive,
    logoBase64, iecCode, adCode, swiftCode
)

private fun BusinessProfile.toEntity() = BusinessProfileEntity(
    id, businessName, address, state, country, gstin, pan, email, phone,
    bankName, accountNumber, ifsc, upiId, lutArn, termsDefault, isActive,
    logoBase64, iecCode, adCode, swiftCode
)

private fun BillDocument.toEntity(payload: String) = InvoiceEntity(
    id, profileId, invoiceNumber, invoiceType, invoiceDate, dueDate, status,
    clientId, clientName, totals.total, paidAmount, payload, trashedAt, createdAt, updatedAt
)

private fun ClientEntity.toDomain() = ClientRecord(
    id, name, gstin, phone, email, address, state, country, isSez, creditLimit, openingBalance, notes
)

private fun ClientRecord.toEntity() = ClientEntity(
    id, name, gstin, phone, email, address, state, country, isSez, creditLimit, openingBalance, notes
)

private fun ProductEntity.toDomain() = ProductRecord(
    id, kind, name, description, hsn, purchasePrice, sellingPrice, mrp, taxPercent, cessPercent, unit, stock, category, brand,
    batchNo, mfgDate, expiryDate, serialNo, isManufactured, rawMaterialNotes
)

private fun ProductRecord.toEntity() = ProductEntity(
    id, kind, name, description, hsn, purchasePrice, sellingPrice, mrp, taxPercent, cessPercent, unit, stock, category, brand,
    batchNo, mfgDate, expiryDate, serialNo, isManufactured, rawMaterialNotes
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
    id, profileId, date, type, amount, name, category, note, "manual", false, createdAt
)

private fun CashBookEntry.toEntity() = CashEntryEntity(
    id, profileId, date, type, amount, name, category, note, createdAt
)

private fun RecurringTemplate.toEntity(payload: String) = RecurringEntity(
    id, profileId, clientName, frequency, nextDate, active, totalAmount, payload, createdAt
)
