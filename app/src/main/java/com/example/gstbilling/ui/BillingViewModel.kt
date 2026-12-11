package com.example.gstbilling.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.gstbilling.data.repository.BillingRepository
import com.example.gstbilling.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AttentionSummary(
    val overdueCount: Int = 0,
    val lowStockCount: Int = 0,
    val recurringDueCount: Int = 0
) {
    val total: Int get() = overdueCount + lowStockCount + recurringDueCount
}

class BillingViewModel(private val repo: BillingRepository) : ViewModel() {

    init {
        viewModelScope.launch { repo.ensureInitialized() }
    }

    val darkMode: StateFlow<Boolean> = repo.darkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val profiles: StateFlow<List<BusinessProfile>> = repo.profilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf(BusinessProfile()))

    val activeProfile: StateFlow<BusinessProfile> = repo.activeProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BusinessProfile())

    val allBills: StateFlow<List<BillDocument>> = repo.billsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active business's non-trashed bills
    val bills: StateFlow<List<BillDocument>> = combine(allBills, activeProfile) { list, prof ->
        list.filter { it.trashedAt == null && (it.profileId == prof.id || it.profileId.isBlank()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedBills: StateFlow<List<BillDocument>> = combine(allBills, activeProfile) { list, prof ->
        list.filter { it.trashedAt != null && (it.profileId == prof.id || it.profileId.isBlank()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val clients: StateFlow<List<ClientRecord>> = repo.clientsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<ProductRecord>> = repo.productsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val purchases: StateFlow<List<PurchaseRecord>> = combine(repo.purchasesFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseRecord>> = combine(repo.expensesFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val receipts: StateFlow<List<ReceiptRecord>> = combine(repo.receiptsFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recurring: StateFlow<List<RecurringTemplate>> = combine(repo.recurringFlow, activeProfile) { list, prof ->
        list.filter { it.profileId == prof.id || it.profileId.isBlank() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val numberSettings: StateFlow<InvoiceNumberSettings> = repo.numberSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InvoiceNumberSettings())

    val stockAlertSettings: StateFlow<StockAlertSettings> = repo.stockAlertSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StockAlertSettings())

    // Unified Cash Book: manual cash entries + cash payments from invoices, expenses & purchases
    val cashBookEntries: StateFlow<List<CashBookEntry>> = combine(
        repo.manualCashEntriesFlow,
        bills,
        expenses,
        purchases,
        activeProfile
    ) { manual, billList, expList, purList, prof ->
        val ownManual = manual.filter { it.profileId == prof.id || it.profileId.isBlank() }
        val fromBills = billList
            .filter { it.status != "cancelled" }
            .flatMap { b ->
                b.payments.filter { it.mode.equals("cash", ignoreCase = true) }.map { p ->
                    CashBookEntry(
                        id = "billpay_${b.id}_${p.id}",
                        profileId = prof.id,
                        date = p.date.ifBlank { b.invoiceDate },
                        type = "in",
                        amount = p.amount,
                        name = b.clientName.ifBlank { "Customer" },
                        category = "Invoice ${b.invoiceNumber}",
                        note = p.note,
                        source = "invoice",
                        readOnly = true,
                        createdAt = p.recordedAt
                    )
                }
            }
        val fromExpenses = expList
            .filter { it.paymentMode.equals("cash", ignoreCase = true) && it.paymentStatus != "unpaid" }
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
                    readOnly = true,
                    createdAt = e.createdAt
                )
            }
        val fromPurchases = purList
            .filter { it.paymentMode.equals("cash", ignoreCase = true) && it.paymentStatus != "Unpaid" }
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
                    readOnly = true,
                    createdAt = p.createdAt
                )
            }
        (ownManual + fromBills + fromExpenses + fromPurchases)
            .sortedWith(compareByDescending<CashBookEntry> { it.date }.thenByDescending { it.createdAt })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attention: StateFlow<AttentionSummary> = combine(bills, products, recurring, stockAlertSettings) { bList, pList, rList, stockCfg ->
        val overdue = bList.count { it.status == "overdue" }
        val lowStock = if (stockCfg.enabled) {
            pList.count { it.kind != "service" && it.stock != null && it.stock <= stockCfg.threshold }
        } else 0
        val today = GstEngine.localToday()
        val recDue = rList.count { it.active && it.nextDate.isNotBlank() && it.nextDate <= today }
        AttentionSummary(overdue, lowStock, recDue)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AttentionSummary())

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    // Draft / Editing Bill for InvoiceEditorScreen
    private val _editingBill = MutableStateFlow<BillDocument?>(null)
    val editingBill: StateFlow<BillDocument?> = _editingBill.asStateFlow()

    fun notify(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    fun toggleDarkMode() {
        viewModelScope.launch { repo.setDarkMode(!darkMode.value) }
    }

    fun setDarkMode(on: Boolean) {
        viewModelScope.launch { repo.setDarkMode(on) }
    }

    fun switchProfile(profileId: String) {
        viewModelScope.launch {
            repo.switchActiveProfile(profileId)
            notify("Switched business profile")
        }
    }

    fun saveProfile(profile: BusinessProfile) {
        viewModelScope.launch {
            repo.saveProfile(profile)
            notify("Business profile saved")
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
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
        viewModelScope.launch {
            val prof = activeProfile.value
            val today = GstEngine.localToday()
            val nextNo = repo.peekNextDocNumber(type.prefix, prof.id, type, today)
            val options = InvoiceOptions(showGst = type.defaultShowGst)
            _editingBill.value = BillDocument(
                id = "",
                profileId = prof.id,
                invoiceNumber = nextNo,
                invoiceType = type.key,
                invoiceDate = today,
                dueDate = java.time.LocalDate.now().plusDays(15).toString(),
                clientId = prefillClient?.id.orEmpty(),
                clientName = prefillClient?.name.orEmpty(),
                clientGstin = prefillClient?.gstin.orEmpty(),
                clientState = prefillClient?.state.orEmpty(),
                clientCountry = prefillClient?.country?.ifBlank { "India" } ?: "India",
                clientAddress = prefillClient?.address.orEmpty(),
                clientPhone = prefillClient?.phone.orEmpty(),
                clientIsSez = prefillClient?.isSez ?: false,
                items = listOf(InvoiceLineItem(id = "line_1", quantity = 1.0, taxPercent = if (type.defaultShowGst) 18.0 else 0.0)),
                options = options,
                orderDetails = InvoiceOrderDetails(placeOfSupply = prefillClient?.state.orEmpty()),
                terms = prof.termsDefault
            )
            onReady()
        }
    }

    fun startNewExportInvoice(onReady: () -> Unit = {}) {
        viewModelScope.launch {
            val prof = activeProfile.value
            val today = GstEngine.localToday()
            val type = InvoiceType.EXPORT_INVOICE
            val nextNo = repo.peekNextDocNumber(type.prefix, prof.id, type, today)
            val options = InvoiceOptions(
                showGst = true,
                isLut = true,
                lutArn = prof.lutArn,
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
                clientCountry = "United States",
                items = listOf(InvoiceLineItem(id = "line_1", quantity = 1.0, taxPercent = 18.0)),
                options = options,
                orderDetails = InvoiceOrderDetails(
                    exportType = "WOPAY",
                    countryOfOrigin = "India",
                    countryOfDestination = "United States",
                    incoterms = "FOB",
                    iecCode = prof.iecCode,
                    adCode = prof.adCode,
                    swiftCode = prof.swiftCode
                ),
                terms = prof.termsDefault
            )
            onReady()
        }
    }

    fun editExistingBill(bill: BillDocument, onReady: () -> Unit = {}) {
        _editingBill.value = bill
        onReady()
    }

    fun duplicateBill(bill: BillDocument, convertTo: InvoiceType? = null, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            val prof = activeProfile.value
            val targetType = convertTo ?: InvoiceType.fromKey(bill.invoiceType)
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
                options = bill.options.copy(showGst = targetType.defaultShowGst)
            )
            onReady()
        }
    }

    fun saveInvoice(bill: BillDocument, onSaved: (BillDocument) -> Unit = {}) {
        viewModelScope.launch {
            val isNew = bill.id.isBlank()
            val type = InvoiceType.fromKey(bill.invoiceType)
            val prof = activeProfile.value
            // Reserve counter if it's new and still has peeked number
            val finalNo = if (isNew) {
                val peeked = repo.peekNextDocNumber(type.prefix, prof.id, type, bill.invoiceDate)
                if (bill.invoiceNumber.isBlank() || bill.invoiceNumber == peeked) {
                    repo.reserveNextDocNumber(type.prefix, prof.id, type, bill.invoiceDate)
                } else bill.invoiceNumber
            } else bill.invoiceNumber

            val saved = repo.saveBill(bill.copy(profileId = prof.id, invoiceNumber = finalNo), isNew)
            _editingBill.value = saved
            notify("Saved ${saved.invoiceNumber}")
            onSaved(saved)
        }
    }

    fun recordPayment(bill: BillDocument, amount: Double, mode: String, date: String, note: String) {
        viewModelScope.launch {
            repo.recordBillPayment(bill, amount, mode, date, note, alsoCreateReceipt = true)
            notify("Payment recorded for ${bill.invoiceNumber}")
        }
    }

    fun markBillPaid(bill: BillDocument, mode: String = "bank-transfer") {
        viewModelScope.launch {
            repo.markBillPaid(bill, mode)
            notify("Marked ${bill.invoiceNumber} as Paid")
        }
    }

    fun markBillUnpaid(bill: BillDocument) {
        viewModelScope.launch {
            repo.markBillUnpaid(bill)
            notify("Marked ${bill.invoiceNumber} as Unpaid")
        }
    }

    fun toggleCancelBill(bill: BillDocument) {
        viewModelScope.launch {
            val updated = repo.toggleCancelBill(bill)
            notify(if (updated.status == "cancelled") "Cancelled ${bill.invoiceNumber}" else "Restored ${bill.invoiceNumber}")
        }
    }

    fun trashBill(bill: BillDocument) {
        viewModelScope.launch {
            repo.trashBill(bill)
            notify("Moved ${bill.invoiceNumber} to Trash")
        }
    }

    fun restoreBill(bill: BillDocument) {
        viewModelScope.launch {
            repo.restoreBillFromTrash(bill)
            notify("Restored ${bill.invoiceNumber}")
        }
    }

    fun purgeBill(billId: String) {
        viewModelScope.launch {
            repo.purgeBill(billId)
            notify("Deleted permanently")
        }
    }

    // ---- Clients ----
    fun saveClient(client: ClientRecord) {
        viewModelScope.launch {
            repo.saveClient(client)
            notify("Saved client ${client.name}")
        }
    }

    fun deleteClient(id: String) {
        viewModelScope.launch {
            repo.deleteClient(id)
            notify("Deleted client")
        }
    }

    // ---- Products ----
    fun saveProduct(product: ProductRecord) {
        viewModelScope.launch {
            repo.saveProduct(product)
            notify("Saved ${product.name}")
        }
    }

    fun adjustStock(productId: String, delta: Double) {
        viewModelScope.launch {
            repo.adjustProductStock(productId, delta)
            notify("Stock updated")
        }
    }

    fun deleteProduct(id: String) {
        viewModelScope.launch {
            repo.deleteProduct(id)
            notify("Deleted product")
        }
    }

    // ---- Purchases ----
    fun savePurchase(purchase: PurchaseRecord) {
        viewModelScope.launch {
            repo.savePurchase(purchase.copy(profileId = activeProfile.value.id))
            notify("Saved purchase bill")
        }
    }

    fun deletePurchase(id: String) {
        viewModelScope.launch {
            repo.deletePurchase(id)
            notify("Deleted purchase")
        }
    }

    // ---- Expenses ----
    fun saveExpense(expense: ExpenseRecord) {
        viewModelScope.launch {
            repo.saveExpense(expense.copy(profileId = activeProfile.value.id))
            notify("Saved expense")
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            repo.deleteExpense(id)
            notify("Deleted expense")
        }
    }

    // ---- Receipts ----
    fun saveReceipt(receipt: ReceiptRecord) {
        viewModelScope.launch {
            repo.saveReceipt(receipt.copy(profileId = activeProfile.value.id))
            notify("Saved receipt voucher")
        }
    }

    fun deleteReceipt(id: String) {
        viewModelScope.launch {
            repo.deleteReceipt(id)
            notify("Deleted receipt")
        }
    }

    // ---- Cash Book ----
    fun saveCashEntry(entry: CashBookEntry) {
        viewModelScope.launch {
            repo.saveCashEntry(entry.copy(profileId = activeProfile.value.id))
            notify("Saved cash entry")
        }
    }

    fun deleteCashEntry(id: String) {
        viewModelScope.launch {
            repo.deleteCashEntry(id)
            notify("Deleted cash entry")
        }
    }

    // ---- Recurring ----
    fun saveRecurring(template: RecurringTemplate) {
        viewModelScope.launch {
            repo.saveRecurring(template.copy(profileId = activeProfile.value.id))
            notify("Saved recurring schedule")
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch {
            repo.deleteRecurring(id)
            notify("Deleted recurring schedule")
        }
    }

    fun generateRecurringNow(template: RecurringTemplate) {
        viewModelScope.launch {
            val saved = repo.generateFromRecurring(template, activeProfile.value)
            notify("Generated invoice ${saved.invoiceNumber}")
        }
    }

    // ---- Settings & Backup ----
    fun saveNumberSettings(settings: InvoiceNumberSettings) {
        viewModelScope.launch {
            repo.saveNumberSettings(settings)
            notify("Invoice numbering settings saved")
        }
    }

    fun saveStockAlertSettings(settings: StockAlertSettings) {
        viewModelScope.launch {
            repo.saveStockAlertSettings(settings)
            notify("Stock alert settings saved")
        }
    }

    suspend fun exportBackupJson(): String = repo.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching { repo.importBackupJson(rawJson) }
                .onSuccess { count -> notify("Restored $count records from backup") }
                .onFailure { notify("Invalid backup file: ${it.message}") }
        }
    }

    class Factory(private val repo: BillingRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BillingViewModel(repo) as T
    }
}
