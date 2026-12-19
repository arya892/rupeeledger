package com.personal.rupeeledger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.personal.rupeeledger.data.local.dao.AllocationRuleDao
import com.personal.rupeeledger.data.local.dao.BankAccountDao
import com.personal.rupeeledger.data.local.dao.DetectedNotificationDao
import com.personal.rupeeledger.data.local.dao.MicroEarningDao
import com.personal.rupeeledger.data.local.dao.SavingsGoalDao
import com.personal.rupeeledger.data.local.dao.TransactionDao
import com.personal.rupeeledger.data.local.dao.WalletDao
import com.personal.rupeeledger.data.local.entity.AllocationRuleEntity
import com.personal.rupeeledger.data.local.entity.BankAccountEntity
import com.personal.rupeeledger.data.local.entity.DetectedNotificationEntity
import com.personal.rupeeledger.data.local.entity.DigitalWalletEntity
import com.personal.rupeeledger.data.local.entity.GiftCardEntity
import com.personal.rupeeledger.data.local.entity.LedgerTransactionEntity
import com.personal.rupeeledger.data.local.entity.MicroEarningEntryEntity
import com.personal.rupeeledger.data.local.entity.MicroEarningSourceEntity
import com.personal.rupeeledger.data.local.entity.SavingsGoalEntity
import com.personal.rupeeledger.data.local.entity.WalletTransactionEntity

@Database(
    entities = [
        BankAccountEntity::class,
        LedgerTransactionEntity::class,
        MicroEarningSourceEntity::class,
        MicroEarningEntryEntity::class,
        SavingsGoalEntity::class,
        AllocationRuleEntity::class,
        DetectedNotificationEntity::class,
        DigitalWalletEntity::class,
        GiftCardEntity::class,
        WalletTransactionEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bankAccountDao(): BankAccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun microEarningDao(): MicroEarningDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun allocationRuleDao(): AllocationRuleDao
    abstract fun detectedNotificationDao(): DetectedNotificationDao
    abstract fun walletDao(): WalletDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `digital_wallets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `walletType` TEXT NOT NULL,
                        `currentBalancePaise` INTEGER NOT NULL,
                        `rewardPointsCount` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL,
                        `dateAdded` INTEGER NOT NULL,
                        `lastUpdated` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `balanceSourceStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_digital_wallets_platform` ON `digital_wallets` (`platform`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_digital_wallets_isActive` ON `digital_wallets` (`isActive`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gift_cards` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `voucherName` TEXT NOT NULL,
                        `originalValuePaise` INTEGER NOT NULL,
                        `remainingValuePaise` INTEGER NOT NULL,
                        `dateReceived` INTEGER NOT NULL,
                        `expiryEpochDay` INTEGER,
                        `status` TEXT NOT NULL,
                        `isVoucher` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `includedInWalletId` INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gift_cards_platform` ON `gift_cards` (`platform`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gift_cards_status` ON `gift_cards` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gift_cards_expiryEpochDay` ON `gift_cards` (`expiryEpochDay`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `wallet_transactions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `description` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `platform` TEXT NOT NULL,
                        `walletId` INTEGER,
                        `giftCardId` INTEGER,
                        `timestamp` INTEGER NOT NULL,
                        `type` TEXT NOT NULL,
                        `remainingBalancePaise` INTEGER NOT NULL,
                        `isInflow` INTEGER NOT NULL,
                        `linkedBankTxId` INTEGER,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallet_transactions_walletId` ON `wallet_transactions` (`walletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallet_transactions_giftCardId` ON `wallet_transactions` (`giftCardId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallet_transactions_timestamp` ON `wallet_transactions` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallet_transactions_platform` ON `wallet_transactions` (`platform`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rupee_ledger.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
