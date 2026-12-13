package com.example.gstbilling.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BusinessProfileEntity::class,
        InvoiceEntity::class,
        ClientEntity::class,
        ProductEntity::class,
        PurchaseEntity::class,
        ExpenseEntity::class,
        ReceiptEntity::class,
        CashEntryEntity::class,
        RecurringEntity::class,
        AppMetaEntity::class,
        UserEntity::class,
        RawMaterialEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun billingDao(): BillingDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN logoBase64 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN iecCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN adCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN swiftCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN batchNo TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN mfgDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN expiryDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN serialNo TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN isManufactured INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN rawMaterialNotes TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_users (
                        id TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        username TEXT NOT NULL,
                        passwordHash TEXT NOT NULL,
                        passwordSalt TEXT NOT NULL,
                        role TEXT NOT NULL,
                        permissionsJson TEXT NOT NULL,
                        active INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN signatureBase64 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN billThemeColor TEXT NOT NULL DEFAULT 'navy'")
                db.execSQL("ALTER TABLE business_profiles ADD COLUMN bankOpeningBalance REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_entries ADD COLUMN account TEXT NOT NULL DEFAULT 'cash'")
                db.execSQL("ALTER TABLE app_users ADD COLUMN commissionSlabsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE app_users ADD COLUMN commissionMode TEXT NOT NULL DEFAULT 'flat_slab'")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE clients ADD COLUMN partyType TEXT NOT NULL DEFAULT 'customer'")
                db.execSQL("ALTER TABLE products ADD COLUMN isTaxInclusive INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS raw_materials (
                        id TEXT NOT NULL PRIMARY KEY,
                        finalProductId TEXT NOT NULL,
                        finalProductName TEXT NOT NULL,
                        rawMaterialName TEXT NOT NULL,
                        itemCode TEXT NOT NULL,
                        stock REAL NOT NULL,
                        unit TEXT NOT NULL,
                        purchaseDate TEXT NOT NULL,
                        purchasePrice REAL NOT NULL,
                        qtyRequiredPerUnit REAL NOT NULL,
                        supplierName TEXT NOT NULL,
                        notes TEXT NOT NULL DEFAULT '',
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_users ADD COLUMN aadharNumber TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "free_gst_billing.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
