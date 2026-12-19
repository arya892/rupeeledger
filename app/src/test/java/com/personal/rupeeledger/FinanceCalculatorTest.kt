package com.personal.rupeeledger

import com.personal.rupeeledger.domain.calculator.AllocationEngine
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.calculator.FinanceCalculator
import com.personal.rupeeledger.domain.model.AllocationMode
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationRuleSplit
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.MicroEarningEntry
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningSource
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.SavingsGoal
import com.personal.rupeeledger.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class FinanceCalculatorTest {

    private val sbi = BankAccount(id = 1L, name = "SBI", openingBalancePaise = 100_000L, isPrimary = true) // ₹1,000
    private val now = 1_700_000_000_000L
    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun `opening balance enters unallocated and satisfies reconciliation invariant`() {
        val snap = FinanceCalculator.calculateSnapshot(
            accounts = listOf(sbi),
            transactions = emptyList(),
            microSources = emptyList(),
            microEntries = emptyList(),
            goals = emptyList(),
            nowMillis = now,
            zoneId = zone
        )
        assertEquals(100_000L, snap.totalBankBalancePaise)
        assertEquals(100_000L, snap.unallocatedBankFunds.currentBalancePaise)
        assertEquals(0L, snap.totalGainedPaise)
        assertEquals(0L, snap.totalSpentPaise)
        assertTrue(snap.isReconciled)
        assertEquals(0L, snap.reconciliationDiffPaise)
    }

    @Test
    fun `income and expense update bank balance, total gained, total spent, and buckets accurately`() {
        val txs = listOf(
            LedgerTransaction(
                id = 1, title = "Freelance", amountPaise = 50_000L, timestamp = now,
                type = TransactionType.INCOME, category = "Earnings", accountId = 1L,
                toBucket = FinancialBucket.AVAILABLE_TO_SPEND
            ),
            LedgerTransaction(
                id = 2, title = "Lunch", amountPaise = 12_550L, timestamp = now + 1000,
                type = TransactionType.EXPENSE, category = "Food", accountId = 1L,
                fromBucket = FinancialBucket.AVAILABLE_TO_SPEND
            )
        )
        val snap = FinanceCalculator.calculateSnapshot(listOf(sbi), txs, emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(137_450L, snap.totalBankBalancePaise) // ₹1,000 + ₹500 - ₹125.50
        assertEquals(50_000L, snap.totalGainedPaise)
        assertEquals(12_550L, snap.totalSpentPaise)
        assertEquals(37_450L, snap.availableToSpend.currentBalancePaise)
        assertEquals(100_000L, snap.unallocatedBankFunds.currentBalancePaise)
        assertTrue(snap.isReconciled)
    }

    @Test
    fun `mothers savings and my savings remain strictly separate and independent`() {
        val txs = listOf(
            LedgerTransaction(
                id = 1, title = "From Mother", amountPaise = 200_000L, timestamp = now,
                type = TransactionType.INCOME, category = "From Mother", accountId = 1L,
                toBucket = FinancialBucket.MOTHERS_SAVINGS
            ),
            LedgerTransaction(
                id = 2, title = "Own Earning", amountPaise = 50_000L, timestamp = now + 1,
                type = TransactionType.INCOME, category = "Earnings", accountId = 1L,
                toBucket = FinancialBucket.MY_SAVINGS
            ),
            LedgerTransaction(
                id = 3, title = "Lunch", amountPaise = 20_000L, timestamp = now + 2,
                type = TransactionType.EXPENSE, category = "Food", accountId = 1L,
                fromBucket = FinancialBucket.AVAILABLE_TO_SPEND
            )
        )
        val snap = FinanceCalculator.calculateSnapshot(listOf(sbi), txs, emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(200_000L, snap.mothersSavings.currentBalancePaise)
        assertEquals(50_000L, snap.mySavings.currentBalancePaise)
        assertEquals(250_000L, snap.totalSavingsPaise)
        // Expense never deducts from protected savings automatically!
        assertEquals(-20_000L, snap.availableToSpend.currentBalancePaise)
        assertTrue(snap.isReconciled)
    }

    @Test
    fun `internal transfer and savings withdrawal do not change bank balance, gained, or spent`() {
        val txs = listOf(
            LedgerTransaction(
                id = 1, title = "Allocate to My Savings", amountPaise = 60_000L, timestamp = now,
                type = TransactionType.SAVINGS_CONTRIBUTION, category = "Savings Contribution",
                accountId = 1L, fromBucket = FinancialBucket.UNALLOCATED, toBucket = FinancialBucket.MY_SAVINGS
            ),
            LedgerTransaction(
                id = 2, title = "Move to Spending", amountPaise = 10_000L, timestamp = now + 10,
                type = TransactionType.SAVINGS_WITHDRAWAL, category = "Savings Withdrawal",
                accountId = 1L, fromBucket = FinancialBucket.MY_SAVINGS, toBucket = FinancialBucket.AVAILABLE_TO_SPEND
            )
        )
        val snap = FinanceCalculator.calculateSnapshot(listOf(sbi), txs, emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(100_000L, snap.totalBankBalancePaise)
        assertEquals(0L, snap.totalGainedPaise)
        assertEquals(0L, snap.totalSpentPaise)
        assertEquals(50_000L, snap.mySavings.currentBalancePaise)
        assertEquals(60_000L, snap.mySavings.totalInPaise)
        assertEquals(10_000L, snap.mySavings.totalOutPaise)
        assertEquals(10_000L, snap.availableToSpend.currentBalancePaise)
        assertEquals(40_000L, snap.unallocatedBankFunds.currentBalancePaise)
        assertTrue(snap.isReconciled)
    }

    @Test
    fun `micro earnings, pending rewards, points, and gift cards stay off-bank and never double count on withdrawal`() {
        val source = MicroEarningSource(id = 10L, name = "Survey App")
        val entries = listOf(
            MicroEarningEntry(id = 1, sourceId = 10L, title = "Survey 1", amountPaise = 500L, kind = MicroEarningKind.CASH, status = MicroEarningStatus.RECEIVED, timestamp = now),
            MicroEarningEntry(id = 2, sourceId = 10L, title = "Survey 2", amountPaise = 2_000L, kind = MicroEarningKind.CASH, status = MicroEarningStatus.RECEIVED, timestamp = now),
            MicroEarningEntry(id = 3, sourceId = 10L, title = "Pending Survey", amountPaise = 1_500L, kind = MicroEarningKind.CASH, status = MicroEarningStatus.PENDING, timestamp = now),
            MicroEarningEntry(id = 4, sourceId = 10L, title = "Daily Points", points = 250L, kind = MicroEarningKind.REWARD_POINTS, status = MicroEarningStatus.RECEIVED, timestamp = now),
            MicroEarningEntry(id = 5, sourceId = 10L, title = "Gift Card", amountPaise = 5_000L, redeemedAsGiftCardValuePaise = 5_000L, kind = MicroEarningKind.CASH, status = MicroEarningStatus.REDEEMED, timestamp = now)
        )
        // Transfer ₹15 from Survey App wallet into SBI as PLATFORM_TO_BANK_WITHDRAWAL
        val bankTxs = listOf(
            LedgerTransaction(
                id = 99, title = "Withdraw Survey App", amountPaise = 1_500L, timestamp = now + 50,
                type = TransactionType.PLATFORM_TO_BANK_WITHDRAWAL, category = "Platform Withdrawal",
                accountId = 1L, toBucket = FinancialBucket.MY_SAVINGS, microSourceId = 10L
            )
        )

        val snap = FinanceCalculator.calculateSnapshot(listOf(sbi), bankTxs, listOf(source), entries, emptyList(), now, zone)

        // Bank increased by ₹15 transfer, but Total Gained stays ₹0 (not counted twice!).
        assertEquals(101_500L, snap.totalBankBalancePaise)
        assertEquals(0L, snap.totalGainedPaise)
        assertEquals(1_500L, snap.mySavings.currentBalancePaise)

        // Micro-earnings accounting:
        assertEquals(7_500L, snap.microEarnings.totalReceivedCashPaise) // ₹5 + ₹20 + ₹50 redeemed
        assertEquals(1_500L, snap.microEarnings.totalPendingCashPaise)  // ₹15 pending (separate!)
        assertEquals(1_000L, snap.microEarnings.currentPlatformWalletPaise) // ₹25 cash received - ₹15 withdrawn = ₹10
        assertEquals(1_500L, snap.microEarnings.totalWithdrawnToBankPaise)
        assertEquals(250L, snap.microEarnings.totalRewardPoints)
        assertEquals(5_000L, snap.microEarnings.totalGiftCardValuePaise)
        assertTrue(snap.isReconciled)
    }

    @Test
    fun `editing or deleting a transaction recalculates all dependent balances atomically`() {
        val original = LedgerTransaction(
            id = 1, title = "Book", amountPaise = 30_000L, timestamp = now,
            type = TransactionType.EXPENSE, category = "Education", accountId = 1L,
            fromBucket = FinancialBucket.AVAILABLE_TO_SPEND
        )
        val snap1 = FinanceCalculator.calculateSnapshot(listOf(sbi), listOf(original), emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(70_000L, snap1.totalBankBalancePaise)

        // Edit amount from ₹300 to ₹150
        val edited = original.copy(amountPaise = 15_000L)
        val snap2 = FinanceCalculator.calculateSnapshot(listOf(sbi), listOf(edited), emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(85_000L, snap2.totalBankBalancePaise)
        assertEquals(15_000L, snap2.totalSpentPaise)

        // Delete
        val snap3 = FinanceCalculator.calculateSnapshot(listOf(sbi), emptyList(), emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(100_000L, snap3.totalBankBalancePaise)
        assertEquals(0L, snap3.totalSpentPaise)
        assertTrue(snap3.isReconciled)
    }

    @Test
    fun `reconciliation adjustment aligns bank balance without polluting total gained or spent`() {
        val adj = LedgerTransaction(
            id = 1, title = "Reconciliation", amountPaise = 500L, timestamp = now,
            type = TransactionType.RECONCILIATION_ADJUSTMENT, category = "Reconciliation",
            accountId = 1L, isCredit = false, fromBucket = FinancialBucket.UNALLOCATED
        )
        val snap = FinanceCalculator.calculateSnapshot(listOf(sbi), listOf(adj), emptyList(), emptyList(), emptyList(), now, zone)
        assertEquals(99_500L, snap.totalBankBalancePaise)
        assertEquals(99_500L, snap.unallocatedBankFunds.currentBalancePaise)
        assertEquals(0L, snap.totalGainedPaise)
        assertEquals(0L, snap.totalSpentPaise)
        assertTrue(snap.isReconciled)
    }

    @Test
    fun `savings goal computes progress accurately without creating money`() {
        val goal = SavingsGoal(id = 1, name = "Emergency Fund", linkedBucket = FinancialBucket.MY_SAVINGS, targetAmountPaise = 100_000L)
        val tx = LedgerTransaction(
            id = 1, title = "Save", amountPaise = 25_000L, timestamp = now,
            type = TransactionType.SAVINGS_CONTRIBUTION, category = "Savings", accountId = 1L,
            fromBucket = FinancialBucket.UNALLOCATED, toBucket = FinancialBucket.MY_SAVINGS
        )
        val snap = FinanceCalculator.calculateSnapshot(listOf(sbi), listOf(tx), emptyList(), emptyList(), listOf(goal), now, zone)
        assertEquals(1, snap.goalProgressList.size)
        val gp = snap.goalProgressList.first()
        assertEquals(25_000L, gp.currentSavedPaise)
        assertEquals(75_000L, gp.remainingPaise)
        assertEquals(0.25f, gp.progressFraction, 0.001f)
        assertEquals(100_000L, snap.totalBankBalancePaise)
    }

    @Test
    fun `allocation engine matches keywords and splits percentage or fixed amounts safely`() {
        val rules = listOf(
            AllocationRule(
                id = 1, name = "Mother Rule", sourceKeyword = "mom, mother, amma",
                splits = listOf(AllocationRuleSplit(FinancialBucket.MOTHERS_SAVINGS, AllocationMode.PERCENTAGE, 100))
            ),
            AllocationRule(
                id = 2, name = "Split Income", sourceKeyword = "freelance",
                splits = listOf(
                    AllocationRuleSplit(FinancialBucket.MY_SAVINGS, AllocationMode.PERCENTAGE, 60),
                    AllocationRuleSplit(FinancialBucket.AVAILABLE_TO_SPEND, AllocationMode.FIXED_AMOUNT, 50_000L)
                )
            )
        )
        val momRule = AllocationEngine.findMatchingRule("UPI from Mother", rules)
        assertNotNull(momRule)
        assertEquals(FinancialBucket.MOTHERS_SAVINGS, AllocationEngine.computeSplits(200_000L, momRule!!).first().bucket)
        assertEquals(200_000L, AllocationEngine.computeSplits(200_000L, momRule).first().amountPaise)

        val freelanceRule = AllocationEngine.findMatchingRule("Freelance Project", rules)!!
        val splits = AllocationEngine.computeSplits(100_000L, freelanceRule)
        // 60% = ₹600 -> My Savings; remaining capped at ₹400 (even though fixed asked ₹500)
        assertEquals(60_000L, splits.first { it.bucket == FinancialBucket.MY_SAVINGS }.amountPaise)
        assertEquals(40_000L, splits.first { it.bucket == FinancialBucket.AVAILABLE_TO_SPEND }.amountPaise)
        assertNull(AllocationEngine.findMatchingRule("Random Store", rules))
    }

    @Test
    fun `currency formatter handles Indian grouping and paise parsing accurately`() {
        assertEquals("₹5", CurrencyFormatter.formatInr(500L))
        assertEquals("₹5.50", CurrencyFormatter.formatInr(550L))
        assertEquals("₹1,23,456.78", CurrencyFormatter.formatInr(12_345_678L))
        assertEquals("-₹500", CurrencyFormatter.formatInr(-50_000L))
        assertEquals(12_345_678L, CurrencyFormatter.parseRupeesToPaise("₹1,23,456.78"))
        assertEquals(500L, CurrencyFormatter.parseRupeesToPaise("5"))
        assertEquals(1_050L, CurrencyFormatter.parseRupeesToPaise("Rs. 10.5"))
        assertNull(CurrencyFormatter.parseRupeesToPaise("abc"))
    }
}
