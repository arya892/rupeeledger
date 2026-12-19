package com.personal.rupeeledger.domain.calculator

import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.BankAccountBalance
import com.personal.rupeeledger.domain.model.BucketSummary
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.FinancialSnapshot
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.MicroEarningEntry
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.MicroEarningsSnapshot
import com.personal.rupeeledger.domain.model.SavingsGoal
import com.personal.rupeeledger.domain.model.SavingsGoalProgress
import com.personal.rupeeledger.domain.model.SourceMicroSummary
import com.personal.rupeeledger.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure, deterministic single-source-of-truth financial calculation engine.
 * All monetary amounts are exact integer paise (Long) to guarantee zero rounding drift.
 *
 * Non-negotiable invariant:
 *   Mother's Savings + My Savings + Available to Spend + Unallocated Bank Funds
 *     == Total Opening Bank Balance + Total Actual Bank Credits - Total Actual Bank Debits
 *     == Total Actual Bank Balance
 */
object FinanceCalculator {

    private data class MutableBucket(var inPaise: Long = 0L, var outPaise: Long = 0L) {
        val balance: Long get() = inPaise - outPaise
    }

    private data class MutableAccountTotals(var credits: Long = 0L, var debits: Long = 0L)

    fun calculateSnapshot(
        accounts: List<BankAccount>,
        transactions: List<LedgerTransaction>,
        microSources: List<MicroEarningSource>,
        microEntries: List<MicroEarningEntry>,
        goals: List<SavingsGoal>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FinancialSnapshot {
        val accountTotals = accounts.associate { it.id to MutableAccountTotals() }.toMutableMap()
        val buckets = FinancialBucket.entries.associateWith { MutableBucket() }

        // Opening bank balance always enters Unallocated Bank Funds first.
        var totalOpeningPaise = 0L
        accounts.forEach { acc ->
            totalOpeningPaise += acc.openingBalancePaise
            if (acc.openingBalancePaise >= 0L) {
                buckets[FinancialBucket.UNALLOCATED]!!.inPaise += acc.openingBalancePaise
            } else {
                buckets[FinancialBucket.UNALLOCATED]!!.outPaise += -acc.openingBalancePaise
            }
        }

        var totalGainedPaise = 0L
        var totalSpentPaise = 0L
        val withdrawnBySource = mutableMapOf<Long, Long>()

        val sortedTx = transactions.sortedBy { it.timestamp }
        for (tx in sortedTx) {
            val amount = tx.amountPaise
            if (amount <= 0L) continue

            when (tx.type) {
                TransactionType.INCOME -> {
                    totalGainedPaise += amount
                    tx.accountId?.let { id ->
                        accountTotals.getOrPut(id) { MutableAccountTotals() }.credits += amount
                    }
                    applyInflowToBuckets(tx, amount, buckets)
                }

                TransactionType.EXPENSE -> {
                    totalSpentPaise += amount
                    tx.accountId?.let { id ->
                        accountTotals.getOrPut(id) { MutableAccountTotals() }.debits += amount
                    }
                    // Expenses reduce Available to Spend by default; NEVER auto-deduct from protected savings.
                    val targetFrom = tx.fromBucket ?: FinancialBucket.AVAILABLE_TO_SPEND
                    buckets[targetFrom]!!.outPaise += amount
                }

                TransactionType.INTERNAL_TRANSFER,
                TransactionType.SAVINGS_CONTRIBUTION,
                TransactionType.SAVINGS_WITHDRAWAL -> {
                    // Bank-to-bank transfer (leaves total bank balance unchanged).
                    if (tx.accountId != null && tx.targetAccountId != null && tx.accountId != tx.targetAccountId) {
                        accountTotals.getOrPut(tx.accountId) { MutableAccountTotals() }.debits += amount
                        accountTotals.getOrPut(tx.targetAccountId) { MutableAccountTotals() }.credits += amount
                    }
                    // Bucket-to-bucket internal allocation (leaves total bank, totalGained, totalSpent unchanged).
                    if (tx.fromBucket != null && tx.toBucket != null && tx.fromBucket != tx.toBucket) {
                        buckets[tx.fromBucket]!!.outPaise += amount
                        buckets[tx.toBucket]!!.inPaise += amount
                    }
                }

                TransactionType.PLATFORM_TO_BANK_WITHDRAWAL -> {
                    // Moves cash from off-bank platform wallet into bank.
                    // Increases bank balance, does NOT increase Total Gained (no double counting!).
                    tx.accountId?.let { id ->
                        accountTotals.getOrPut(id) { MutableAccountTotals() }.credits += amount
                    }
                    tx.microSourceId?.let { srcId ->
                        withdrawnBySource[srcId] = (withdrawnBySource[srcId] ?: 0L) + amount
                    }
                    applyInflowToBuckets(tx, amount, buckets)
                }

                TransactionType.RECONCILIATION_ADJUSTMENT -> {
                    // Explicit user-confirmed bank balance correction (never silent, never alters Total Gained/Spent).
                    val bucket = if (tx.isCredit) {
                        tx.toBucket ?: FinancialBucket.UNALLOCATED
                    } else {
                        tx.fromBucket ?: FinancialBucket.UNALLOCATED
                    }
                    if (tx.isCredit) {
                        tx.accountId?.let { id ->
                            accountTotals.getOrPut(id) { MutableAccountTotals() }.credits += amount
                        }
                        buckets[bucket]!!.inPaise += amount
                    } else {
                        tx.accountId?.let { id ->
                            accountTotals.getOrPut(id) { MutableAccountTotals() }.debits += amount
                        }
                        buckets[bucket]!!.outPaise += amount
                    }
                }

                // Off-bank micro-earning ledger types never affect bank accounts or buckets.
                TransactionType.MICRO_EARNING,
                TransactionType.PENDING_REWARD,
                TransactionType.REWARD_POINTS,
                TransactionType.GIFT_CARD_REDEMPTION -> Unit
            }
        }

        val bankBalances = accounts.map { acc ->
            val totals = accountTotals[acc.id] ?: MutableAccountTotals()
            BankAccountBalance(
                account = acc,
                currentBalancePaise = acc.openingBalancePaise + totals.credits - totals.debits,
                totalCreditsPaise = totals.credits,
                totalDebitsPaise = totals.debits
            )
        }
        val totalBankBalancePaise = bankBalances.sumOf { it.currentBalancePaise }

        val mothers = buckets[FinancialBucket.MOTHERS_SAVINGS]!!.toSummary(FinancialBucket.MOTHERS_SAVINGS)
        val mySavings = buckets[FinancialBucket.MY_SAVINGS]!!.toSummary(FinancialBucket.MY_SAVINGS)
        val spending = buckets[FinancialBucket.AVAILABLE_TO_SPEND]!!.toSummary(FinancialBucket.AVAILABLE_TO_SPEND)
        val unallocated = buckets[FinancialBucket.UNALLOCATED]!!.toSummary(FinancialBucket.UNALLOCATED)

        val bucketsSum = mothers.currentBalancePaise +
            mySavings.currentBalancePaise +
            spending.currentBalancePaise +
            unallocated.currentBalancePaise
        val diff = totalBankBalancePaise - bucketsSum

        val goalProgressList = goals.map { goal ->
            val saved = when (goal.linkedBucket) {
                FinancialBucket.MOTHERS_SAVINGS -> mothers.currentBalancePaise
                FinancialBucket.MY_SAVINGS -> mySavings.currentBalancePaise
                else -> 0L
            }.coerceAtLeast(0L)
            val remaining = (goal.targetAmountPaise - saved).coerceAtLeast(0L)
            val progress = if (goal.targetAmountPaise > 0L) {
                (saved.toFloat() / goal.targetAmountPaise.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            SavingsGoalProgress(
                goal = goal,
                currentSavedPaise = saved,
                remainingPaise = remaining,
                progressFraction = progress
            )
        }

        val microSnapshot = calculateMicroEarnings(
            sources = microSources,
            entries = microEntries,
            withdrawnBySource = withdrawnBySource,
            nowMillis = nowMillis,
            zoneId = zoneId
        )

        return FinancialSnapshot(
            totalBankBalancePaise = totalBankBalancePaise,
            totalOpeningBalancePaise = totalOpeningPaise,
            totalGainedPaise = totalGainedPaise,
            totalSpentPaise = totalSpentPaise,
            mothersSavings = mothers,
            mySavings = mySavings,
            availableToSpend = spending,
            unallocatedBankFunds = unallocated,
            netChangePaise = totalGainedPaise - totalSpentPaise,
            totalSavingsPaise = mothers.currentBalancePaise + mySavings.currentBalancePaise,
            bankBalances = bankBalances,
            goalProgressList = goalProgressList,
            microEarnings = microSnapshot,
            reconciliationDiffPaise = diff,
            isReconciled = diff == 0L
        )
    }

    private fun applyInflowToBuckets(
        tx: LedgerTransaction,
        amount: Long,
        buckets: Map<FinancialBucket, MutableBucket>
    ) {
        if (tx.splits.isNotEmpty()) {
            var allocated = 0L
            for (split in tx.splits) {
                if (split.amountPaise <= 0L) continue
                val allowed = (amount - allocated).coerceAtLeast(0L)
                val applied = split.amountPaise.coerceAtMost(allowed)
                if (applied > 0L) {
                    buckets[split.bucket]!!.inPaise += applied
                    allocated += applied
                }
            }
            val remainder = amount - allocated
            if (remainder > 0L) {
                buckets[FinancialBucket.UNALLOCATED]!!.inPaise += remainder
            }
        } else {
            val dest = tx.toBucket ?: FinancialBucket.UNALLOCATED
            buckets[dest]!!.inPaise += amount
        }
    }

    fun calculateMicroEarnings(
        sources: List<MicroEarningSource>,
        entries: List<MicroEarningEntry>,
        withdrawnBySource: Map<Long, Long>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MicroEarningsSnapshot {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val weekStart = today.minusDays(6) // Last 7 days inclusive
        val monthStart = today.withDayOfMonth(1)

        var todayCash = 0L
        var weekCash = 0L
        var monthCash = 0L

        val entriesBySource = entries.groupBy { it.sourceId }
        val summaries = sources.map { source ->
            val srcEntries = entriesBySource[source.id].orEmpty()
            var receivedCash = 0L
            var pendingCash = 0L
            var redeemedFromWalletCash = 0L
            var rewardPoints = 0L
            var giftCardValue = 0L

            for (entry in srcEntries) {
                val entryDate = Instant.ofEpochMilli(entry.timestamp).atZone(zoneId).toLocalDate()
                when (entry.kind) {
                    MicroEarningKind.CASH -> {
                        when (entry.status) {
                            MicroEarningStatus.PENDING -> {
                                pendingCash += entry.amountPaise
                            }
                            MicroEarningStatus.RECEIVED -> {
                                receivedCash += entry.amountPaise
                                if (!entryDate.isBefore(today)) todayCash += entry.amountPaise
                                if (!entryDate.isBefore(weekStart) && !entryDate.isAfter(today)) weekCash += entry.amountPaise
                                if (!entryDate.isBefore(monthStart) && !entryDate.isAfter(today)) monthCash += entry.amountPaise
                            }
                            MicroEarningStatus.REDEEMED -> {
                                receivedCash += entry.amountPaise
                                val gcValue = if (entry.redeemedAsGiftCardValuePaise > 0L) {
                                    entry.redeemedAsGiftCardValuePaise
                                } else {
                                    entry.amountPaise
                                }
                                redeemedFromWalletCash += entry.amountPaise
                                giftCardValue += gcValue
                                if (!entryDate.isBefore(today)) todayCash += entry.amountPaise
                                if (!entryDate.isBefore(weekStart) && !entryDate.isAfter(today)) weekCash += entry.amountPaise
                                if (!entryDate.isBefore(monthStart) && !entryDate.isAfter(today)) monthCash += entry.amountPaise
                            }
                        }
                    }

                    MicroEarningKind.REWARD_POINTS -> {
                        if (entry.status != MicroEarningStatus.PENDING) {
                            rewardPoints += entry.points
                        }
                        if (entry.status == MicroEarningStatus.REDEEMED && entry.redeemedAsGiftCardValuePaise > 0L) {
                            giftCardValue += entry.redeemedAsGiftCardValuePaise
                        }
                    }

                    MicroEarningKind.GIFT_CARD -> {
                        if (entry.status != MicroEarningStatus.PENDING) {
                            val gcValue = if (entry.redeemedAsGiftCardValuePaise > 0L) {
                                entry.redeemedAsGiftCardValuePaise
                            } else {
                                entry.amountPaise
                            }
                            giftCardValue += gcValue
                        }
                    }
                }
            }

            val withdrawn = withdrawnBySource[source.id] ?: 0L
            val walletBalance = receivedCash - redeemedFromWalletCash - withdrawn

            SourceMicroSummary(
                source = source,
                lifetimeCashPaise = receivedCash,
                receivedCashPaise = receivedCash,
                pendingCashPaise = pendingCash,
                withdrawnToBankPaise = withdrawn,
                currentWalletBalancePaise = walletBalance,
                rewardPoints = rewardPoints,
                giftCardValuePaise = giftCardValue
            )
        }

        // Also handle any withdrawals whose microSourceId isn't in the active source list.
        val knownSourceIds = sources.map { it.id }.toSet()
        val orphanWithdrawn = withdrawnBySource.filterKeys { it !in knownSourceIds }.values.sum()

        return MicroEarningsSnapshot(
            totalLifetimeCashPaise = summaries.sumOf { it.lifetimeCashPaise },
            totalReceivedCashPaise = summaries.sumOf { it.receivedCashPaise },
            totalPendingCashPaise = summaries.sumOf { it.pendingCashPaise },
            totalWithdrawnToBankPaise = summaries.sumOf { it.withdrawnToBankPaise } + orphanWithdrawn,
            currentPlatformWalletPaise = summaries.sumOf { it.currentWalletBalancePaise },
            totalRewardPoints = summaries.sumOf { it.rewardPoints },
            totalGiftCardValuePaise = summaries.sumOf { it.giftCardValuePaise },
            todayCashPaise = todayCash,
            weekCashPaise = weekCash,
            monthCashPaise = monthCash,
            sourceSummaries = summaries
        )
    }

    /** Computes a bank balance series (date -> balance) for growth/trend charts. */
    fun computeDailyBankBalanceSeries(
        accounts: List<BankAccount>,
        transactions: List<LedgerTransaction>,
        days: Int = 30,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Pair<LocalDate, Long>> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val startDate = today.minusDays((days - 1).toLong())
        var runningBalance = accounts.sumOf { it.openingBalancePaise }
        val deltaByDay = mutableMapOf<LocalDate, Long>()

        for (tx in transactions) {
            val d = Instant.ofEpochMilli(tx.timestamp).atZone(zoneId).toLocalDate()
            val delta = when (tx.type) {
                TransactionType.INCOME,
                TransactionType.PLATFORM_TO_BANK_WITHDRAWAL -> tx.amountPaise
                TransactionType.EXPENSE -> -tx.amountPaise
                TransactionType.RECONCILIATION_ADJUSTMENT -> if (tx.isCredit) tx.amountPaise else -tx.amountPaise
                else -> 0L
            }
            if (d.isBefore(startDate)) {
                runningBalance += delta
            } else if (!d.isAfter(today)) {
                deltaByDay[d] = (deltaByDay[d] ?: 0L) + delta
            }
        }

        val result = mutableListOf<Pair<LocalDate, Long>>()
        var cursor = startDate
        while (!cursor.isAfter(today)) {
            runningBalance += deltaByDay[cursor] ?: 0L
            result.add(cursor to runningBalance)
            cursor = cursor.plusDays(1)
        }
        return result
    }

    /** Computes daily balance series for a specific bucket (Mother's Savings, My Savings, etc.). */
    fun computeDailyBucketSeries(
        bucket: FinancialBucket,
        transactions: List<LedgerTransaction>,
        days: Int = 30,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Pair<LocalDate, Long>> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val startDate = today.minusDays((days - 1).toLong())
        var running = 0L
        val deltaByDay = mutableMapOf<LocalDate, Long>()

        for (tx in transactions) {
            val d = Instant.ofEpochMilli(tx.timestamp).atZone(zoneId).toLocalDate()
            val delta = bucketDeltaForTransaction(bucket, tx)
            if (delta == 0L) continue
            if (d.isBefore(startDate)) {
                running += delta
            } else if (!d.isAfter(today)) {
                deltaByDay[d] = (deltaByDay[d] ?: 0L) + delta
            }
        }

        val result = mutableListOf<Pair<LocalDate, Long>>()
        var cursor = startDate
        while (!cursor.isAfter(today)) {
            running += deltaByDay[cursor] ?: 0L
            result.add(cursor to running)
            cursor = cursor.plusDays(1)
        }
        return result
    }

    private fun bucketDeltaForTransaction(bucket: FinancialBucket, tx: LedgerTransaction): Long {
        val amount = tx.amountPaise
        if (amount <= 0L) return 0L
        return when (tx.type) {
            TransactionType.INCOME,
            TransactionType.PLATFORM_TO_BANK_WITHDRAWAL -> {
                if (tx.splits.isNotEmpty()) {
                    var allocated = 0L
                    var bucketAdded = 0L
                    for (split in tx.splits) {
                        val allowed = (amount - allocated).coerceAtLeast(0L)
                        val applied = split.amountPaise.coerceAtMost(allowed)
                        if (split.bucket == bucket) bucketAdded += applied
                        allocated += applied
                    }
                    val rem = amount - allocated
                    if (bucket == FinancialBucket.UNALLOCATED) bucketAdded + rem else bucketAdded
                } else {
                    val dest = tx.toBucket ?: FinancialBucket.UNALLOCATED
                    if (dest == bucket) amount else 0L
                }
            }
            TransactionType.EXPENSE -> {
                val src = tx.fromBucket ?: FinancialBucket.AVAILABLE_TO_SPEND
                if (src == bucket) -amount else 0L
            }
            TransactionType.INTERNAL_TRANSFER,
            TransactionType.SAVINGS_CONTRIBUTION,
            TransactionType.SAVINGS_WITHDRAWAL -> {
                var d = 0L
                if (tx.fromBucket == bucket) d -= amount
                if (tx.toBucket == bucket) d += amount
                d
            }
            TransactionType.RECONCILIATION_ADJUSTMENT -> {
                if (tx.isCredit) {
                    val dest = tx.toBucket ?: FinancialBucket.UNALLOCATED
                    if (dest == bucket) amount else 0L
                } else {
                    val src = tx.fromBucket ?: FinancialBucket.UNALLOCATED
                    if (src == bucket) -amount else 0L
                }
            }
            else -> 0L
        }
    }

    private fun MutableBucket.toSummary(bucket: FinancialBucket) = BucketSummary(
        bucket = bucket,
        currentBalancePaise = balance,
        totalInPaise = inPaise,
        totalOutPaise = outPaise
    )
}
