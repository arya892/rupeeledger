package com.personal.rupeeledger

import com.personal.rupeeledger.domain.calculator.FinanceCalculator
import com.personal.rupeeledger.domain.calculator.WalletCalculator
import com.personal.rupeeledger.domain.model.BankAccount
import com.personal.rupeeledger.domain.model.DigitalWallet
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.GiftCard
import com.personal.rupeeledger.domain.model.GiftCardStatus
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.domain.model.WalletAnalyticsRange
import com.personal.rupeeledger.domain.model.WalletTransaction
import com.personal.rupeeledger.domain.model.WalletTxType
import com.personal.rupeeledger.domain.model.WalletType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WalletCalculatorTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 19)
    private val todayEpochDay = today.toEpochDay()
    private val nowMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L

    @Test
    fun `empty wallet data returns zero totals and no fake segments`() {
        val snap = WalletCalculator.calculateSnapshot(emptyList(), emptyList(), emptyList(), todayEpochDay)
        assertEquals(0L, snap.totalEligibleValuePaise)
        assertEquals(0, snap.activeWalletCount)
        assertEquals(0, snap.activeGiftCardCount)
        assertTrue(snap.donutSegments.isEmpty())
    }

    @Test
    fun `zero balance wallets count as active but create no invalid donut segments`() {
        val w = DigitalWallet(id = 1, name = "Zomato", platform = "Zomato", currentBalancePaise = 0L)
        val snap = WalletCalculator.calculateSnapshot(listOf(w), emptyList(), emptyList(), todayEpochDay)
        assertEquals(1, snap.activeWalletCount)
        assertEquals(0L, snap.totalEligibleValuePaise)
        assertTrue(snap.donutSegments.isEmpty())
    }

    @Test
    fun `multiple wallets from same platform and donut percentages sum to 100`() {
        val w1 = DigitalWallet(id = 1, name = "Personal", platform = "Amazon Pay", currentBalancePaise = 30_000L) // ₹300
        val w2 = DigitalWallet(id = 2, name = "Cashback", platform = "Amazon Pay", currentBalancePaise = 20_000L) // ₹200
        val w3 = DigitalWallet(id = 3, name = "Zomato", platform = "Zomato", currentBalancePaise = 50_000L) // ₹500
        val snap = WalletCalculator.calculateSnapshot(listOf(w1, w2, w3), emptyList(), emptyList(), todayEpochDay)

        assertEquals(100_000L, snap.totalEligibleValuePaise)
        assertEquals(3, snap.donutSegments.size)
        assertEquals(50.0f, snap.donutSegments.first { it.walletId == 3L }.percentage, 0.01f)
        assertEquals(30.0f, snap.donutSegments.first { it.walletId == 1L }.percentage, 0.01f)
        assertEquals(20.0f, snap.donutSegments.first { it.walletId == 2L }.percentage, 0.01f)
        assertEquals(100.0f, snap.donutSegments.sumOf { it.percentage.toDouble() }.toFloat(), 0.05f)
    }

    @Test
    fun `gift card partial redemption, full redemption, expiry, and no double counting`() {
        val linkedWallet = DigitalWallet(id = 10, name = "Amazon Pay", platform = "Amazon Pay", currentBalancePaise = 50_000L)
        val separateActive = GiftCard(id = 1, platform = "Myntra", voucherName = "Card A", originalValuePaise = 50_000L, remainingValuePaise = 40_000L, expiryEpochDay = todayEpochDay + 5)
        val fullRedeemed = GiftCard(id = 2, platform = "Myntra", voucherName = "Card B", originalValuePaise = 20_000L, remainingValuePaise = 0L)
        val expiredCard = GiftCard(id = 3, platform = "Flipkart", voucherName = "Old Voucher", originalValuePaise = 30_000L, remainingValuePaise = 30_000L, expiryEpochDay = todayEpochDay - 1)
        val alreadyInWallet = GiftCard(id = 4, platform = "Amazon Pay", voucherName = "Loaded Card", originalValuePaise = 50_000L, remainingValuePaise = 50_000L, includedInWalletId = 10L)
        val pointsWallet = DigitalWallet(id = 11, name = "Play Points", platform = "Google", walletType = WalletType.REWARD_POINTS, rewardPointsCount = 320L)

        val txs = listOf(
            WalletTransaction(id = 1, description = "Partial redeem", amountPaise = 10_000L, platform = "Myntra", giftCardId = 1, timestamp = nowMillis, type = WalletTxType.PARTIAL_REDEMPTION, remainingBalancePaise = 40_000L, isInflow = false)
        )

        val snap = WalletCalculator.calculateSnapshot(
            wallets = listOf(linkedWallet, pointsWallet),
            giftCards = listOf(separateActive, fullRedeemed, expiredCard, alreadyInWallet),
            transactions = txs,
            todayEpochDay = todayEpochDay
        )

        // Eligible = ₹500 (Amazon Pay wallet) + ₹400 (Myntra Card A) = ₹900.
        // Excludes: fullRedeemed (₹0), expiredCard (₹300), alreadyInWallet (prevents double count), pointsWallet (unknown ₹ value).
        assertEquals(90_000L, snap.totalEligibleValuePaise)
        assertEquals(50_000L, snap.totalCashWalletValuePaise)
        assertEquals(40_000L, snap.totalEligibleGiftCardValuePaise)
        assertEquals(1, snap.expiringSoonCount)
        assertEquals(1, snap.expiredGiftCardCount)
        assertEquals(1, snap.fullyRedeemedCount)
        assertEquals(10_000L, snap.totalRedeemedPaise)
        assertEquals(320L, snap.totalUnknownPointsCount)
        assertEquals(GiftCardStatus.PARTIALLY_REDEEMED, WalletCalculator.effectiveStatus(separateActive, todayEpochDay))
        assertEquals(GiftCardStatus.FULLY_REDEEMED, WalletCalculator.effectiveStatus(fullRedeemed, todayEpochDay))
        assertEquals(GiftCardStatus.EXPIRED, WalletCalculator.effectiveStatus(expiredCard, todayEpochDay))
    }

    @Test
    fun `missing expiry date stays active without inventing expiry`() {
        val card = GiftCard(id = 1, platform = "BookMyShow", voucherName = "Movie Card", originalValuePaise = 25_000L, remainingValuePaise = 25_000L, expiryEpochDay = null)
        assertEquals(GiftCardStatus.ACTIVE, WalletCalculator.effectiveStatus(card, todayEpochDay))
        assertFalse(WalletCalculator.isExpiringSoon(card, todayEpochDay))
        assertTrue(WalletCalculator.isEligibleGiftCard(card, todayEpochDay))
    }

    @Test
    fun `duplicate wallet and gift card detection works`() {
        val w1 = DigitalWallet(id = 1, name = "Amazon Pay", platform = "Amazon Pay", walletType = WalletType.CASH_WALLET)
        val wDup = DigitalWallet(id = 0, name = "amazon pay ", platform = "AMAZON PAY", walletType = WalletType.CASH_WALLET)
        val wDiff = DigitalWallet(id = 0, name = "Gift Balance", platform = "Amazon Pay", walletType = WalletType.GIFT_BALANCE)
        assertTrue(WalletCalculator.isDuplicateWallet(wDup, listOf(w1)))
        assertFalse(WalletCalculator.isDuplicateWallet(wDiff, listOf(w1)))

        val g1 = GiftCard(id = 1, platform = "Zomato", voucherName = "Birthday", originalValuePaise = 50_000L, remainingValuePaise = 50_000L, dateReceived = nowMillis)
        val gDup = GiftCard(id = 0, platform = "zomato", voucherName = "birthday", originalValuePaise = 50_000L, remainingValuePaise = 50_000L, dateReceived = nowMillis + 1000)
        val gDiff = GiftCard(id = 0, platform = "Zomato", voucherName = "Card 2", originalValuePaise = 50_000L, remainingValuePaise = 50_000L, dateReceived = nowMillis)
        assertTrue(WalletCalculator.isDuplicateGiftCard(gDup, listOf(g1), zone))
        assertFalse(WalletCalculator.isDuplicateGiftCard(gDiff, listOf(g1), zone))
    }

    @Test
    fun `wallet analytics computes real value over time and monthly redemptions without fabricating history`() {
        val day1 = today.minusDays(5).atStartOfDay(zone).toInstant().toEpochMilli()
        val day2 = today.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val txs = listOf(
            WalletTransaction(id = 1, description = "Add", amountPaise = 100_000L, platform = "Amazon Pay", timestamp = day1, type = WalletTxType.BALANCE_ADDED, remainingBalancePaise = 100_000L, isInflow = true),
            WalletTransaction(id = 2, description = "Redeem", amountPaise = 25_000L, platform = "Amazon Pay", timestamp = day2, type = WalletTxType.AMOUNT_REDEEMED, remainingBalancePaise = 75_000L, isInflow = false)
        )
        val line = WalletCalculator.computeValueOverTime(txs, WalletAnalyticsRange.WEEKLY, nowMillis, zone)
        assertEquals(2, line.size) // Strictly only the 2 real days — never invents 7 fake points
        assertEquals(100_000L, line[0].valuePaise)
        assertEquals(75_000L, line[1].valuePaise)

        val bars = WalletCalculator.computeMonthlyRedemptions(txs, zone)
        assertEquals(1, bars.size)
        assertEquals(25_000L, bars[0].valuePaise)
    }

    @Test
    fun `wallet operations never alter SBI balance, mothers savings, my savings, or available to spend`() {
        val sbi = BankAccount(id = 1L, name = "SBI", openingBalancePaise = 500_000L, isPrimary = true)
        val bankTxs = listOf(
            LedgerTransaction(id = 1, title = "From Mother", amountPaise = 100_000L, timestamp = nowMillis, type = TransactionType.SAVINGS_CONTRIBUTION, category = "Savings", accountId = 1L, fromBucket = FinancialBucket.UNALLOCATED, toBucket = FinancialBucket.MOTHERS_SAVINGS),
            LedgerTransaction(id = 2, title = "My Save", amountPaise = 50_000L, timestamp = nowMillis, type = TransactionType.SAVINGS_CONTRIBUTION, category = "Savings", accountId = 1L, fromBucket = FinancialBucket.UNALLOCATED, toBucket = FinancialBucket.MY_SAVINGS),
            LedgerTransaction(id = 3, title = "Spend Budget", amountPaise = 40_000L, timestamp = nowMillis, type = TransactionType.INTERNAL_TRANSFER, category = "Allocation", accountId = 1L, fromBucket = FinancialBucket.UNALLOCATED, toBucket = FinancialBucket.AVAILABLE_TO_SPEND)
        )
        val bankBefore = FinanceCalculator.calculateSnapshot(listOf(sbi), bankTxs, emptyList(), emptyList(), emptyList(), nowMillis, zone)

        // Add large digital wallet + gift cards — bank snapshot must stay bit-for-bit identical!
        val walletSnap = WalletCalculator.calculateSnapshot(
            wallets = listOf(DigitalWallet(id = 1, name = "Amazon Pay", platform = "Amazon Pay", currentBalancePaise = 200_000L)),
            giftCards = listOf(GiftCard(id = 1, platform = "Flipkart", voucherName = "Card", originalValuePaise = 150_000L, remainingValuePaise = 150_000L)),
            transactions = emptyList(),
            todayEpochDay = todayEpochDay
        )
        assertEquals(350_000L, walletSnap.totalEligibleValuePaise)

        // Even after transferring ₹500 from Amazon Pay to SBI, Total Gained MUST stay ₹0 (not counted as new income twice).
        val afterTransfer = FinanceCalculator.calculateSnapshot(
            listOf(sbi),
            bankTxs + LedgerTransaction(id = 4, title = "From Amazon Pay", amountPaise = 50_000L, timestamp = nowMillis + 1000, type = TransactionType.PLATFORM_TO_BANK_WITHDRAWAL, category = "Wallet Transfer", accountId = 1L, toBucket = FinancialBucket.UNALLOCATED),
            emptyList(), emptyList(), emptyList(), nowMillis, zone
        )
        assertEquals(bankBefore.totalGainedPaise, afterTransfer.totalGainedPaise)
        assertEquals(bankBefore.mothersSavings.currentBalancePaise, afterTransfer.mothersSavings.currentBalancePaise)
        assertEquals(bankBefore.mySavings.currentBalancePaise, afterTransfer.mySavings.currentBalancePaise)
        assertEquals(bankBefore.availableToSpend.currentBalancePaise, afterTransfer.availableToSpend.currentBalancePaise)
        assertEquals(550_000L, afterTransfer.totalBankBalancePaise)
        assertTrue(afterTransfer.isReconciled)
    }
}
