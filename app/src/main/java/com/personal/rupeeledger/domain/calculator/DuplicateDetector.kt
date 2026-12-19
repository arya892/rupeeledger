package com.personal.rupeeledger.domain.calculator

import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.TransactionType
import java.security.MessageDigest
import kotlin.math.abs

/**
 * Prevents duplicate transactions across repeated notifications, SMS + UPI app double-alerts,
 * and manually entered transactions.
 */
object DuplicateDetector {

    /** Default window within which identical amount + direction alerts are treated as duplicates (5 min). */
    const val DEFAULT_TIME_WINDOW_MS = 5 * 60 * 1000L

    fun buildSignature(
        amountPaise: Long,
        isCredit: Boolean,
        timestamp: Long,
        referenceId: String?,
        senderOrMerchant: String
    ): String {
        val minuteBucket = timestamp / (60 * 1000L)
        val raw = if (!referenceId.isNullOrBlank()) {
            "REF:${referenceId.trim().uppercase()}|$amountPaise|$isCredit"
        } else {
            val cleanSender = senderOrMerchant.trim().lowercase().replace(Regex("\\s+"), " ").take(40)
            "FUZZY:$amountPaise|$isCredit|$minuteBucket|$cleanSender"
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
    }

    fun isDuplicateInLedger(
        candidate: DetectedNotification,
        existingTransactions: List<LedgerTransaction>,
        timeWindowMs: Long = DEFAULT_TIME_WINDOW_MS
    ): Boolean {
        val candRef = candidate.referenceId?.trim()?.uppercase()
        for (tx in existingTransactions) {
            // 1. Exact reference ID (UPI Ref / UTR) match is definitive.
            val txRef = tx.referenceId?.trim()?.uppercase()
            if (!candRef.isNullOrBlank() && !txRef.isNullOrBlank() && candRef == txRef) {
                return true
            }
            // 2. Exact notification signature match.
            if (!tx.notificationSignature.isNullOrBlank() && tx.notificationSignature == candidate.signature) {
                return true
            }
            // 3. Same amount, same direction, within tight time window (catches SMS + GPay double alerts).
            val txIsCredit = when (tx.type) {
                TransactionType.INCOME,
                TransactionType.PLATFORM_TO_BANK_WITHDRAWAL -> true
                TransactionType.EXPENSE -> false
                TransactionType.RECONCILIATION_ADJUSTMENT -> tx.isCredit
                else -> continue
            }
            if (txIsCredit == candidate.isCredit &&
                tx.amountPaise == candidate.amountPaise &&
                abs(tx.timestamp - candidate.timestamp) <= timeWindowMs
            ) {
                return true
            }
        }
        return false
    }

    fun isDuplicateInQueue(
        candidate: DetectedNotification,
        existingQueue: List<DetectedNotification>,
        timeWindowMs: Long = DEFAULT_TIME_WINDOW_MS
    ): Boolean {
        val candRef = candidate.referenceId?.trim()?.uppercase()
        return existingQueue.any { item ->
            val itemRef = item.referenceId?.trim()?.uppercase()
            val refMatch = !candRef.isNullOrBlank() && !itemRef.isNullOrBlank() && candRef == itemRef
            val sigMatch = item.signature == candidate.signature
            val fuzzyMatch = item.isCredit == candidate.isCredit &&
                item.amountPaise == candidate.amountPaise &&
                abs(item.timestamp - candidate.timestamp) <= timeWindowMs
            refMatch || sigMatch || fuzzyMatch
        }
    }
}
