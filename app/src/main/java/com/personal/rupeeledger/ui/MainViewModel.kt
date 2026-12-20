package com.personal.rupeeledger.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personal.rupeeledger.data.preferences.AppPreferencesState
import com.personal.rupeeledger.data.repository.FinanceRepository
import com.personal.rupeeledger.domain.calculator.FinanceCalculator
import com.personal.rupeeledger.domain.calculator.WalletCalculator
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationSplit
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.DigitalWallet
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.FinancialSnapshot
import com.personal.rupeeledger.domain.model.GiftCard
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.MicroEarningEntry
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.SavingsGoal
import com.personal.rupeeledger.domain.model.ThemeMode
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.domain.model.WalletSnapshot
import com.personal.rupeeledger.domain.model.WalletTransaction
import com.personal.rupeeledger.util.BackupManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val isLoading: Boolean = true,
    val prefs: AppPreferencesState = AppPreferencesState(),
    val accounts: List<BankAccount> = emptyList(),
    val transactions: List<LedgerTransaction> = emptyList(),
    val microSources: List<MicroEarningSource> = emptyList(),
    val microEntries: List<MicroEarningEntry> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val rules: List<AllocationRule> = emptyList(),
    val pendingNotifications: List<DetectedNotification> = emptyList(),
    val snapshot: FinancialSnapshot = FinanceCalculator.calculateSnapshot(
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
    ),
    val wallets: List<DigitalWallet> = emptyList(),
    val giftCards: List<GiftCard> = emptyList(),
    val walletTransactions: List<WalletTransaction> = emptyList(),
    val walletSnapshot: WalletSnapshot = WalletCalculator.calculateSnapshot(emptyList(), emptyList(), emptyList())
)

