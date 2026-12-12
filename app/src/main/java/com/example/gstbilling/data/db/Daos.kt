package com.example.gstbilling.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BillingDao {
    // Profiles
    @Query("SELECT * FROM business_profiles ORDER BY isActive DESC, businessName ASC")
    fun observeProfiles(): Flow<List<BusinessProfileEntity>>

    @Query("SELECT * FROM business_profiles")
    suspend fun getAllProfiles(): List<BusinessProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: BusinessProfileEntity)

    @Query("UPDATE business_profiles SET isActive = (id = :activeId)")
    suspend fun setActiveProfile(activeId: String)

    @Query("DELETE FROM business_profiles WHERE id = :id")
    suspend fun deleteProfile(id: String)

    // Invoices
    @Query("SELECT * FROM invoices ORDER BY invoiceDate DESC, createdAt DESC")
    fun observeInvoices(): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices")
    suspend fun getAllInvoices(): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: String): InvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoice(invoice: InvoiceEntity)

    @Query("DELETE FROM invoices WHERE id = :id")
    suspend fun purgeInvoice(id: String)

    // Clients
    @Query("SELECT * FROM clients ORDER BY name ASC")
    fun observeClients(): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients")
    suspend fun getAllClients(): List<ClientEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClient(client: ClientEntity)

    @Query("DELETE FROM clients WHERE id = :id")
    suspend fun deleteClient(id: String)

    // Products
    @Query("SELECT * FROM products ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products")
    suspend fun getAllProducts(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProduct(id: String)

    // Purchases
    @Query("SELECT * FROM purchases ORDER BY date DESC, createdAt DESC")
    fun observePurchases(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases")
    suspend fun getAllPurchases(): List<PurchaseEntity>

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    suspend fun getPurchaseById(id: String): PurchaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchase(purchase: PurchaseEntity)

    @Query("DELETE FROM purchases WHERE id = :id")
    suspend fun deletePurchase(id: String)

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY date DESC, createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpenses(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: String)

    // Receipts
    @Query("SELECT * FROM receipts ORDER BY date DESC, createdAt DESC")
    fun observeReceipts(): Flow<List<ReceiptEntity>>

    @Query("SELECT * FROM receipts")
    suspend fun getAllReceipts(): List<ReceiptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReceipt(receipt: ReceiptEntity)

    @Query("DELETE FROM receipts WHERE id = :id")
    suspend fun deleteReceipt(id: String)

    // Cash Entries
    @Query("SELECT * FROM cash_entries ORDER BY date DESC, createdAt DESC")
    fun observeCashEntries(): Flow<List<CashEntryEntity>>

    @Query("SELECT * FROM cash_entries")
    suspend fun getAllCashEntries(): List<CashEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashEntry(entry: CashEntryEntity)

    @Query("DELETE FROM cash_entries WHERE id = :id")
    suspend fun deleteCashEntry(id: String)

    // Recurring
    @Query("SELECT * FROM recurring_templates ORDER BY nextDate ASC")
    fun observeRecurring(): Flow<List<RecurringEntity>>

    @Query("SELECT * FROM recurring_templates")
    suspend fun getAllRecurring(): List<RecurringEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurring(entity: RecurringEntity)

    @Query("DELETE FROM recurring_templates WHERE id = :id")
    suspend fun deleteRecurring(id: String)

    // Meta / Counters
    @Query("SELECT value FROM app_meta WHERE `key` = :key LIMIT 1")
    suspend fun getMeta(key: String): String?

    @Query("SELECT * FROM app_meta")
    fun observeAllMeta(): Flow<List<AppMetaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(meta: AppMetaEntity)

    // Users & Admins
    @Query("SELECT * FROM app_users ORDER BY CASE WHEN role = 'ADMIN' THEN 0 ELSE 1 END, displayName ASC")
    fun observeUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM app_users")
    suspend fun getAllUsers(): List<UserEntity>

    @Query("SELECT * FROM app_users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Query("DELETE FROM app_users WHERE id = :id")
    suspend fun deleteUser(id: String)

    // Raw Materials (BOM)
    @Query("SELECT * FROM raw_materials ORDER BY rawMaterialName ASC")
    fun observeRawMaterials(): Flow<List<RawMaterialEntity>>

    @Query("SELECT * FROM raw_materials")
    suspend fun getAllRawMaterials(): List<RawMaterialEntity>

    @Query("SELECT * FROM raw_materials WHERE finalProductId = :finalProductId ORDER BY rawMaterialName ASC")
    fun observeRawMaterialsForProduct(finalProductId: String): Flow<List<RawMaterialEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRawMaterial(item: RawMaterialEntity)

    @Query("DELETE FROM raw_materials WHERE id = :id")
    suspend fun deleteRawMaterial(id: String)

    @Query("UPDATE raw_materials SET stock = stock + :delta WHERE id = :id")
    suspend fun updateRawMaterialStock(id: String, delta: Double)
}
