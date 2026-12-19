package com.personal.rupeeledger.domain.model

import kotlinx.serialization.Serializable

enum class FinancialBucket(val displayName: String, val isProtectedSavings: Boolean) {
    MOTHERS_SAVINGS("Mother's Savings", true),
    MY_SAVINGS("My Savings", true),
    AVAILABLE_TO_SPEND("Available to Spend", false),
    UNALLOCATED("Unallocated Bank Funds", false)
}

enum class TransactionType(val displayName: String, val isBankLedgerType: Boolean) {
    INCOME("Income", true),
    EXPENSE("Expense", true),
    INTERNAL_TRANSFER("Internal Transfer", true),
    SAVINGS_CONTRIBUTION("Savings Contribution", true),
    SAVINGS_WITHDRAWAL("Savings Withdrawal", true),
    PLATFORM_TO_BANK_WITHDRAWAL("Platform Withdrawal", true),
    RECONCILIATION_ADJUSTMENT("Reconciliation Adjustment", true),
    MICRO_EARNING("Micro-Earning", false),
    PENDING_REWARD("Pending Reward", false),
    REWARD_POINTS("Reward Points", false),
    GIFT_CARD_REDEMPTION("Gift-Card Redemption", false)
}

enum class DetectionMethod(val displayName: String) {
    MANUAL("Manual"),
    NOTIFICATION_AUTO("Auto (Notification)"),
    NOTIFICATION_CONFIRMED("Confirmed (Notification)"),
    RECONCILIATION("Reconciliation")
}

enum class MicroEarningStatus(val displayName: String) {
    PENDING("Pending"),
    RECEIVED("Received"),
    REDEEMED("Redeemed")
}

enum class MicroEarningKind(val displayName: String) {
    CASH("Cash / Wallet"),
    REWARD_POINTS("Reward Points"),
    GIFT_CARD("Gift Card")
}

enum class AllocationMode(val displayName: String) {
    PERCENTAGE("Percentage (%)"),
    FIXED_AMOUNT("Fixed Amount (₹)")
}

enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

enum class ThemeMode(val displayName: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class TimeRange(val displayName: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    ALL("All Time")
}

@Serializable
data class AllocationSplit(
    val bucket: FinancialBucket,
    val amountPaise: Long
)

@Serializable
data class AllocationRuleSplit(
    val bucket: FinancialBucket,
    val mode: AllocationMode,
    /** Percentage 0..100 when mode == PERCENTAGE, or amount in paise when mode == FIXED_AMOUNT. */
    val value: Long
)

data class BankAccount(
    val id: Long = 0,
    val name: String,
    val institution: String = "",
    val accountSuffix: String = "",
    val openingBalancePaise: Long = 0,
    val isPrimary: Boolean = false,
    val lastReconciledBalancePaise: Long? = null,
    val lastReconciledAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class LedgerTransaction(
    val id: Long = 0,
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
    /** Optional split allocation for INCOME or PLATFORM_TO_BANK_WITHDRAWAL. Remainder goes to UNALLOCATED. */
    val splits: List<AllocationSplit> = emptyList(),
    /** Used for RECONCILIATION_ADJUSTMENT: true adds to bank, false subtracts from bank. */
    val isCredit: Boolean = true,
    /** Optional link to a micro-earning source id when PLATFORM_TO_BANK_WITHDRAWAL. */
    val microSourceId: Long? = null,
    /** Optional link to a micro-earning entry id to keep history auditable. */
    val linkedMicroEntryId: Long? = null,
    val referenceId: String? = null,
    val detectionMethod: DetectionMethod = DetectionMethod.MANUAL,
    val notificationSignature: String? = null,
    val notes: String = "",
    /** Points count when type == REWARD_POINTS (kept separate from INR cash). */
    val pointsCount: Long = 0
)

data class MicroEarningSource(
    val id: Long = 0,
    val name: String,
    val description: String = "",
    val packageName: String? = null,
    val defaultKind: MicroEarningKind = MicroEarningKind.CASH,
    val createdAt: Long = System.currentTimeMillis()
)

data class MicroEarningEntry(
    val id: Long = 0,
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
)

data class SavingsGoal(
    val id: Long = 0,
    val name: String,
    val linkedBucket: FinancialBucket,
    val targetAmountPaise: Long,
    val targetDateEpochDay: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class AllocationRule(
    val id: Long = 0,
    val name: String,
    val sourceKeyword: String,
    val splits: List<AllocationRuleSplit>,
    val isEnabled: Boolean = true,
    val priority: Int = 0
)

data class DetectedNotification(
    val id: Long = 0,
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
    val status: String = "PENDING_REVIEW" // PENDING_REVIEW, CONFIRMED, DISMISSED
)

data class BankAccountBalance(
    val account: BankAccount,
    val currentBalancePaise: Long,
    val totalCreditsPaise: Long,
    val totalDebitsPaise: Long
)

data class BucketSummary(
    val bucket: FinancialBucket,
    val currentBalancePaise: Long,
    val totalInPaise: Long,
    val totalOutPaise: Long
)

data class SavingsGoalProgress(
    val goal: SavingsGoal,
    val currentSavedPaise: Long,
    val remainingPaise: Long,
    val progressFraction: Float
)

data class SourceMicroSummary(
    val source: MicroEarningSource,
    val lifetimeCashPaise: Long,
    val receivedCashPaise: Long,
    val pendingCashPaise: Long,
    val withdrawnToBankPaise: Long,
    val currentWalletBalancePaise: Long,
    val rewardPoints: Long,
    val giftCardValuePaise: Long
)

data class MicroEarningsSnapshot(
    val totalLifetimeCashPaise: Long,
    val totalReceivedCashPaise: Long,
    val totalPendingCashPaise: Long,
    val totalWithdrawnToBankPaise: Long,
    val currentPlatformWalletPaise: Long,
    val totalRewardPoints: Long,
    val totalGiftCardValuePaise: Long,
    val todayCashPaise: Long,
    val weekCashPaise: Long,
    val monthCashPaise: Long,
    val sourceSummaries: List<SourceMicroSummary>
)

data class FinancialSnapshot(
    val totalBankBalancePaise: Long,
    val totalOpeningBalancePaise: Long,
    val totalGainedPaise: Long,
    val totalSpentPaise: Long,
    val mothersSavings: BucketSummary,
    val mySavings: BucketSummary,
    val availableToSpend: BucketSummary,
    val unallocatedBankFunds: BucketSummary,
    val netChangePaise: Long,
    val totalSavingsPaise: Long,
    val bankBalances: List<BankAccountBalance>,
    val goalProgressList: List<SavingsGoalProgress>,
    val microEarnings: MicroEarningsSnapshot,
    val reconciliationDiffPaise: Long,
    val isReconciled: Boolean
)