class MainViewModel(val repository: FinanceRepository) : ViewModel() {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        combine(
            repository.prefsFlow,
            repository.accountsFlow,
            repository.transactionsFlow,
            repository.microSourcesFlow
        ) { prefs, accounts, txs, sources -> Quad(prefs, accounts, txs, sources) },
        combine(
            repository.microEntriesFlow,
            repository.goalsFlow,
            repository.rulesFlow,
            repository.pendingNotificationsFlow
        ) { entries, goals, rules, pending -> Quad(entries, goals, rules, pending) },
        combine(
            repository.walletsFlow,
            repository.giftCardsFlow,
            repository.walletTransactionsFlow
        ) { wallets, cards, wtxs -> Triple(wallets, cards, wtxs) }
    ) { first, second, third ->
        val snapshot = FinanceCalculator.calculateSnapshot(
            accounts = first.second,
            transactions = first.third,
            microSources = first.fourth,
            microEntries = second.first,
            goals = second.second
        )
        val walletSnap = WalletCalculator.calculateSnapshot(
            wallets = third.first,
            giftCards = third.second,
            transactions = third.third
        )
        MainUiState(
            isLoading = false,
            prefs = first.first,
            accounts = first.second,
            transactions = first.third,
            microSources = first.fourth,
            microEntries = second.first,
            goals = second.second,
            rules = second.third,
            pendingNotifications = second.fourth,
            snapshot = snapshot,
            wallets = third.first,
            giftCards = third.second,
            walletTransactions = third.third,
            walletSnapshot = walletSnap
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun completeOnboarding(
        profileName: String,
        bankName: String,
        accountSuffix: String,
        openingBalancePaise: Long,
        mothersInitialPaise: Long,
        mySavingsInitialPaise: Long,
        availableToSpendInitialPaise: Long
    ) = viewModelScope.launch {
        repository.completeOnboarding(
            profileName, bankName, accountSuffix,
            openingBalancePaise, mothersInitialPaise, mySavingsInitialPaise, availableToSpendInitialPaise
        )
        _messages.tryEmit("Setup complete! Ready to track your money accurately.")
    }

    fun saveTransaction(tx: LedgerTransaction, isEdit: Boolean = false) = viewModelScope.launch {
        if (isEdit) {
            repository.updateTransaction(tx)
            _messages.tryEmit("Transaction updated")
        } else {
            repository.saveTransaction(tx)
            _messages.tryEmit("${tx.type.displayName} recorded")
        }
    }

    fun withdrawFromSavingsAndRecordExpense(
        savingsBucket: FinancialBucket,
        transferAmountPaise: Long,
        expenseTx: LedgerTransaction
    ) = viewModelScope.launch {
        repository.withdrawFromSavingsAndRecordExpense(savingsBucket, transferAmountPaise, expenseTx)
        _messages.tryEmit("Savings withdrawal and expense recorded")
    }

    fun deleteTransaction(txId: Long) = viewModelScope.launch {
        repository.deleteTransaction(txId)
        _messages.tryEmit("Transaction deleted and balances updated")
    }

    fun recordInternalTransfer(
        title: String,
        amountPaise: Long,
        fromBucket: FinancialBucket,
        toBucket: FinancialBucket,
        accountId: Long?,
        notes: String = ""
    ) = viewModelScope.launch {
        repository.recordInternalTransfer(title, amountPaise, fromBucket, toBucket, accountId, notes)
        _messages.tryEmit("Internal transfer recorded")
    }

    fun saveMicroSource(source: MicroEarningSource) = viewModelScope.launch {
        if (source.id == 0L) repository.saveMicroSource(source) else repository.updateMicroSource(source)
        _messages.tryEmit("Source saved")
    }

    fun deleteMicroSource(source: MicroEarningSource) = viewModelScope.launch {
        repository.deleteMicroSource(source)
        _messages.tryEmit("Source removed")
    }

    fun saveMicroEntry(entry: MicroEarningEntry) = viewModelScope.launch {
        if (entry.id == 0L) repository.saveMicroEntry(entry) else repository.updateMicroEntry(entry)
        _messages.tryEmit("Micro-earning saved")
    }

    fun saveMicroEntryWithSourceName(sourceName: String, entry: MicroEarningEntry) = viewModelScope.launch {
        repository.saveMicroEntryWithSourceName(sourceName, entry)
        _messages.tryEmit("Micro-earning saved")
    }

    fun deleteMicroEntry(entryId: Long) = viewModelScope.launch {
        repository.deleteMicroEntry(entryId)
        _messages.tryEmit("Micro-earning deleted")
    }

    fun markMicroEntryReceived(entry: MicroEarningEntry) = viewModelScope.launch {
        repository.markMicroEntryReceived(entry)
        _messages.tryEmit("Marked as received")
    }

    fun redeemMicroEntryAsGiftCard(entry: MicroEarningEntry, valuePaise: Long) = viewModelScope.launch {
        repository.redeemMicroEntryAsGiftCard(entry, valuePaise)
        _messages.tryEmit("Redeemed as gift card (off-bank)")
    }

    fun withdrawPlatformToBank(
        source: MicroEarningSource,
        amountPaise: Long,
        targetBankAccountId: Long,
        targetBucket: FinancialBucket,
        referenceId: String?,
        notes: String
    ) = viewModelScope.launch {
        repository.withdrawPlatformToBank(source, amountPaise, targetBankAccountId, targetBucket, referenceId, notes)
        _messages.tryEmit("Platform withdrawal transferred to bank")
    }

    fun saveGoal(goal: SavingsGoal) = viewModelScope.launch {
        if (goal.id == 0L) repository.saveGoal(goal) else repository.updateGoal(goal)
        _messages.tryEmit("Savings goal saved")
    }

    fun deleteGoal(goal: SavingsGoal) = viewModelScope.launch {
        repository.deleteGoal(goal)
        _messages.tryEmit("Goal deleted")
    }

    fun saveRule(rule: AllocationRule) = viewModelScope.launch {
        if (rule.id == 0L) repository.saveRule(rule) else repository.updateRule(rule)
        _messages.tryEmit("Allocation rule saved")
    }

    fun deleteRule(rule: AllocationRule) = viewModelScope.launch {
        repository.deleteRule(rule)
        _messages.tryEmit("Rule deleted")
    }

    fun saveBankAccount(account: BankAccount) = viewModelScope.launch {
        if (account.id == 0L) repository.saveBankAccount(account) else repository.updateBankAccount(account)
        _messages.tryEmit("Bank account saved")
    }

    fun reconcileAccount(
        accountId: Long,
        enteredActualPaise: Long,
        recordedPaise: Long,
        createAdjustment: Boolean,
        note: String,
        targetBucket: FinancialBucket = FinancialBucket.UNALLOCATED
    ) = viewModelScope.launch {
        if (createAdjustment) {
            repository.reconcileWithAdjustment(accountId, enteredActualPaise, recordedPaise, note, targetBucket)
            _messages.tryEmit("Balance reconciled with adjustment entry")
        } else {
            repository.markAccountReconciled(accountId, enteredActualPaise)
            _messages.tryEmit("Reconciliation check saved")
        }
    }

    fun confirmDetectedBankTx(
        detected: DetectedNotification,
        accountId: Long?,
        type: TransactionType,
        category: String,
        title: String,
        fromBucket: FinancialBucket?,
        toBucket: FinancialBucket?,
        splits: List<AllocationSplit> = emptyList(),
        notes: String = ""
    ) = viewModelScope.launch {
        repository.confirmDetectedAsBankTx(detected, accountId, type, category, title, fromBucket, toBucket, splits, notes)
        _messages.tryEmit("Detected transaction recorded")
    }

    fun confirmDetectedMicroEarning(
        detected: DetectedNotification,
        sourceId: Long,
        status: MicroEarningStatus
    ) = viewModelScope.launch {
        repository.confirmDetectedAsMicroEarning(detected, sourceId, status)
        _messages.tryEmit("Added to Micro-Earnings")
    }

    fun dismissDetected(id: Long) = viewModelScope.launch {
        repository.dismissDetectedNotification(id)
        _messages.tryEmit("Alert dismissed")
    }

    fun updateProfileName(name: String) = viewModelScope.launch { repository.preferences.setProfileName(name) }
    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { repository.preferences.setThemeMode(mode) }
    fun updateAppLock(enabled: Boolean) = viewModelScope.launch { repository.preferences.setAppLockEnabled(enabled) }
    fun updateAutoDetect(enabled: Boolean) = viewModelScope.launch { repository.preferences.setAutoDetectEnabled(enabled) }
    fun updateAutoRecordHigh(enabled: Boolean) = viewModelScope.launch { repository.preferences.setAutoRecordHighConfidence(enabled) }
    fun updateDetectUpi(enabled: Boolean) = viewModelScope.launch { repository.preferences.setDetectUpiApps(enabled) }
    fun updateDetectSms(enabled: Boolean) = viewModelScope.launch { repository.preferences.setDetectBankSms(enabled) }
    fun updateDetectRewards(enabled: Boolean) = viewModelScope.launch { repository.preferences.setDetectRewardApps(enabled) }
    fun updateDuplicateWindow(min: Int) = viewModelScope.launch { repository.preferences.setDuplicateWindowMinutes(min) }
    fun updateSavingsLabels(mothers: String, mine: String) = viewModelScope.launch {
        repository.preferences.setSavingsLabels(mothers, mine)
        _messages.tryEmit("Savings labels updated")
    }

    // ---- Wallets & Gift Cards ----

    fun addWallet(wallet: DigitalWallet) = viewModelScope.launch {
        repository.addDigitalWallet(wallet)
            .onSuccess { _messages.tryEmit("Wallet added") }
            .onFailure { _messages.tryEmit(it.message ?: "Could not add wallet") }
    }

    fun updateWallet(wallet: DigitalWallet, prevBalancePaise: Long) = viewModelScope.launch {
        repository.updateDigitalWallet(wallet, prevBalancePaise)
            .onSuccess { _messages.tryEmit("Wallet updated") }
            .onFailure { _messages.tryEmit(it.message ?: "Could not update wallet") }
    }

    fun updateWalletBalance(walletId: Long, newBalancePaise: Long, note: String) = viewModelScope.launch {
        repository.updateWalletBalanceManually(walletId, newBalancePaise, note)
            .onSuccess { _messages.tryEmit("Wallet balance updated") }
            .onFailure { _messages.tryEmit(it.message ?: "Could not update balance") }
    }

    fun deleteWallet(wallet: DigitalWallet) = viewModelScope.launch {
        repository.deleteDigitalWallet(wallet)
        _messages.tryEmit("Wallet removed")
    }

    fun transferWalletToBank(
        wallet: DigitalWallet,
        amountPaise: Long,
        bankId: Long,
        targetBucket: FinancialBucket,
        note: String
    ) = viewModelScope.launch {
        repository.transferWalletToBank(wallet, amountPaise, bankId, targetBucket, note)
            .onSuccess { _messages.tryEmit("Transferred to bank as internal transfer") }
            .onFailure { _messages.tryEmit(it.message ?: "Transfer failed") }
    }

    fun addGiftCard(card: GiftCard) = viewModelScope.launch {
        repository.addGiftCard(card)
            .onSuccess { _messages.tryEmit("Gift card saved") }
            .onFailure { _messages.tryEmit(it.message ?: "Could not add gift card") }
    }

    fun redeemGiftCard(cardId: Long, amountPaise: Long, desc: String, note: String) = viewModelScope.launch {
        repository.redeemGiftCardAmount(cardId, amountPaise, desc, note)
            .onSuccess { _messages.tryEmit("Redemption recorded") }
            .onFailure { _messages.tryEmit(it.message ?: "Redemption failed") }
    }

    fun markGiftCardExpired(card: GiftCard) = viewModelScope.launch {
        repository.markGiftCardExpired(card)
        _messages.tryEmit("Marked expired and excluded from active total")
    }

    fun deleteGiftCard(card: GiftCard) = viewModelScope.launch {
        repository.deleteGiftCard(card)
        _messages.tryEmit("Gift card deleted")
    }

    fun updateWalletTx(tx: WalletTransaction) = viewModelScope.launch {
        repository.updateWalletTransaction(tx)
            .onSuccess { _messages.tryEmit("Wallet record updated") }
            .onFailure { _messages.tryEmit(it.message ?: "Update failed") }
    }

    fun deleteWalletTx(tx: WalletTransaction) = viewModelScope.launch {
        repository.deleteWalletTransaction(tx)
        _messages.tryEmit("Wallet record deleted and balance adjusted")
    }

    suspend fun exportJsonBackup(): String = BackupManager.exportJson(repository.database)
    suspend fun exportCsv(): String = BackupManager.exportCsv(repository.database)

    fun restoreJsonBackup(raw: String, onComplete: (Result<Int>) -> Unit) = viewModelScope.launch {
        val result = BackupManager.restoreJson(repository.database, raw)
        result.onSuccess { count ->
            _messages.tryEmit("Restored $count records successfully")
        }.onFailure { err ->
            _messages.tryEmit("Restore failed: ${err.message ?: "invalid backup file"}")
        }
        onComplete(result)
    }

    class Factory(private val repository: FinanceRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
