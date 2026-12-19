package com.personal.rupeeledger.domain.calculator

import com.personal.rupeeledger.domain.model.DigitalWallet
import com.personal.rupeeledger.domain.model.DonutSegment
import com.personal.rupeeledger.domain.model.GiftCard
import com.personal.rupeeledger.domain.model.GiftCardStatus
import com.personal.rupeeledger.domain.model.WalletAnalyticsPoint
import com.personal.rupeeledger.domain.model.WalletAnalyticsRange
import com.personal.rupeeledger.domain.model.WalletSnapshot
import com.personal.rupeeledger.domain.model.WalletTransaction
import com.personal.rupeeledger.domain.model.WalletTxType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Pure, single-source-of-truth calculation engine for the Wallets & Gift Cards module.
 *
 * Strictly separate from main bank ledger (SBI, Mother's Savings, My Savings, Available to Spend).
 * Never fabricates balances, percentages, or historical series.
 */
object WalletCalculator {

    const val EXPIRING_SOON_DAYS = 14L

    /** Evaluates a gift card's true effective status given today's date. */
    fun effectiveStatus(card: GiftCard, todayEpochDay: Long = LocalDate.now().toEpochDay()): GiftCardStatus {
        if (card.remainingValuePaise <= 0L) return GiftCardStatus.FULLY_REDEEMED
        if (card.status == GiftCardStatus.EXPIRED) return GiftCardStatus.EXPIRED
        if (card.expiryEpochDay != null && card.expiryEpochDay < todayEpochDay) return GiftCardStatus.EXPIRED
        return if (card.remainingValuePaise < card.originalValuePaise) {
            GiftCardStatus.PARTIALLY_REDEEMED
        } else {
            GiftCardStatus.ACTIVE
        }
    }

    fun isExpiringSoon(
        card: GiftCard,
        todayEpochDay: Long = LocalDate.now().toEpochDay(),
        windowDays: Long = EXPIRING_SOON_DAYS
    ): Boolean {
        val status = effectiveStatus(card, todayEpochDay)
        if (status == GiftCardStatus.EXPIRED || status == GiftCardStatus.FULLY_REDEEMED) return false
        val expiry = card.expiryEpochDay ?: return false
        return expiry in todayEpochDay..(todayEpochDay + windowDays)
    }

    fun isEligibleGiftCard(card: GiftCard, todayEpochDay: Long = LocalDate.now().toEpochDay()): Boolean {
        // Exclude expired, fully redeemed, zero-remaining, and cards already counted inside a wallet.
        if (card.includedInWalletId != null) return false
        val status = effectiveStatus(card, todayEpochDay)
        return (status == GiftCardStatus.ACTIVE || status == GiftCardStatus.PARTIALLY_REDEEMED) &&
            card.remainingValuePaise > 0L
    }

    fun isEligibleWallet(wallet: DigitalWallet): Boolean {
        return wallet.isActive &&
            wallet.walletType.isMonetaryEligible &&
            wallet.currentBalancePaise > 0L
    }

    fun calculateSnapshot(
        wallets: List<DigitalWallet>,
        giftCards: List<GiftCard>,
        transactions: List<WalletTransaction>,
        todayEpochDay: Long = LocalDate.now().toEpochDay()
    ): WalletSnapshot {
        val activeWallets = wallets.filter { it.isActive }
        val eligibleWallets = activeWallets.filter { isEligibleWallet(it) }
        val totalWalletCash = eligibleWallets.sumOf { it.currentBalancePaise }

        val cardsWithStatus = giftCards.map { it to effectiveStatus(it, todayEpochDay) }
        val eligibleCards = cardsWithStatus
            .filter { (card, status) ->
                card.includedInWalletId == null &&
                    (status == GiftCardStatus.ACTIVE || status == GiftCardStatus.PARTIALLY_REDEEMED) &&
                    card.remainingValuePaise > 0L
            }
            .map { it.first }
        val totalGiftCardEligible = eligibleCards.sumOf { it.remainingValuePaise }
        val totalEligible = totalWalletCash + totalGiftCardEligible

        val expiringSoonCards = cardsWithStatus
            .map { it.first }
            .filter { isExpiringSoon(it, todayEpochDay) }
            .sortedBy { it.expiryEpochDay ?: Long.MAX_VALUE }

        val totalAdded = transactions
            .filter {
                it.type == WalletTxType.BALANCE_ADDED ||
                    it.type == WalletTxType.GIFT_CARD_RECEIVED ||
                    it.type == WalletTxType.VOUCHER_RECEIVED
            }
            .sumOf { it.amountPaise.coerceAtLeast(0L) }

        val totalRedeemed = transactions
            .filter {
                it.type == WalletTxType.AMOUNT_REDEEMED ||
                    it.type == WalletTxType.PARTIAL_REDEMPTION
            }
            .sumOf { it.amountPaise.coerceAtLeast(0L) }

        val unknownPoints = activeWallets
            .filter { !it.walletType.isMonetaryEligible }
            .sumOf { it.rewardPointsCount.coerceAtLeast(0L) }

        // Build proportional interactive donut segments (one per eligible wallet + platform-grouped eligible gift cards).
        val rawSegments = mutableListOf<DonutSegment>()
        if (totalEligible > 0L) {
            for (w in eligibleWallets) {
                rawSegments.add(
                    DonutSegment(
                        id = "wallet_${w.id}",
                        label = if (w.name.equals(w.platform, ignoreCase = true)) w.platform else "${w.name} (${w.platform})",
                        platform = w.platform,
                        valuePaise = w.currentBalancePaise,
                        percentage = (w.currentBalancePaise.toDouble() / totalEligible.toDouble() * 100.0).toFloat(),
                        isGiftCardAggregate = false,
                        walletId = w.id
                    )
                )
            }
            val cardsByPlatform = eligibleCards.groupBy { it.platform.trim() }
            for ((platform, list) in cardsByPlatform) {
                val sum = list.sumOf { it.remainingValuePaise }
                if (sum > 0L) {
                    val label = if (list.size == 1) "${platform} Gift Card" else "$platform Cards (${list.size})"
                    rawSegments.add(
                        DonutSegment(
                            id = "gc_${platform.lowercase()}",
                            label = label,
                            platform = platform,
                            valuePaise = sum,
                            percentage = (sum.toDouble() / totalEligible.toDouble() * 100.0).toFloat(),
                            isGiftCardAggregate = true
                        )
                    )
                }
            }
        }

        val sortedSegments = rawSegments.sortedByDescending { it.valuePaise }

        return WalletSnapshot(
            totalEligibleValuePaise = totalEligible,
            totalCashWalletValuePaise = totalWalletCash,
            totalEligibleGiftCardValuePaise = totalGiftCardEligible,
            activeWalletCount = activeWallets.size,
            activeGiftCardCount = cardsWithStatus.count {
                it.second == GiftCardStatus.ACTIVE || it.second == GiftCardStatus.PARTIALLY_REDEEMED
            },
            expiringSoonCount = expiringSoonCards.size,
            expiredGiftCardCount = cardsWithStatus.count { it.second == GiftCardStatus.EXPIRED },
            fullyRedeemedCount = cardsWithStatus.count { it.second == GiftCardStatus.FULLY_REDEEMED },
            totalAddedPaise = totalAdded,
            totalRedeemedPaise = totalRedeemed,
            totalUnknownPointsCount = unknownPoints,
            donutSegments = sortedSegments,
            expiringSoonCards = expiringSoonCards
        )
    }

    /**
     * Reconstructs real historical wallet value strictly from stored wallet transactions.
     * Never invents data points prior to the earliest recorded transaction.
     */
    fun computeValueOverTime(
        transactions: List<WalletTransaction>,
        range: WalletAnalyticsRange,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<WalletAnalyticsPoint> {
        if (transactions.isEmpty()) return emptyList()
        val sorted = transactions.sortedBy { it.timestamp }
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val cutoffDate: LocalDate? = when (range) {
            WalletAnalyticsRange.WEEKLY -> today.minusDays(6)
            WalletAnalyticsRange.MONTHLY -> today.minusDays(29)
            WalletAnalyticsRange.YEARLY -> today.minusDays(364)
            WalletAnalyticsRange.ALL -> null
        }
        val fmt = DateTimeFormatter.ofPattern(
            if (range == WalletAnalyticsRange.YEARLY || range == WalletAnalyticsRange.ALL) "MMM yy" else "dd MMM"
        )

        var running = 0L
        val byDate = linkedMapOf<LocalDate, Long>()
        for (tx in sorted) {
            val d = Instant.ofEpochMilli(tx.timestamp).atZone(zoneId).toLocalDate()
            val signedDelta = if (tx.isInflow) tx.amountPaise else -tx.amountPaise
            running = (running + signedDelta).coerceAtLeast(0L)
            if (cutoffDate == null || !d.isBefore(cutoffDate)) {
                byDate[d] = running
            }
        }

        // If all transactions were strictly before cutoff, show single honest carry-over point for today.
        if (byDate.isEmpty()) {
            return listOf(WalletAnalyticsPoint(today.format(fmt), running))
        }
        return byDate.entries.map { (date, valPaise) ->
            WalletAnalyticsPoint(date.format(fmt), valPaise)
        }
    }

    /** Computes actual monthly redemption totals strictly from stored redemption records. */
    fun computeMonthlyRedemptions(
        transactions: List<WalletTransaction>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<WalletAnalyticsPoint> {
        val redemptions = transactions.filter {
            it.type == WalletTxType.AMOUNT_REDEEMED || it.type == WalletTxType.PARTIAL_REDEMPTION
        }
        if (redemptions.isEmpty()) return emptyList()
        val fmt = DateTimeFormatter.ofPattern("MMM yy")
        return redemptions
            .groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zoneId)) }
            .toSortedMap()
            .entries
            .toList()
            .takeLast(12)
            .map { (ym, list) ->
                WalletAnalyticsPoint(ym.format(fmt), list.sumOf { tx -> tx.amountPaise })
            }
    }

    /** Checks for accidental duplicate wallet (same name + platform + type). */
    fun isDuplicateWallet(candidate: DigitalWallet, existing: List<DigitalWallet>): Boolean {
        return existing.any {
            it.id != candidate.id &&
                it.name.trim().equals(candidate.name.trim(), ignoreCase = true) &&
                it.platform.trim().equals(candidate.platform.trim(), ignoreCase = true) &&
                it.walletType == candidate.walletType
        }
    }

    /** Checks for accidental duplicate gift card (same platform + voucher name + value + received day). */
    fun isDuplicateGiftCard(candidate: GiftCard, existing: List<GiftCard>, zoneId: ZoneId = ZoneId.systemDefault()): Boolean {
        val candDay = Instant.ofEpochMilli(candidate.dateReceived).atZone(zoneId).toLocalDate()
        return existing.any {
            it.id != candidate.id &&
                it.platform.trim().equals(candidate.platform.trim(), ignoreCase = true) &&
                it.voucherName.trim().equals(candidate.voucherName.trim(), ignoreCase = true) &&
                it.originalValuePaise == candidate.originalValuePaise &&
                Instant.ofEpochMilli(it.dateReceived).atZone(zoneId).toLocalDate() == candDay
        }
    }
}
