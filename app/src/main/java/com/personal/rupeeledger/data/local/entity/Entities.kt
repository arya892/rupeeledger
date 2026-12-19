package com.personal.rupeeledger.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationRuleSplit
import com.personal.rupeeledger.domain.model.AllocationSplit
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.ConfidenceLevel
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.DetectionMethod
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.MicroEarningEntry
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.SavingsGoal
import com.personal.rupeeledger.domain.model.TransactionType
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "bank_accounts")
data class BankAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val institution: String = "",
    val accountSuffix: String = "",
    val openingBalancePaise: Long = 0,
    val isPrimary: Boolean = false,
    val lastReconciledBalancePaise: Long? = null,
    val lastReconciledAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain() = BankAccount(
        id, name, institution, accountSuffix, openingBalancePaise,
        isPrimary, lastReconciledBalancePaise, lastReconciledAt, createdAt
    )

    companion object {
        fun fromDomain(m: BankAccount) = BankAccountEntity(
            m.id, m.name, m.institution, m.accountSuffix, m.openingBalancePaise,
            m.isPrimary, m.lastReconciledBalancePaise, m.lastReconciledAt, m.createdAt
        )
    }
}

@Serializable
@Entity(
    tableName = "ledger_transactions",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["referenceId"]),
        Index(value = ["notificationSignature"]),
        Index(value = ["type"])
    ]
)
data class LedgerTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountPaise: Long,
    val timestamp: Long,
    val type: TransactionType,
    val category: String,
    val sourceOrMerchant: String = "",
    val accountId: Long? = null,
    val targetAccountId: Long? = null,
    val fromBucket: FinancialBucket? = null,
    val toBucket: FinancialBucket? = null,
    val splits: List<AllocationSplit> = emptyList(),
    val isCredit: Boolean = true,
    val microSourceId: Long? = null,
    val linkedMicroEntryId: Long? = null,
    val referenceId: String? = null,
    val detectionMethod: DetectionMethod = DetectionMethod.MANUAL,
    val notificationSignature: String? = null,
    val notes: String = "",
    val pointsCount: Long = 0
) {
    fun toDomain() = LedgerTransaction(
        id, title, amountPaise, timestamp, type, category, sourceOrMerchant,
        accountId, targetAccountId, fromBucket, toBucket, splits, isCredit,
        microSourceId, linkedMicroEntryId, referenceId, detectionMethod,
        notificationSignature, notes, pointsCount
    )

    companion object {
        fun fromDomain(m: LedgerTransaction) = LedgerTransactionEntity(
            m.id, m.title, m.amountPaise, m.timestamp, m.type, m.category, m.sourceOrMerchant,
            m.accountId, m.targetAccountId, m.fromBucket, m.toBucket, m.splits, m.isCredit,
            m.microSourceId, m.linkedMicroEntryId, m.referenceId, m.detectionMethod,
            m.notificationSignature, m.notes, m.pointsCount
        )
    }
}

@Serializable
@Entity(tableName = "micro_earning_sources")
data class MicroEarningSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val packageName: String? = null,
    val defaultKind: MicroEarningKind = MicroEarningKind.CASH,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain() = MicroEarningSource(id, name, description, packageName, defaultKind, createdAt)

    companion object {
        fun fromDomain(m: MicroEarningSource) = MicroEarningSourceEntity(
            m.id, m.name, m.description, m.packageName, m.defaultKind, m.createdAt
        )
    }
}

@Serializable
@Entity(
    tableName = "micro_earning_entries",
    indices = [Index(value = ["sourceId"]), Index(value = ["timestamp"])]
)
data class MicroEarningEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val title: String,
    val amountPaise: Long = 0,
    val points: Long = 0,
    val kind: MicroEarningKind = MicroEarningKind.CASH,
    val status: MicroEarningStatus = MicroEarningStatus.RECEIVED,
    val timestamp: Long = System.currentTimeMillis(),
    val redeemedAsGiftCardValuePaise: Long = 0,
    val transferredToBankTxId: Long? = null,
    val notes: String = "",
    val detectionMethod: DetectionMethod = DetectionMethod.MANUAL,
    val referenceId: String? = null
) {
    fun toDomain() = MicroEarningEntry(
        id, sourceId, title, amountPaise, points, kind, status, timestamp,
        redeemedAsGiftCardValuePaise, transferredToBankTxId, notes, detectionMethod, referenceId
    )

    companion object {
        fun fromDomain(m: MicroEarningEntry) = MicroEarningEntryEntity(
            m.id, m.sourceId, m.title, m.amountPaise, m.points, m.kind, m.status, m.timestamp,
            m.redeemedAsGiftCardValuePaise, m.transferredToBankTxId, m.notes, m.detectionMethod, m.referenceId
        )
    }
}

@Serializable
@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val linkedBucket: FinancialBucket,
    val targetAmountPaise: Long,
    val targetDateEpochDay: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain() = SavingsGoal(id, name, linkedBucket, targetAmountPaise, targetDateEpochDay, notes, createdAt)

    companion object {
        fun fromDomain(m: SavingsGoal) = SavingsGoalEntity(
            m.id, m.name, m.linkedBucket, m.targetAmountPaise, m.targetDateEpochDay, m.notes, m.createdAt
        )
    }
}

@Serializable
@Entity(tableName = "allocation_rules")
data class AllocationRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceKeyword: String,
    val splits: List<AllocationRuleSplit>,
    val isEnabled: Boolean = true,
    val priority: Int = 0
) {
    fun toDomain() = AllocationRule(id, name, sourceKeyword, splits, isEnabled, priority)

    companion object {
        fun fromDomain(m: AllocationRule) = AllocationRuleEntity(
            m.id, m.name, m.sourceKeyword, m.splits, m.isEnabled, m.priority
        )
    }
}

@Serializable
@Entity(
    tableName = "detected_notifications",
    indices = [Index(value = ["signature"]), Index(value = ["status"])]
)
data class DetectedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val title: String,
    val amountPaise: Long,
    val isCredit: Boolean,
    val isReward: Boolean = false,
    val senderOrMerchant: String,
    val accountSuffix: String = "",
    val referenceId: String? = null,
    val suggestedCategory: String,
    val suggestedType: TransactionType,
    val suggestedBucket: FinancialBucket? = null,
    val confidence: ConfidenceLevel,
    val timestamp: Long,
    val signature: String,
    val status: String = "PENDING_REVIEW"
) {
    fun toDomain() = DetectedNotification(
        id, packageName, appName, title, amountPaise, isCredit, isReward,
        senderOrMerchant, accountSuffix, referenceId, suggestedCategory,
        suggestedType, suggestedBucket, confidence, timestamp, signature, status
    )

    companion object {
        fun fromDomain(m: DetectedNotification) = DetectedNotificationEntity(
            m.id, m.packageName, m.appName, m.title, m.amountPaise, m.isCredit, m.isReward,
            m.senderOrMerchant, m.accountSuffix, m.referenceId, m.suggestedCategory,
            m.suggestedType, m.suggestedBucket, m.confidence, m.timestamp, m.signature, m.status
        )
    }
}
