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

        private fun safeExec(db: SupportSQLiteDatabase, sql: String) {
            try {
                db.execSQL(sql)
            } catch (_: Exception) {}
        }

        private fun safeAddColumn(db: SupportSQLiteDatabase, table: String, column: String, typeAndConstraints: String) {
            try {
                val cursor = db.query("PRAGMA table_info(`$table`)")
                var exists = false
                while (cursor.moveToNext()) {
                    val nameIndex = cursor.getColumnIndex("name")
                    if (nameIndex >= 0 && cursor.getString(nameIndex).equals(column, ignoreCase = true)) {
                        exists = true
                        break
                    }
                }
                cursor.close()
                if (!exists) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $typeAndConstraints")
                }
            } catch (_: Exception) {
                try {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $typeAndConstraints")
                } catch (_: Exception) {}
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                safeAddColumn(db, "business_profiles", "logoBase64", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "business_profiles", "iecCode", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "business_profiles", "adCode", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "business_profiles", "swiftCode", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "products", "batchNo", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "products", "mfgDate", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "products", "expiryDate", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "products", "serialNo", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "products", "isManufactured", "INTEGER NOT NULL DEFAULT 0")
                safeAddColumn(db, "products", "rawMaterialNotes", "TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                safeExec(
                    db,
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
                safeAddColumn(db, "business_profiles", "signatureBase64", "TEXT NOT NULL DEFAULT ''")
                safeAddColumn(db, "business_profiles", "billThemeColor", "TEXT NOT NULL DEFAULT 'navy'")
                safeAddColumn(db, "business_profiles", "bankOpeningBalance", "REAL NOT NULL DEFAULT 0.0")
                safeAddColumn(db, "cash_entries", "account", "TEXT NOT NULL DEFAULT 'cash'")
                safeAddColumn(db, "app_users", "commissionSlabsJson", "TEXT NOT NULL DEFAULT '[]'")
                safeAddColumn(db, "app_users", "commissionMode", "TEXT NOT NULL DEFAULT 'flat_slab'")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                safeAddColumn(db, "clients", "partyType", "TEXT NOT NULL DEFAULT 'customer'")
                safeAddColumn(db, "products", "isTaxInclusive", "INTEGER NOT NULL DEFAULT 0")
                safeExec(
                    db,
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
                safeAddColumn(db, "app_users", "aadharNumber", "TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_1_6 = object : Migration(1, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2.migrate(db)
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        private val MIGRATION_2_6 = object : Migration(2, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        private val MIGRATION_3_6 = object : Migration(3, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        private val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "free_gst_billing.db"
                )
                    .addMigrations(
                        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                        MIGRATION_1_6, MIGRATION_2_6, MIGRATION_3_6, MIGRATION_4_6
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
