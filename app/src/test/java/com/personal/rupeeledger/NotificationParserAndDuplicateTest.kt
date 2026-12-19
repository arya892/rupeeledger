package com.personal.rupeeledger

import com.personal.rupeeledger.domain.calculator.DuplicateDetector
import com.personal.rupeeledger.domain.model.ConfidenceLevel
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.LedgerTransaction
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.domain.parser.TransactionNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserAndDuplicateTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `parses SBI SMS debit accurately`() {
        val result = TransactionNotificationParser.parse(
            packageName = "com.google.android.apps.messaging",
            title = "AX-SBIUPI",
            bodyText = "Dear UPI user A/C X1234 debited by Rs 250.00 on date 19Dec26 trf to SWIGGY Refno 635214890123.",
            timestamp = now
        )
        assertNotNull(result)
        assertEquals(25_000L, result!!.amountPaise)
        assertFalse(result.isCredit)
        assertEquals("1234", result.accountSuffix)
        assertEquals("635214890123", result.referenceId)
        assertEquals("Food & Dining", result.suggestedCategory)
        assertEquals(ConfidenceLevel.HIGH, result.confidence)
    }

    @Test
    fun `parses SBI credit from mother and hints mothers savings`() {
        val result = TransactionNotificationParser.parse(
            packageName = "com.sbi.lotusintouch",
            title = "SBI Credit Alert",
            bodyText = "Your A/c XX4321 credited with INR 2,000.00 from Mother via UPI Ref 987654321012.",
            timestamp = now
        )
        assertNotNull(result)
        assertTrue(result!!.isCredit)
        assertEquals(200_000L, result.amountPaise)
        assertEquals(FinancialBucket.MOTHERS_SAVINGS, result.suggestedBucket)
        assertEquals("987654321012", result.referenceId)
        assertEquals(ConfidenceLevel.HIGH, result.confidence)
    }

    @Test
    fun `parses Google Opinion Rewards notification as off-bank micro earning`() {
        val result = TransactionNotificationParser.parse(
            packageName = "com.google.android.apps.paidtasks",
            title = "Google Opinion Rewards",
            bodyText = "You earned ₹12.50 from a short survey!",
            timestamp = now
        )
        assertNotNull(result)
        assertTrue(result!!.isReward)
        assertTrue(result.isCredit)
        assertEquals(1_250L, result.amountPaise)
        assertEquals(TransactionType.MICRO_EARNING, result.suggestedType)
        assertNull(result.suggestedBucket)
    }

    @Test
    fun `rejects OTP, PIN, promo spam, and unsupported personal apps`() {
        assertNull(
            TransactionNotificationParser.parse(
                "com.google.android.apps.messaging",
                "SBI",
                "OTP for Rs 500 transaction is 482910. Do not share OTP with anyone.",
                now
            )
        )
        assertNull(
            TransactionNotificationParser.parse(
                "net.one97.paytm",
                "Offer!",
                "Win up to ₹1000 cashback on your next payment! Apply now.",
                now
            )
        )
        assertNull(
            TransactionNotificationParser.parse(
                "com.whatsapp",
                "Friend",
                "Sent you ₹500 on GPay",
                now
            )
        )
        assertNull(
            TransactionNotificationParser.parse(
                "com.google.android.apps.messaging",
                "Friend",
                "Hey bro send me ₹100 for tea later",
                now
            )
        )
    }

    @Test
    fun `duplicate detector catches exact reference match and fuzzy SMS plus UPI double alerts`() {
        val detected = TransactionNotificationParser.parse(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Paid ₹150.00 to Cafe",
            bodyText = "Paid ₹150.00 to Cafe via UPI Ref 112233445566",
            timestamp = now
        )!!

        val exactRefTx = LedgerTransaction(
            id = 1, title = "Cafe", amountPaise = 15_000L, timestamp = now - 60_000,
            type = TransactionType.EXPENSE, category = "Food", referenceId = "112233445566"
        )
        assertTrue(DuplicateDetector.isDuplicateInLedger(detected, listOf(exactRefTx)))

        val fuzzyTx = LedgerTransaction(
            id = 2, title = "Cafe SMS", amountPaise = 15_000L, timestamp = now + 45_000,
            type = TransactionType.EXPENSE, category = "Food", referenceId = null
        )
        assertTrue(DuplicateDetector.isDuplicateInLedger(detected, listOf(fuzzyTx)))

        val differentAmountTx = LedgerTransaction(
            id = 3, title = "Other", amountPaise = 20_000L, timestamp = now,
            type = TransactionType.EXPENSE, category = "Food"
        )
        assertFalse(DuplicateDetector.isDuplicateInLedger(detected, listOf(differentAmountTx)))
    }
}
