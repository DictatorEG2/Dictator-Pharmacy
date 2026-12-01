package eg.dictator.pharmacy.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Medicine::class, StockMovement::class, Sale::class, SaleItem::class, CustomerDebt::class, DebtItem::class, DebtPayment::class, SaleReturn::class, PendingSaleReturn::class, MedicineReference::class, MedicineReferenceClass::class],
    version = 15,
    exportSchema = true
)
abstract class PharmacyDatabase : RoomDatabase() {
    abstract fun medicineDao(): MedicineDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS sales (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, total REAL NOT NULL, createdAt INTEGER NOT NULL)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sales_createdAt ON sales(createdAt)")
                database.execSQL("CREATE TABLE IF NOT EXISTS sale_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, saleId INTEGER NOT NULL, medicineId INTEGER NOT NULL, medicineName TEXT NOT NULL, unitPrice REAL NOT NULL, quantity INTEGER NOT NULL, lineTotal REAL NOT NULL, FOREIGN KEY(saleId) REFERENCES sales(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sale_items_saleId ON sale_items(saleId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sale_items_medicineId ON sale_items(medicineId)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS customer_debts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, customerName TEXT NOT NULL, totalAmount REAL NOT NULL, paidAmount REAL NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_customer_debts_createdAt ON customer_debts(createdAt)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_customer_debts_customerName ON customer_debts(customerName)")
                database.execSQL("CREATE TABLE IF NOT EXISTS debt_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, debtId INTEGER NOT NULL, medicineId INTEGER, medicineName TEXT NOT NULL, unitPrice REAL NOT NULL, quantity INTEGER NOT NULL, lineTotal REAL NOT NULL, FOREIGN KEY(debtId) REFERENCES customer_debts(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_debt_items_debtId ON debt_items(debtId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_debt_items_medicineId ON debt_items(medicineId)")
                database.execSQL("CREATE TABLE IF NOT EXISTS debt_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, debtId INTEGER NOT NULL, amount REAL NOT NULL, note TEXT, createdAt INTEGER NOT NULL, FOREIGN KEY(debtId) REFERENCES customer_debts(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_debt_payments_debtId ON debt_payments(debtId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_debt_payments_createdAt ON debt_payments(createdAt)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE medicines ADD COLUMN remoteId TEXT")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_medicines_remoteId ON medicines(remoteId)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE customer_debts ADD COLUMN remoteSaleId TEXT")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_customer_debts_remoteSaleId ON customer_debts(remoteSaleId)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sales ADD COLUMN remoteSaleId TEXT")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sales_remoteSaleId ON sales(remoteSaleId)")
            }
        }


        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS sale_returns (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, saleItemId INTEGER NOT NULL, medicineId INTEGER NOT NULL, quantity INTEGER NOT NULL, refundAmount REAL NOT NULL, reason TEXT NOT NULL, createdAt INTEGER NOT NULL, FOREIGN KEY(saleItemId) REFERENCES sale_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sale_returns_saleItemId ON sale_returns(saleItemId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sale_returns_createdAt ON sale_returns(createdAt)")
            }
        }


        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS medicine_reference (id INTEGER NOT NULL PRIMARY KEY, commercialNameEn TEXT NOT NULL, commercialNameAr TEXT NOT NULL, scientificName TEXT NOT NULL, manufacturer TEXT NOT NULL, drugClass TEXT NOT NULL, route TEXT NOT NULL, priceEgp REAL)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_medicine_reference_commercialNameAr ON medicine_reference(commercialNameAr)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_medicine_reference_scientificName ON medicine_reference(scientificName)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_medicine_reference_manufacturer ON medicine_reference(manufacturer)")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE medicine_reference ADD COLUMN barcode TEXT")
                database.execSQL("ALTER TABLE medicine_reference ADD COLUMN uses TEXT NOT NULL DEFAULT ''")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_medicine_reference_barcode ON medicine_reference(barcode)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sale_items ADD COLUMN remoteId TEXT")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sale_items_remoteId ON sale_items(remoteId)")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS pending_sale_returns (operationKey TEXT NOT NULL PRIMARY KEY, operationId TEXT NOT NULL, saleItemId INTEGER NOT NULL, quantity INTEGER NOT NULL, reason TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_pending_sale_returns_createdAt ON pending_sale_returns(createdAt)")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sale_returns ADD COLUMN remoteOperationId TEXT")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sale_returns_remoteOperationId ON sale_returns(remoteOperationId)")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sale_returns ADD COLUMN remoteReturnId TEXT")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sale_returns_remoteReturnId ON sale_returns(remoteReturnId)")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS `medicine_reference_class` (`id` INTEGER NOT NULL, `categoryKeys` TEXT NOT NULL, `subcategoryKeys` TEXT NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sales ADD COLUMN createdByDeviceName TEXT")
                database.execSQL("ALTER TABLE customer_debts ADD COLUMN createdByDeviceName TEXT")
            }
        }

        @Volatile private var instance: PharmacyDatabase? = null
        fun get(context: Context, pharmacyId: String): PharmacyDatabase = Room.databaseBuilder(
            context.applicationContext,
            PharmacyDatabase::class.java,
            "dictator_pharmacy_" + pharmacyId.replace("-", "") + ".db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
            .build()
    }
}
