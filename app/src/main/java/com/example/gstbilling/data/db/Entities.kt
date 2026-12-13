package com.example.gstbilling.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "business_profiles")
data class BusinessProfileEntity(
    @PrimaryKey val id: String,
    val businessName: String,
    val address: String,
    val state: String,
    val country: String,
    val gstin: String,
    val pan: String,
    val email: String,
    val phone: String,
    val bankName: String,
    val accountNumber: String,
    val ifsc: String,
    val upiId: String,
    val lutArn: String,
    val termsDefault: String,
    val isActive: Boolean,
    val logoBase64: String = "",
    val signatureBase64: String = "",
    val billThemeColor: String = "navy",
    val bankOpeningBalance: Double = 0.0,
    val iecCode: String = "",
    val adCode: String = "",
    val swiftCode: String = ""
)

@Entity(tableName = "invoices")
data class InvoiceEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val invoiceNumber: String,
    val invoiceType: String,
    val invoiceDate: String,
    val dueDate: String,
    val status: String,
    val clientId: String,
    val clientName: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val payloadJson: String,
    val trashedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val gstin: String,
    val phone: String,
    val email: String,
    val address: String,
    val state: String,
    val country: String,
    val isSez: Boolean,
    val creditLimit: Double,
    val openingBalance: Double,
    val partyType: String = "customer",
    val notes: String
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val name: String,
    val description: String,
    val hsn: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val mrp: Double,
    val taxPercent: Double,
    val cessPercent: Double,
    val unit: String,
    val stock: Double?,
    val category: String,
    val brand: String,
    val batchNo: String = "",
    val mfgDate: String = "",
    val expiryDate: String = "",
    val serialNo: String = "",
    val isManufactured: Boolean = false,
    val isTaxInclusive: Boolean = false,
    val rawMaterialNotes: String = ""
)

@Entity(tableName = "raw_materials")
data class RawMaterialEntity(
    @PrimaryKey val id: String,
    val finalProductId: String,
    val finalProductName: String,
    val rawMaterialName: String,
    val itemCode: String,
    val stock: Double,
    val unit: String,
    val purchaseDate: String,
    val purchasePrice: Double,
    val qtyRequiredPerUnit: Double,
    val supplierName: String,
    val notes: String = "",
    val createdAt: Long
)

@Entity(tableName = "purchases")
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val date: String,
    val supplierName: String,
    val supplierGstin: String,
    val invoiceNumber: String,
    val totalAmount: Double,
    val totalTax: Double,
    val paymentStatus: String,
    val payloadJson: String,
    val createdAt: Long
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val date: String,
    val description: String,
    val category: String,
    val itrHead: String,
    val amount: Double,
    val gstAmount: Double,
    val gstPercent: Double,
    val interstate: Boolean,
    val vendorName: String,
    val vendorGstin: String,
    val invoiceNo: String,
    val paymentMode: String,
    val paymentStatus: String,
    val paidAmount: Double,
    val note: String,
    val createdAt: Long
)

@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val receiptNo: String,
    val date: String,
    val clientName: String,
    val clientPhone: String,
    val clientAddress: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val amount: Double,
    val paymentMode: String,
    val referenceNote: String,
    val createdAt: Long
)

@Entity(tableName = "cash_entries")
data class CashEntryEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val date: String,
    val type: String,
    val amount: Double,
    val name: String,
    val category: String,
    val note: String,
    val account: String = "cash",
    val createdAt: Long
)

@Entity(tableName = "recurring_templates")
data class RecurringEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val clientName: String,
    val frequency: String,
    val nextDate: String,
    val active: Boolean,
    val totalAmount: Double,
    val payloadJson: String,
    val createdAt: Long
)

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "app_users")
data class UserEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val username: String,
    val aadharNumber: String = "",
    val passwordHash: String,
    val passwordSalt: String,
    val role: String,
    val permissionsJson: String,
    val commissionSlabsJson: String = "[]",
    val commissionMode: String = "flat_slab",
    val active: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

