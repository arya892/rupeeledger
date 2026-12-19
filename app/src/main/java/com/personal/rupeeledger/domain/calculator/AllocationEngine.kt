package com.personal.rupeeledger.domain.calculator

import com.personal.rupeeledger.domain.model.AllocationMode
import com.personal.rupeeledger.domain.model.AllocationRule
import com.personal.rupeeledger.domain.model.AllocationSplit
import com.personal.rupeeledger.domain.model.FinancialBucket

/**
 * Evaluates optional user-defined allocation rules against an incoming transaction.
 * Never forces a rule or percentage; any unallocated remainder stays in UNALLOCATED.
 */
object AllocationEngine {

    fun findMatchingRule(sourceOrSender: String, rules: List<AllocationRule>): AllocationRule? {
        if (sourceOrSender.isBlank()) return null
        val normalized = sourceOrSender.trim().lowercase()
        return rules
            .filter { it.isEnabled && it.sourceKeyword.isNotBlank() }
            .sortedByDescending { it.priority }
            .firstOrNull { rule ->
                rule.sourceKeyword
                    .split(",")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() }
                    .any { keyword -> normalized.contains(keyword) }
            }
    }

    /**
     * Computes exact integer-paise splits for an incoming amount.
     * Guarantees sum(splits) <= amountPaise and merges duplicate buckets cleanly.
     */
    fun computeSplits(amountPaise: Long, rule: AllocationRule): List<AllocationSplit> {
        if (amountPaise <= 0L || rule.splits.isEmpty()) return emptyList()
        var remaining = amountPaise
        val accumulated = linkedMapOf<FinancialBucket, Long>()

        // Apply fixed amounts first so percentages can operate cleanly on remaining if mixed,
        // OR respect user rule order sequentially capped to remaining.
        for (ruleSplit in rule.splits) {
            if (remaining <= 0L) break
            val desired = when (ruleSplit.mode) {
                AllocationMode.FIXED_AMOUNT -> ruleSplit.value.coerceAtLeast(0L)
                AllocationMode.PERCENTAGE -> {
                    val pct = ruleSplit.value.coerceIn(0L, 100L)
                    (amountPaise * pct) / 100L
                }
            }
            val applied = desired.coerceAtMost(remaining)
            if (applied > 0L) {
                accumulated[ruleSplit.bucket] = (accumulated[ruleSplit.bucket] ?: 0L) + applied
                remaining -= applied
            }
        }

        return accumulated.entries.map { AllocationSplit(it.key, it.value) }
    }
}
