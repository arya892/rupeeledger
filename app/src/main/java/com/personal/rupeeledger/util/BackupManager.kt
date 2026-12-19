package com.personal.rupeeledger.util

import androidx.room.withTransaction
import com.personal.rupeeledger.data.local.AppDatabase
import com.personal.rupeeledger.data.local.entity.AllocationRuleEntity
import com.personal.rupeeledger.data.local.entity.BankAccountEntity
import com.personal.rupeeledger.data.local.entity.DigitalWalletEntity
import com.personal.rupeeledger.data.local.entity.GiftCardEntity
import com.personal.rupeeledger.data.local.entity.LedgerTransactionEntity
import com.personal.rupeeledger.data.local.entity.MicroEarningEntryEntity
import com.personal.rupeeledger.data.local.entity.MicroEarningSourceEntity
import com.personal.rupeeledger.data.local.entity.SavingsGoalEntity
import com.personal.rupeeledger.data.local.entity.WalletTransactionEntity
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val bankAccounts: List<BankAccountEntity> = emptyList(),
    val transactions: List<LedgerTransactionEntity> = emptyList(),
    val microSources: List<MicroEarningSourceEntity> = emptyList(),
    val microEntries: List<MicroEarningEntryEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val allocationRules: List<AllocationRuleEntity> = emptyList(),
    val digitalWallets: List<DigitalWalletEntity> = emptyList(),
    val giftCards: List<GiftCardEntity> = emptyList(),
    val walletTransactions: List<WalletTransactionEntity> = emptyList()
)

object BackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())

    suspend fun exportJson(database: AppDatabase): String {
        val payload = BackupPayload(
            bankAccounts = database.bankAccountDao().getAll(),
            transactions = database.transactionDao().getAll(),
            microSources = database.microEarningDao().getSources(),
            microEntries = database.microEarningDao().getEntries(),
            savingsGoals = database.savingsGoalDao().getAll(),
            allocationRules = database.allocationRuleDao().getAll(),
            digitalWallets = database.walletDao().getWallets(),
            giftCards = database.walletDao().getGiftCards(),
            walletTransactions = database.walletDao().getTransactions()
        )
        return json.encodeToString(payload)
    }

    suspend fun restoreJson(database: AppDatabase, rawJson: String): Result<Int> {
        return runCatching {
            val payload = json.decodeFromString<BackupPayload>(rawJson)
            require(payload.schemaVersion >= 1) { "Unsupported backup schema version" }
            database.withTransaction {
                database.bankAccountDao().deleteAll()
                database.transactionDao().deleteAll()
                database.microEarningDao().deleteAllEntries()
                database.microEarningDao().deleteAllSources()
                database.savingsGoalDao().deleteAll()
                database.allocationRuleDao().deleteAll()
                database.walletDao().deleteAllTransactions()
                database.walletDao().deleteAllGiftCards()
                database.walletDao().deleteAllWallets()

                if (payload.bankAccounts.isNotEmpty()) database.bankAccountDao().insertAll(payload.bankAccounts)
                if (payload.transactions.isNotEmpty()) database.transactionDao().insertAll(payload.transactions)
                if (payload.microSources.isNotEmpty()) database.microEarningDao().insertAllSources(payload.microSources)
                if (payload.microEntries.isNotEmpty()) database.microEarningDao().insertAllEntries(payload.microEntries)
                if (payload.savingsGoals.isNotEmpty()) database.savingsGoalDao().insertAll(payload.savingsGoals)
                if (payload.allocationRules.isNotEmpty()) database.allocationRuleDao().insertAll(payload.allocationRules)
                if (payload.digitalWallets.isNotEmpty()) database.walletDao().insertAllWallets(payload.digitalWallets)
                if (payload.giftCards.isNotEmpty()) database.walletDao().insertAllGiftCards(payload.giftCards)
                if (payload.walletTransactions.isNotEmpty()) database.walletDao().insertAllTransactions(payload.walletTransactions)
            }
            payload.transactions.size + payload.microEntries.size + payload.digitalWallets.size + payload.giftCards.size
        }
    }

    suspend fun exportCsv(database: AppDatabase): String {
        val accounts = database.bankAccountDao().getAll().associateBy { it.id }
        val sources = database.microEarningDao().getSources().associateBy { it.id }
        val txs = database.transactionDao().getAll()
        val microEntries = database.microEarningDao().getEntries()

        val sb = StringBuilder()
        sb.appendLine("RecordType,Date,Title,Type,AmountINR,Direction,Category,SourceOrMerchant,Account,FromBucket,ToBucket,DetectionMethod,ReferenceId,Notes")
        for (tx in txs) {
            val accName = tx.accountId?.let { accounts[it]?.name }.orEmpty()
            val dir = when (tx.type.name) {
                "INCOME", "PLATFORM_TO_BANK_WITHDRAWAL" -> "CREDIT"
                "EXPENSE" -> "DEBIT"
                "RECONCILIATION_ADJUSTMENT" -> if (tx.isCredit) "CREDIT" else "DEBIT"
                else -> "TRANSFER"
            }
            sb.appendLine(
                listOf(
                    "LEDGER",
                    dateFormatter.format(Instant.ofEpochMilli(tx.timestamp)),
                    tx.title,
                    tx.type.displayName,
                    CurrencyFormatter.toPlainRupeesString(tx.amountPaise).ifEmpty { "0" },
                    dir,
                    tx.category,
                    tx.sourceOrMerchant,
                    accName,
                    tx.fromBucket?.displayName.orEmpty(),
                    tx.toBucket?.displayName.orEmpty(),
                    tx.detectionMethod.displayName,
                    tx.referenceId.orEmpty(),
                    tx.notes
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        for (m in microEntries) {
            val srcName = sources[m.sourceId]?.name.orEmpty()
            sb.appendLine(
                listOf(
                    "MICRO_EARNING",
                    dateFormatter.format(Instant.ofEpochMilli(m.timestamp)),
                    m.title,
                    "${m.kind.displayName} (${m.status.displayName})",
                    if (m.kind.name == "REWARD_POINTS") "${m.points} pts" else CurrencyFormatter.toPlainRupeesString(m.amountPaise).ifEmpty { "0" },
                    "OFF_BANK",
                    "Micro-Earnings",
                    srcName,
                    "Platform Wallet",
                    "",
                    "",
                    m.detectionMethod.displayName,
                    m.referenceId.orEmpty(),
                    m.notes
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(",") || clean.contains("\"")) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else clean
    }
}
