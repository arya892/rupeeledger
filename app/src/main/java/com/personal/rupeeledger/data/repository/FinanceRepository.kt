package com.personal.rupeeledger.data.repository

import androidx.room.withTransaction
import com.personal.rupeeledger.data.local.AppDatabase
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
import com.personal.rupeeledger.data.preferences.AppPreferencesState
import com.personal.rupeeledger.data.preferences.UserPreferences
import com.personal.rupeeledger.domain.calculator.AllocationEngine
import com.personal.rupeeledger.domain.calculator.DuplicateDetector
import com.personal.rupeeledger.domain.calculator.FinanceCalculator
import com.personal.rupeeledger.domain.calculator.WalletCalculator
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationSplit
import com.personal.rupeeledger.domain.model.BalanceSourceStatus
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.ConfidenceLevel
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.DetectionMethod
import com.personal.rupeeledger.domain.model.DigitalWallet
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.FinancialSnapshot
import com.personal.rupeeledger.domain.model.GiftCard
import com.personal.rupeeledger.domain.model.GiftCardStatus
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.MicroEarningEntry
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.SavingsGoal
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.domain.model.WalletTransaction
import com.personal.rupeeledger.domain.model.WalletTxType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class FinanceRepository(
    val database: AppDatabase,
    val preferences: UserPreferences
) {
    private val bankDao = database.bankAccountDao()
    private val txDao = database.transactionDao()
    private val microDao = database.microEarningDao()
    private val goalDao = database.savingsGoalDao()
    private val ruleDao = database.allocationRuleDao()
    private val detectedDao = database.detectedNotificationDao()
    private val walletDao = database.walletDao()

    val accountsFlow: Flow<List<BankAccount>> = bankDao.observeAll().map { list -> list.map { it.toDomain() } }
    val transactionsFlow: Flow<List<LedgerTransaction>> = txDao.observeAll().map { list -> list.map { it.toDomain() } }
    val microSourcesFlow: Flow<List<MicroEarningSource>> = microDao.observeSources().map { list -> list.map { it.toDomain() } }
    val microEntriesFlow: Flow<List<MicroEarningEntry>> = microDao.observeEntries().map { list -> list.map { it.toDomain() } }
    val goalsFlow: Flow<List<SavingsGoal>> = goalDao.observeAll().map { list -> list.map { it.toDomain() } }
    val rulesFlow: Flow<List<AllocationRule>> = ruleDao.observeAll().map { list -> list.map { it.toDomain() } }
    val pendingNotificationsFlow: Flow<List<DetectedNotification>> = detectedDao.observePending().map { list -> list.map { it.toDomain() } }
    val walletsFlow: Flow<List<DigitalWallet>> = walletDao.observeWallets().map { list -> list.map { it.toDomain() } }
    val giftCardsFlow: Flow<List<GiftCard>> = walletDao.observeGiftCards().map { list -> list.map { it.toDomain() } }
    val walletTransactionsFlow: Flow<List<WalletTransaction>> = walletDao.observeTransactions().map { list -> list.map { it.toDomain() } }
    val prefsFlow: Flow<AppPreferencesState> = preferences.preferencesFlow

    val snapshotFlow: Flow<FinancialSnapshot> = combine(
        accountsFlow,
        transactionsFlow,
        microSourcesFlow,
        microEntriesFlow,
        goalsFlow
    ) { accounts, transactions, sources, entries, goals ->
        FinanceCalculator.calculateSnapshot(
            accounts = accounts,
            transactions = transactions,
            microSources = sources,
            microEntries = entries,
            goals = goals
        )
    }

    // ---- Onboarding / Setup ----

    suspend fun completeOnboarding(
        profileName: String,
        bankName: String,
        accountSuffix: String,
        openingBalancePaise: Long,
        mothersInitialPaise: Long,
        mySavingsInitialPaise: Long,
        availableToSpendInitialPaise: Long
    ) {
        database.withTransaction {
            val existing = bankDao.getAll()
            val primaryAccountId = if (existing.isEmpty()) {
                bankDao.insert(
                    BankAccountEntity(
                        name = bankName.ifBlank { "SBI" },
                        institution = "State Bank of India",
                        accountSuffix = accountSuffix.trim(),
                        openingBalancePaise = openingBalancePaise,
                        isPrimary = true
                    )
                )
            } else {
                existing.first().id
            }

            // Record initial allocations strictly as INTERNAL_TRANSFER / SAVINGS_CONTRIBUTION
            // from UNALLOCATED so bank balance, Total Gained, and Total Spent stay exact.
            val now = System.currentTimeMillis()
            if (mothersInitialPaise > 0L) {
                txDao.insert(
                    LedgerTransactionEntity(
                        title = "Initial Mother's Savings allocation",
                        amountPaise = mothersInitialPaise,
                        timestamp = now,
                        type = TransactionType.SAVINGS_CONTRIBUTION,
                        category = "Savings Allocation",
                        sourceOrMerchant = "Opening Allocation",
                        accountId = primaryAccountId,
                        fromBucket = FinancialBucket.UNALLOCATED,
                        toBucket = FinancialBucket.MOTHERS_SAVINGS,
                        detectionMethod = DetectionMethod.MANUAL,
                        notes = "Allocated from opening bank balance"
                    )
                )
            }
            if (mySavingsInitialPaise > 0L) {
                txDao.insert(
                    LedgerTransactionEntity(
                        title = "Initial My Savings allocation",
                        amountPaise = mySavingsInitialPaise,
                        timestamp = now + 1,
                        type = TransactionType.SAVINGS_CONTRIBUTION,
                        category = "Savings Allocation",
                        sourceOrMerchant = "Opening Allocation",
                        accountId = primaryAccountId,
                        fromBucket = FinancialBucket.UNALLOCATED,
                        toBucket = FinancialBucket.MY_SAVINGS,
                        detectionMethod = DetectionMethod.MANUAL,
                        notes = "Allocated from opening bank balance"
                    )
                )
            }
            if (availableToSpendInitialPaise > 0L) {
                txDao.insert(
                    LedgerTransactionEntity(
                        title = "Initial Available to Spend allocation",
                        amountPaise = availableToSpendInitialPaise,
                        timestamp = now + 2,
                        type = TransactionType.INTERNAL_TRANSFER,
                        category = "Spending Allocation",
                        sourceOrMerchant = "Opening Allocation",
                        accountId = primaryAccountId,
                        fromBucket = FinancialBucket.UNALLOCATED,
                        toBucket = FinancialBucket.AVAILABLE_TO_SPEND,
                        detectionMethod = DetectionMethod.MANUAL,
                        notes = "Allocated from opening bank balance"
                    )
                )
            }
        }
        preferences.setProfileName(profileName)
        preferences.setOnboardingCompleted(true)
    }

    // ---- Bank Accounts ----

    suspend fun saveBankAccount(account: BankAccount): Long {
        return bankDao.insert(BankAccountEntity.fromDomain(account))
    }

    suspend fun updateBankAccount(account: BankAccount) {
        bankDao.update(BankAccountEntity.fromDomain(account))
    }

    suspend fun markAccountReconciled(accountId: Long, actualBalancePaise: Long) {
        val acc = bankDao.getAll().firstOrNull { it.id == accountId } ?: return
        bankDao.update(
            acc.copy(
                lastReconciledBalancePaise = actualBalancePaise,
                lastReconciledAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun reconcileWithAdjustment(
        accountId: Long,
        enteredActualBalancePaise: Long,
        recordedBalancePaise: Long,
        note: String,
        targetBucket: FinancialBucket = FinancialBucket.UNALLOCATED
    ) {
        val diff = enteredActualBalancePaise - recordedBalancePaise
        database.withTransaction {
            if (diff != 0L) {
                val isCredit = diff > 0L
                val absDiff = kotlin.math.abs(diff)
                txDao.insert(
                    LedgerTransactionEntity(
                        title = "Bank balance reconciliation",
                        amountPaise = absDiff,
                        timestamp = System.currentTimeMillis(),
                        type = TransactionType.RECONCILIATION_ADJUSTMENT,
                        category = "Reconciliation",
                        sourceOrMerchant = "Manual Reconciliation",
                        accountId = accountId,
                        fromBucket = if (isCredit) null else targetBucket,
                        toBucket = if (isCredit) targetBucket else null,
                        isCredit = isCredit,
                        detectionMethod = DetectionMethod.RECONCILIATION,
                        notes = note.ifBlank { "Explicit balance reconciliation adjustment" }
                    )
                )
            }
            val acc = bankDao.getAll().firstOrNull { it.id == accountId }
            if (acc != null) {
                bankDao.update(
                    acc.copy(
                        lastReconciledBalancePaise = enteredActualBalancePaise,
                        lastReconciledAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    // ---- Transactions ----

    suspend fun saveTransaction(tx: LedgerTransaction): Long {
        return txDao.insert(LedgerTransactionEntity.fromDomain(tx))
    }

    suspend fun updateTransaction(tx: LedgerTransaction) {
        txDao.update(LedgerTransactionEntity.fromDomain(tx))
    }

    suspend fun deleteTransaction(txId: Long) {
        txDao.deleteById(txId)
    }

    /**
     * Atomically withdraws from a protected savings bucket into Available to Spend
     * AND records the expense — ONLY invoked after explicit user confirmation.
     */
    suspend fun withdrawFromSavingsAndRecordExpense(
        savingsBucket: FinancialBucket,
        transferAmountPaise: Long,
        expenseTx: LedgerTransaction
    ) {
        database.withTransaction {
            val now = expenseTx.timestamp
            txDao.insert(
                LedgerTransactionEntity(
                    title = "Transfer from ${savingsBucket.displayName} for ${expenseTx.title}",
                    amountPaise = transferAmountPaise,
                    timestamp = now - 1,
                    type = TransactionType.SAVINGS_WITHDRAWAL,
                    category = "Savings Withdrawal",
                    sourceOrMerchant = savingsBucket.displayName,
                    accountId = expenseTx.accountId,
                    fromBucket = savingsBucket,
                    toBucket = FinancialBucket.AVAILABLE_TO_SPEND,
                    detectionMethod = DetectionMethod.MANUAL,
                    notes = "User-confirmed withdrawal to cover expense"
                )
            )
            txDao.insert(
                LedgerTransactionEntity.fromDomain(
                    expenseTx.copy(fromBucket = FinancialBucket.AVAILABLE_TO_SPEND)
                )
            )
        }
    }

    suspend fun recordInternalTransfer(
        title: String,
        amountPaise: Long,
        fromBucket: FinancialBucket,
        toBucket: FinancialBucket,
        accountId: Long?,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        val type = when {
            fromBucket.isProtectedSavings && !toBucket.isProtectedSavings -> TransactionType.SAVINGS_WITHDRAWAL
            !fromBucket.isProtectedSavings && toBucket.isProtectedSavings -> TransactionType.SAVINGS_CONTRIBUTION
            else -> TransactionType.INTERNAL_TRANSFER
        }
        txDao.insert(
            LedgerTransactionEntity(
                title = title.ifBlank { "${fromBucket.displayName} → ${toBucket.displayName}" },
                amountPaise = amountPaise,
                timestamp = timestamp,
                type = type,
                category = when (type) {
                    TransactionType.SAVINGS_CONTRIBUTION -> "Savings Contribution"
                    TransactionType.SAVINGS_WITHDRAWAL -> "Savings Withdrawal"
                    else -> "Internal Transfer"
                },
                sourceOrMerchant = "${fromBucket.displayName} to ${toBucket.displayName}",
                accountId = accountId,
                fromBucket = fromBucket,
                toBucket = toBucket,
                detectionMethod = DetectionMethod.MANUAL,
                notes = notes
            )
        )
    }

    // ---- Micro-Earnings ----

    suspend fun saveMicroSource(source: MicroEarningSource): Long {
        return microDao.insertSource(MicroEarningSourceEntity.fromDomain(source))
    }

    suspend fun updateMicroSource(source: MicroEarningSource) {
        microDao.updateSource(MicroEarningSourceEntity.fromDomain(source))
    }

    suspend fun deleteMicroSource(source: MicroEarningSource) {
        database.withTransaction {
            microDao.deleteEntriesBySource(source.id)
            microDao.deleteSource(MicroEarningSourceEntity.fromDomain(source))
        }
    }

    suspend fun saveMicroEntry(entry: MicroEarningEntry): Long {
        return microDao.insertEntry(MicroEarningEntryEntity.fromDomain(entry))
    }

    /** Creates the source if missing (case-insensitive) and logs the micro-earning atomically in one step. */
    suspend fun saveMicroEntryWithSourceName(sourceName: String, entry: MicroEarningEntry): Long {
        return database.withTransaction {
            val clean = sourceName.trim()
            val existing = microDao.getSources().firstOrNull { it.name.trim().equals(clean, ignoreCase = true) }
            val sourceId = existing?.id ?: microDao.insertSource(
                MicroEarningSourceEntity(
                    name = clean,
                    defaultKind = entry.kind
                )
            )
            microDao.insertEntry(MicroEarningEntryEntity.fromDomain(entry.copy(sourceId = sourceId)))
        }
    }

    suspend fun updateMicroEntry(entry: MicroEarningEntry) {
        microDao.updateEntry(MicroEarningEntryEntity.fromDomain(entry))
    }

    suspend fun deleteMicroEntry(entryId: Long) {
        microDao.deleteEntryById(entryId)
    }

    suspend fun markMicroEntryReceived(entry: MicroEarningEntry) {
        microDao.updateEntry(
            MicroEarningEntryEntity.fromDomain(entry.copy(status = MicroEarningStatus.RECEIVED))
        )
    }

    suspend fun redeemMicroEntryAsGiftCard(entry: MicroEarningEntry, giftCardValuePaise: Long) {
        microDao.updateEntry(
            MicroEarningEntryEntity.fromDomain(
                entry.copy(
                    status = MicroEarningStatus.REDEEMED,
                    redeemedAsGiftCardValuePaise = giftCardValuePaise
                )
            )
        )
    }

    /**
     * Records a withdrawal from a tracked platform wallet into a bank account as a TRANSFER
     * (PLATFORM_TO_BANK_WITHDRAWAL) so it is NOT counted as new income a second time.
     */
    suspend fun withdrawPlatformToBank(
        source: MicroEarningSource,
        amountPaise: Long,
        targetBankAccountId: Long,
        targetBucket: FinancialBucket = FinancialBucket.UNALLOCATED,
        referenceId: String? = null,
        notes: String = ""
    ): Long {
        return txDao.insert(
            LedgerTransactionEntity(
                title = "Withdrawal from ${source.name}",
                amountPaise = amountPaise,
                timestamp = System.currentTimeMillis(),
                type = TransactionType.PLATFORM_TO_BANK_WITHDRAWAL,
                category = "Platform Withdrawal",
                sourceOrMerchant = source.name,
                accountId = targetBankAccountId,
                toBucket = targetBucket,
                microSourceId = source.id,
                referenceId = referenceId?.takeIf { it.isNotBlank() },
                detectionMethod = DetectionMethod.MANUAL,
                notes = notes.ifBlank { "Transfer from ${source.name} wallet to bank (not counted as new income)" }
            )
        )
    }

    // ---- Savings Goals ----

    suspend fun saveGoal(goal: SavingsGoal): Long = goalDao.insert(SavingsGoalEntity.fromDomain(goal))
    suspend fun updateGoal(goal: SavingsGoal) = goalDao.update(SavingsGoalEntity.fromDomain(goal))
    suspend fun deleteGoal(goal: SavingsGoal) = goalDao.delete(SavingsGoalEntity.fromDomain(goal))

    // ---- Allocation Rules ----

    suspend fun saveRule(rule: AllocationRule): Long = ruleDao.insert(AllocationRuleEntity.fromDomain(rule))
    suspend fun updateRule(rule: AllocationRule) = ruleDao.update(AllocationRuleEntity.fromDomain(rule))
    suspend fun deleteRule(rule: AllocationRule) = ruleDao.delete(AllocationRuleEntity.fromDomain(rule))

    // ---- Automatic Notification Detection ----

    /**
     * Processes a parsed financial notification:
     * 1. Rejects duplicates against existing ledger AND pending review queue.
     * 2. Optionally auto-records HIGH confidence entries if user explicitly opted in.
     * 3. Otherwise queues for user review & confirmation.
     */
    suspend fun ingestDetectedNotification(candidate: DetectedNotification): Boolean {
        val prefs = preferences.preferencesFlow.first()
        val windowMs = prefs.duplicateWindowMinutes * 60 * 1000L
        val existingTx = txDao.getAll().map { it.toDomain() }
        val existingQueue = detectedDao.getAll().map { it.toDomain() }

        if (DuplicateDetector.isDuplicateInLedger(candidate, existingTx, windowMs)) {
            return false
        }
        if (DuplicateDetector.isDuplicateInQueue(candidate, existingQueue, windowMs)) {
            return false
        }

        // If user opted in to auto-record high-confidence bank credits/debits:
        if (prefs.autoRecordHighConfidence &&
            candidate.confidence == ConfidenceLevel.HIGH &&
            !candidate.isReward
        ) {
            val accounts = bankDao.getAll().map { it.toDomain() }
            val matchedAccount = matchBankAccount(candidate.accountSuffix, accounts)
            val rules = ruleDao.getAll().map { it.toDomain() }
            val splits = if (candidate.isCredit) {
                AllocationEngine.findMatchingRule(candidate.senderOrMerchant, rules)
                    ?.let { AllocationEngine.computeSplits(candidate.amountPaise, it) }
                    .orEmpty()
            } else emptyList()

            database.withTransaction {
                val txId = txDao.insert(
                    LedgerTransactionEntity(
                        title = candidate.senderOrMerchant.ifBlank { candidate.title },
                        amountPaise = candidate.amountPaise,
                        timestamp = candidate.timestamp,
                        type = if (candidate.isCredit) TransactionType.INCOME else TransactionType.EXPENSE,
                        category = candidate.suggestedCategory,
                        sourceOrMerchant = candidate.senderOrMerchant,
                        accountId = matchedAccount?.id,
                        fromBucket = if (!candidate.isCredit) FinancialBucket.AVAILABLE_TO_SPEND else null,
                        toBucket = if (candidate.isCredit && splits.isEmpty()) {
                            candidate.suggestedBucket ?: FinancialBucket.UNALLOCATED
                        } else null,
                        splits = splits,
                        isCredit = candidate.isCredit,
                        referenceId = candidate.referenceId,
                        detectionMethod = DetectionMethod.NOTIFICATION_AUTO,
                        notificationSignature = candidate.signature,
                        notes = "Auto-detected from ${candidate.appName}"
                    )
                )
                if (txId > 0L) {
                    detectedDao.insert(
                        DetectedNotificationEntity.fromDomain(candidate.copy(status = "CONFIRMED"))
                    )
                }
            }
            return true
        }

        detectedDao.insert(DetectedNotificationEntity.fromDomain(candidate))
        return true
    }

    suspend fun confirmDetectedAsBankTx(
        detected: DetectedNotification,
        accountId: Long?,
        type: TransactionType,
        category: String,
        title: String,
        fromBucket: FinancialBucket?,
        toBucket: FinancialBucket?,
        splits: List<AllocationSplit> = emptyList(),
        notes: String = ""
    ) {
        database.withTransaction {
            txDao.insert(
                LedgerTransactionEntity(
                    title = title.ifBlank { detected.senderOrMerchant },
                    amountPaise = detected.amountPaise,
                    timestamp = detected.timestamp,
                    type = type,
                    category = category,
                    sourceOrMerchant = detected.senderOrMerchant,
                    accountId = accountId,
                    fromBucket = fromBucket,
                    toBucket = if (splits.isEmpty()) toBucket else null,
                    splits = splits,
                    isCredit = detected.isCredit,
                    referenceId = detected.referenceId,
                    detectionMethod = DetectionMethod.NOTIFICATION_CONFIRMED,
                    notificationSignature = detected.signature,
                    notes = notes.ifBlank { "Confirmed from ${detected.appName} notification" }
                )
            )
            detectedDao.updateStatus(detected.id, "CONFIRMED")
        }
    }

    suspend fun confirmDetectedAsMicroEarning(
        detected: DetectedNotification,
        sourceId: Long,
        status: MicroEarningStatus = MicroEarningStatus.RECEIVED
    ) {
        database.withTransaction {
            microDao.insertEntry(
                MicroEarningEntryEntity(
                    sourceId = sourceId,
                    title = detected.title.ifBlank { detected.senderOrMerchant },
                    amountPaise = detected.amountPaise,
                    kind = MicroEarningKind.CASH,
                    status = status,
                    timestamp = detected.timestamp,
                    notes = "Detected from ${detected.appName}",
                    detectionMethod = DetectionMethod.NOTIFICATION_CONFIRMED,
                    referenceId = detected.referenceId
                )
            )
            detectedDao.updateStatus(detected.id, "CONFIRMED")
        }
    }

    suspend fun dismissDetectedNotification(detectedId: Long) {
        detectedDao.updateStatus(detectedId, "DISMISSED")
    }

    fun matchBankAccount(suffix: String, accounts: List<BankAccount>): BankAccount? {
        if (accounts.isEmpty()) return null
        if (suffix.isNotBlank()) {
            val exact = accounts.firstOrNull {
                it.accountSuffix.isNotBlank() && it.accountSuffix.endsWith(suffix.takeLast(4))
            }
            if (exact != null) return exact
        }
        return accounts.firstOrNull { it.isPrimary } ?: accounts.first()
    }

    // ---- Digital Wallets & Gift Cards (strictly separate from SBI / Savings) ----

    suspend fun addDigitalWallet(wallet: DigitalWallet): Result<Long> {
        val existing = walletDao.getWallets().map { it.toDomain() }
        if (WalletCalculator.isDuplicateWallet(wallet, existing)) {
            return Result.failure(IllegalArgumentException("A wallet with this name, platform, and type already exists."))
        }
        if (wallet.currentBalancePaise < 0L) {
            return Result.failure(IllegalArgumentException("Wallet balance cannot be negative."))
        }
        val now = System.currentTimeMillis()
        val id = database.withTransaction {
            val newId = walletDao.insertWallet(
                DigitalWalletEntity.fromDomain(wallet.copy(dateAdded = now, lastUpdated = now))
            )
            if (wallet.walletType.isMonetaryEligible && wallet.currentBalancePaise > 0L) {
                walletDao.insertTransaction(
                    WalletTransactionEntity(
                        description = "Initial balance for ${wallet.name}",
                        amountPaise = wallet.currentBalancePaise,
                        platform = wallet.platform,
                        walletId = newId,
                        timestamp = now,
                        type = WalletTxType.BALANCE_ADDED,
                        remainingBalancePaise = wallet.currentBalancePaise,
                        isInflow = true,
                        notes = wallet.notes
                    )
                )
            }
            newId
        }
        return Result.success(id)
    }

    suspend fun updateDigitalWallet(wallet: DigitalWallet, previousBalancePaise: Long): Result<Unit> {
        if (wallet.currentBalancePaise < 0L) {
            return Result.failure(IllegalArgumentException("Wallet balance cannot be negative."))
        }
        val existing = walletDao.getWallets().map { it.toDomain() }
        if (WalletCalculator.isDuplicateWallet(wallet, existing)) {
            return Result.failure(IllegalArgumentException("Another wallet already uses that name, platform, and type."))
        }
        val now = System.currentTimeMillis()
        database.withTransaction {
            walletDao.updateWallet(DigitalWalletEntity.fromDomain(wallet.copy(lastUpdated = now)))
            val delta = wallet.currentBalancePaise - previousBalancePaise
            if (delta != 0L && wallet.walletType.isMonetaryEligible) {
                walletDao.insertTransaction(
                    WalletTransactionEntity(
                        description = "Balance updated (${wallet.name})",
                        amountPaise = kotlin.math.abs(delta),
                        platform = wallet.platform,
                        walletId = wallet.id,
                        timestamp = now,
                        type = WalletTxType.BALANCE_ADJUSTMENT,
                        remainingBalancePaise = wallet.currentBalancePaise,
                        isInflow = delta > 0L,
                        notes = "Manual balance update"
                    )
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun updateWalletBalanceManually(
        walletId: Long,
        newBalancePaise: Long,
        note: String = "",
        sourceStatus: BalanceSourceStatus = BalanceSourceStatus.MANUAL
    ): Result<Unit> {
        if (newBalancePaise < 0L) {
            return Result.failure(IllegalArgumentException("Balance cannot be negative."))
        }
        val current = walletDao.getWalletById(walletId) ?: return Result.failure(IllegalStateException("Wallet not found."))
        val delta = newBalancePaise - current.currentBalancePaise
        val now = System.currentTimeMillis()
        database.withTransaction {
            walletDao.updateWallet(
                current.copy(
                    currentBalancePaise = newBalancePaise,
                    lastUpdated = now,
                    balanceSourceStatus = sourceStatus
                )
            )
            if (delta != 0L && current.walletType.isMonetaryEligible) {
                walletDao.insertTransaction(
                    WalletTransactionEntity(
                        description = if (delta > 0L) "Balance added (${current.name})" else "Balance adjustment (${current.name})",
                        amountPaise = kotlin.math.abs(delta),
                        platform = current.platform,
                        walletId = walletId,
                        timestamp = now,
                        type = if (delta > 0L) WalletTxType.BALANCE_ADDED else WalletTxType.BALANCE_ADJUSTMENT,
                        remainingBalancePaise = newBalancePaise,
                        isInflow = delta > 0L,
                        notes = note.trim().ifBlank { "Manual balance update" }
                    )
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun deleteDigitalWallet(wallet: DigitalWallet) {
        database.withTransaction {
            walletDao.deleteTransactionsForWallet(wallet.id)
            walletDao.deleteWallet(DigitalWalletEntity.fromDomain(wallet))
        }
    }

    /** Records an explicit transfer from a tracked cash wallet into a bank account (never double-counted as income). */
    suspend fun transferWalletToBank(
        wallet: DigitalWallet,
        amountPaise: Long,
        targetBankAccountId: Long,
        targetBucket: FinancialBucket = FinancialBucket.UNALLOCATED,
        note: String = ""
    ): Result<Unit> {
        if (amountPaise <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
        if (!wallet.walletType.isMonetaryEligible) {
            return Result.failure(IllegalArgumentException("Reward points cannot be transferred as cash."))
        }
        if (amountPaise > wallet.currentBalancePaise) {
            return Result.failure(IllegalArgumentException("Insufficient wallet balance."))
        }
        val now = System.currentTimeMillis()
        val remaining = wallet.currentBalancePaise - amountPaise
        database.withTransaction {
            val bankTxId = txDao.insert(
                LedgerTransactionEntity(
                    title = "Transfer from ${wallet.name} (${wallet.platform})",
                    amountPaise = amountPaise,
                    timestamp = now,
                    type = TransactionType.PLATFORM_TO_BANK_WITHDRAWAL,
                    category = "Wallet Transfer",
                    sourceOrMerchant = wallet.platform,
                    accountId = targetBankAccountId,
                    toBucket = targetBucket,
                    detectionMethod = DetectionMethod.MANUAL,
                    notes = note.trim().ifBlank { "Internal transfer from digital wallet (not new income)" }
                )
            )
            walletDao.updateWallet(
                DigitalWalletEntity.fromDomain(
                    wallet.copy(currentBalancePaise = remaining, lastUpdated = now)
                )
            )
            walletDao.insertTransaction(
                WalletTransactionEntity(
                    description = "Transferred to bank (${wallet.name})",
                    amountPaise = amountPaise,
                    platform = wallet.platform,
                    walletId = wallet.id,
                    timestamp = now,
                    type = WalletTxType.TRANSFER_TO_BANK,
                    remainingBalancePaise = remaining,
                    isInflow = false,
                    linkedBankTxId = bankTxId,
                    notes = note.trim().ifBlank { "Recorded as internal transfer, not new income" }
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun addGiftCard(card: GiftCard): Result<Long> {
        if (card.originalValuePaise <= 0L) {
            return Result.failure(IllegalArgumentException("Original value must be greater than ₹0."))
        }
        if (card.remainingValuePaise < 0L || card.remainingValuePaise > card.originalValuePaise) {
            return Result.failure(IllegalArgumentException("Remaining value must be between ₹0 and original value."))
        }
        val existing = walletDao.getGiftCards().map { it.toDomain() }
        if (WalletCalculator.isDuplicateGiftCard(card, existing)) {
            return Result.failure(IllegalArgumentException("An identical gift card was already logged for today."))
        }
        val effStatus = WalletCalculator.effectiveStatus(card)
        val id = database.withTransaction {
            val newId = walletDao.insertGiftCard(GiftCardEntity.fromDomain(card.copy(status = effStatus)))
            walletDao.insertTransaction(
                WalletTransactionEntity(
                    description = "${card.voucherName} received",
                    amountPaise = card.originalValuePaise,
                    platform = card.platform,
                    giftCardId = newId,
                    timestamp = card.dateReceived,
                    type = if (card.isVoucher) WalletTxType.VOUCHER_RECEIVED else WalletTxType.GIFT_CARD_RECEIVED,
                    remainingBalancePaise = card.remainingValuePaise,
                    isInflow = true,
                    notes = card.notes
                )
            )
            newId
        }
        return Result.success(id)
    }

    suspend fun redeemGiftCardAmount(
        cardId: Long,
        redeemAmountPaise: Long,
        description: String = "",
        note: String = ""
    ): Result<Unit> {
        val entity = walletDao.getGiftCardById(cardId) ?: return Result.failure(IllegalStateException("Gift card not found."))
        val card = entity.toDomain()
        val eff = WalletCalculator.effectiveStatus(card)
        if (eff == GiftCardStatus.EXPIRED) {
            return Result.failure(IllegalArgumentException("Cannot redeem an expired voucher."))
        }
        if (redeemAmountPaise <= 0L) {
            return Result.failure(IllegalArgumentException("Redemption amount must be positive."))
        }
        if (redeemAmountPaise > card.remainingValuePaise) {
            return Result.failure(IllegalArgumentException("Amount exceeds remaining balance."))
        }
        val newRemaining = card.remainingValuePaise - redeemAmountPaise
        val newStatus = if (newRemaining == 0L) GiftCardStatus.FULLY_REDEEMED else GiftCardStatus.PARTIALLY_REDEEMED
        val txType = if (newRemaining == 0L && card.remainingValuePaise == card.originalValuePaise) {
            WalletTxType.AMOUNT_REDEEMED
        } else {
            WalletTxType.PARTIAL_REDEMPTION
        }
        database.withTransaction {
            walletDao.updateGiftCard(entity.copy(remainingValuePaise = newRemaining, status = newStatus))
            walletDao.insertTransaction(
                WalletTransactionEntity(
                    description = description.trim().ifBlank { "Redeemed from ${card.voucherName}" },
                    amountPaise = redeemAmountPaise,
                    platform = card.platform,
                    giftCardId = card.id,
                    timestamp = System.currentTimeMillis(),
                    type = txType,
                    remainingBalancePaise = newRemaining,
                    isInflow = false,
                    notes = note.trim()
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun markGiftCardExpired(card: GiftCard) {
        val existing = walletDao.getGiftCardById(card.id) ?: return
        database.withTransaction {
            walletDao.updateGiftCard(existing.copy(status = GiftCardStatus.EXPIRED))
            if (existing.remainingValuePaise > 0L) {
                walletDao.insertTransaction(
                    WalletTransactionEntity(
                        description = "${card.voucherName} expired",
                        amountPaise = existing.remainingValuePaise,
                        platform = card.platform,
                        giftCardId = card.id,
                        timestamp = System.currentTimeMillis(),
                        type = WalletTxType.EXPIRY,
                        remainingBalancePaise = 0L,
                        isInflow = false,
                        notes = "Marked expired; excluded from active eligible balance"
                    )
                )
            }
        }
    }

    suspend fun deleteGiftCard(card: GiftCard) {
        database.withTransaction {
            walletDao.deleteTransactionsForGiftCard(card.id)
            walletDao.deleteGiftCard(GiftCardEntity.fromDomain(card))
        }
    }

    suspend fun updateWalletTransaction(updated: WalletTransaction): Result<Unit> {
        val old = walletDao.getTransactionById(updated.id) ?: return Result.failure(IllegalStateException("Record not found."))
        if (updated.amountPaise <= 0L) return Result.failure(IllegalArgumentException("Amount must be positive."))
        val oldSigned = if (old.isInflow) old.amountPaise else -old.amountPaise
        val newSigned = if (updated.isInflow) updated.amountPaise else -updated.amountPaise
        val delta = newSigned - oldSigned
        database.withTransaction {
            var newRemaining = updated.remainingBalancePaise
            if (delta != 0L && old.walletId != null) {
                walletDao.getWalletById(old.walletId)?.let { w ->
                    newRemaining = (w.currentBalancePaise + delta).coerceAtLeast(0L)
                    walletDao.updateWallet(w.copy(currentBalancePaise = newRemaining, lastUpdated = System.currentTimeMillis()))
                }
            } else if (delta != 0L && old.giftCardId != null) {
                walletDao.getGiftCardById(old.giftCardId)?.let { gc ->
                    newRemaining = (gc.remainingValuePaise + delta).coerceIn(0L, gc.originalValuePaise)
                    val st = WalletCalculator.effectiveStatus(gc.toDomain().copy(remainingValuePaise = newRemaining))
                    walletDao.updateGiftCard(gc.copy(remainingValuePaise = newRemaining, status = st))
                }
            }
            walletDao.updateTransaction(WalletTransactionEntity.fromDomain(updated.copy(remainingBalancePaise = newRemaining)))
        }
        return Result.success(Unit)
    }

    suspend fun deleteWalletTransaction(tx: WalletTransaction) {
        database.withTransaction {
            val signed = if (tx.isInflow) tx.amountPaise else -tx.amountPaise
            // Revert impact atomically so wallet/gift-card balance remains single-source-of-truth consistent.
            if (tx.walletId != null) {
                walletDao.getWalletById(tx.walletId)?.let { w ->
                    val reverted = (w.currentBalancePaise - signed).coerceAtLeast(0L)
                    walletDao.updateWallet(w.copy(currentBalancePaise = reverted, lastUpdated = System.currentTimeMillis()))
                }
            } else if (tx.giftCardId != null && tx.type != WalletTxType.GIFT_CARD_RECEIVED && tx.type != WalletTxType.VOUCHER_RECEIVED) {
                walletDao.getGiftCardById(tx.giftCardId)?.let { gc ->
                    val reverted = (gc.remainingValuePaise - signed).coerceIn(0L, gc.originalValuePaise)
                    val st = WalletCalculator.effectiveStatus(gc.toDomain().copy(remainingValuePaise = reverted, status = GiftCardStatus.ACTIVE))
                    walletDao.updateGiftCard(gc.copy(remainingValuePaise = reverted, status = st))
                }
            }
            walletDao.deleteTransactionById(tx.id)
        }
    }
}
