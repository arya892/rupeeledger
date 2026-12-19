package com.personal.rupeeledger.domain.parser

import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.calculator.DuplicateDetector
import com.personal.rupeeledger.domain.model.ConfidenceLevel
import com.personal.rupeeledger.domain.model.DetectedNotification
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.TransactionType

/**
 * Pure Kotlin, strictly local parser for Indian bank SMS, SBI, UPI, and micro-earning notifications.
 *
 * Privacy guarantees:
 * - Only processes explicitly allowlisted financial/SMS/reward packages.
 * - Immediately rejects OTPs, PINs, CVVs, passwords, and unrelated messages.
 * - Does not claim to be direct bank API access; uncertain alerts are marked MEDIUM/LOW for user review.
 */
object TransactionNotificationParser {

    enum class SourceGroup { SBI_BANK, UPI_APP, SMS_APP, OTHER_BANK, REWARD_APP, UNSUPPORTED }

    val SUPPORTED_PACKAGES: Map<String, Pair<String, SourceGroup>> = mapOf(
        // SBI apps
        "com.sbi.lotusintouch" to ("YONO SBI" to SourceGroup.SBI_BANK),
        "com.sbi.SBIFreedomPlus" to ("YONO Lite SBI" to SourceGroup.SBI_BANK),
        "com.sbi.upi" to ("BHIM SBI Pay" to SourceGroup.SBI_BANK),
        "com.sbicard.app" to ("SBI Card" to SourceGroup.SBI_BANK),
        // UPI apps
        "com.google.android.apps.nbu.paisa.user" to ("Google Pay" to SourceGroup.UPI_APP),
        "com.phonepe.app" to ("PhonePe" to SourceGroup.UPI_APP),
        "net.one97.paytm" to ("Paytm" to SourceGroup.UPI_APP),
        "in.org.npci.upiapp" to ("BHIM" to SourceGroup.UPI_APP),
        "in.amazon.mShop.android.shopping" to ("Amazon Pay" to SourceGroup.UPI_APP),
        "com.dreamplug.androidapp" to ("CRED" to SourceGroup.UPI_APP),
        // Other banks
        "com.snapwork.hdfc" to ("HDFC Bank" to SourceGroup.OTHER_BANK),
        "com.csam.icici.bank.imobile" to ("ICICI iMobile" to SourceGroup.OTHER_BANK),
        "com.axis.mobile" to ("Axis Mobile" to SourceGroup.OTHER_BANK),
        "com.msf.kbank.mobile" to ("Kotak Mobile" to SourceGroup.OTHER_BANK),
        "com.fedmobile" to ("FedMobile" to SourceGroup.OTHER_BANK),
        // SMS apps (only financial messages pass regex + keyword filter)
        "com.google.android.apps.messaging" to ("SMS" to SourceGroup.SMS_APP),
        "com.samsung.android.messaging" to ("SMS" to SourceGroup.SMS_APP),
        "com.android.mms" to ("SMS" to SourceGroup.SMS_APP),
        "com.oneplus.mms" to ("SMS" to SourceGroup.SMS_APP),
        "com.microsoft.android.smsorganizer" to ("SMS Organizer" to SourceGroup.SMS_APP),
        // Micro-earning / reward apps
        "com.google.android.apps.paidtasks" to ("Google Opinion Rewards" to SourceGroup.REWARD_APP),
        "com.microsoft.rewards" to ("Microsoft Rewards" to SourceGroup.REWARD_APP)
    )

    private val SECURITY_REJECT_PATTERNS = listOf(
        Regex("\\botp\\b", RegexOption.IGNORE_CASE),
        Regex("one[\\s-]?time[\\s-]?password", RegexOption.IGNORE_CASE),
        Regex("verification\\s+code", RegexOption.IGNORE_CASE),
        Regex("\\bmpin\\b", RegexOption.IGNORE_CASE),
        Regex("upi\\s+pin", RegexOption.IGNORE_CASE),
        Regex("\\bcvv\\b", RegexOption.IGNORE_CASE),
        Regex("do\\s+not\\s+share", RegexOption.IGNORE_CASE),
        Regex("secret\\s+(code|pin)", RegexOption.IGNORE_CASE),
        Regex("reset\\s+password", RegexOption.IGNORE_CASE),
        Regex("login\\s+(alert|password|attempt)", RegexOption.IGNORE_CASE)
    )

    private val PROMO_REJECT_PATTERNS = listOf(
        Regex("win\\s+up\\s+to", RegexOption.IGNORE_CASE),
        Regex("cashback\\s+up\\s+to", RegexOption.IGNORE_CASE),
        Regex("offer\\s+expires", RegexOption.IGNORE_CASE),
        Regex("pre[-\\s]?approved", RegexOption.IGNORE_CASE),
        Regex("apply\\s+now", RegexOption.IGNORE_CASE),
        Regex("flat\\s+(?:rs\\.?|₹|inr)\\s*\\d+\\s+off", RegexOption.IGNORE_CASE),
        Regex("coupon\\s+code", RegexOption.IGNORE_CASE)
    )

    private val AMOUNT_REGEX = Regex(
        """(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val ALT_AMOUNT_REGEX = Regex(
        """(?:debited|credited|paid|sent|received|spent)\s+(?:by\s+|of\s+|with\s+)?(?:₹|Rs\.?|INR)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val ACCOUNT_SUFFIX_REGEX = Regex(
        """(?:a/c|acct|account|card)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)\s*)?[xX*•.]*\s*(\d{3,6})""",
        RegexOption.IGNORE_CASE
    )
    private val REF_ID_REGEX = Regex(
        """(?:upi\s*ref(?:\s*no\.?)?|utr|ref(?:\s*no\.?|\s*id)?|txn\s*id|transaction\s*id)\s*[:#\-]?\s*([A-Za-z0-9]{8,22})""",
        RegexOption.IGNORE_CASE
    )
    private val CREDIT_KEYWORDS = listOf(
        "credited", "received", "deposited", "sent you", "paid you",
        "refund", "refunded", "money received", "earned", "rewarded", "cashback credited"
    )
    private val DEBIT_KEYWORDS = listOf(
        "debited", "spent", "paid to", "paid ₹", "paid rs", "paid inr", "sent to", "withdrawn",
        "deducted", "charged", "purchase", "you paid", "payment of", "sent rs", "sent ₹", "sent inr"
    )
    private val BANK_SMS_SENDER_HINTS = listOf(
        "sbi", "sbiinb", "sbiupi", "sbipsg", "sbicrd", "hdfc", "icici", "axis", "kotak",
        "upi", "bank", "a/c", "acct", "imps", "neft", "rtgs"
    )

    fun sourceGroupFor(packageName: String): SourceGroup {
        return SUPPORTED_PACKAGES[packageName]?.second ?: SourceGroup.UNSUPPORTED
    }

    fun appDisplayName(packageName: String): String {
        return SUPPORTED_PACKAGES[packageName]?.first ?: packageName
    }

    fun parse(
        packageName: String,
        title: String,
        bodyText: String,
        timestamp: Long = System.currentTimeMillis(),
        allowUpiApps: Boolean = true,
        allowBankSms: Boolean = true,
        allowRewardApps: Boolean = true
    ): DetectedNotification? {
        val entry = SUPPORTED_PACKAGES[packageName] ?: return null
        val (appName, group) = entry

        if (group == SourceGroup.UPI_APP && !allowUpiApps) return null
        if (group == SourceGroup.SMS_APP && !allowBankSms) return null
        if (group == SourceGroup.REWARD_APP && !allowRewardApps) return null

        val combined = "$title $bodyText".replace(Regex("\\s+"), " ").trim()
        if (combined.length < 6) return null

        // 1. Strict privacy/security filter: never capture OTPs, PINs, CVVs, passwords.
        if (SECURITY_REJECT_PATTERNS.any { it.containsMatchIn(combined) }) return null
        if (PROMO_REJECT_PATTERNS.any { it.containsMatchIn(combined) }) return null

        val lower = combined.lowercase()

        // 2. For SMS apps, require at least one bank/UPI hint so personal texts are ignored immediately.
        if (group == SourceGroup.SMS_APP && BANK_SMS_SENDER_HINTS.none { lower.contains(it) }) {
            return null
        }

        // 3. Extract monetary amount (reject ₹0 or invalid).
        val amountMatch = AMOUNT_REGEX.find(combined) ?: ALT_AMOUNT_REGEX.find(combined) ?: return null
        val amountPaise = CurrencyFormatter.parseRupeesToPaise(amountMatch.groupValues[1]) ?: return null
        if (amountPaise <= 0L) return null

        // 4. Determine direction (reward / credit / debit).
        val isRewardApp = group == SourceGroup.REWARD_APP ||
            lower.contains("survey reward") ||
            lower.contains("opinion reward") ||
            lower.contains("earned a reward")

        val hasCredit = CREDIT_KEYWORDS.any { lower.contains(it) } ||
            Regex("\\byou\\s+earned\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined)
        val hasDebit = DEBIT_KEYWORDS.any { lower.contains(it) }

        val isCredit = when {
            isRewardApp -> true
            hasCredit && !hasDebit -> true
            hasDebit && !hasCredit -> false
            hasCredit && hasDebit -> {
                // Use earliest keyword occurrence (e.g. "Rs 50 credited for refund of debit").
                val cIdx = CREDIT_KEYWORDS.mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                val dIdx = DEBIT_KEYWORDS.mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                cIdx <= dIdx
            }
            else -> return null // Ambiguous notification with neither credit nor debit keyword
        }

        // 5. Extract metadata.
        val accountSuffix = ACCOUNT_SUFFIX_REGEX.find(combined)?.groupValues?.getOrNull(1).orEmpty()
        val refId = REF_ID_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim()
        val senderOrMerchant = extractParty(title, bodyText, isCredit, appName)
        val category = suggestCategory(combined, isCredit, isRewardApp)
        val suggestedBucket = suggestBucket(combined, senderOrMerchant, isCredit, isRewardApp)
        val suggestedType = when {
            isRewardApp -> TransactionType.MICRO_EARNING
            isCredit -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val confidence = when {
            isRewardApp -> ConfidenceLevel.MEDIUM
            !refId.isNullOrBlank() && (hasCredit xor hasDebit) -> ConfidenceLevel.HIGH
            (group == SourceGroup.SBI_BANK || group == SourceGroup.OTHER_BANK) &&
                accountSuffix.isNotBlank() && (hasCredit xor hasDebit) -> ConfidenceLevel.HIGH
            hasCredit xor hasDebit -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }

        val signature = DuplicateDetector.buildSignature(
            amountPaise = amountPaise,
            isCredit = isCredit,
            timestamp = timestamp,
            referenceId = refId,
            senderOrMerchant = senderOrMerchant
        )

        return DetectedNotification(
            packageName = packageName,
            appName = appName,
            title = title.ifBlank { if (isCredit) "Received" else "Payment" },
            amountPaise = amountPaise,
            isCredit = isCredit,
            isReward = isRewardApp,
            senderOrMerchant = senderOrMerchant,
            accountSuffix = accountSuffix,
            referenceId = refId,
            suggestedCategory = category,
            suggestedType = suggestedType,
            suggestedBucket = suggestedBucket,
            confidence = confidence,
            timestamp = timestamp,
            signature = signature
        )
    }

    private fun extractParty(title: String, body: String, isCredit: Boolean, appName: String): String {
        val text = body.ifBlank { title }
        val patterns = if (isCredit) {
            listOf(
                Regex("""(?:from|by)\s+([A-Za-z0-9@._&\-\s]{2,36}?)(?:\s+(?:on|via|ref|upi|utr|credited|avbl|avl|bal)|[.,;\n]|$)""", RegexOption.IGNORE_CASE),
                Regex("""([A-Za-z0-9\s]{2,28}?)\s+(?:sent|paid)\s+you""", RegexOption.IGNORE_CASE)
            )
        } else {
            listOf(
                Regex("""(?:to|at|towards)\s+([A-Za-z0-9@._&\-\s]{2,36}?)(?:\s+(?:on|via|ref|upi|utr|from|avbl|avl|bal|using)|[.,;\n]|$)""", RegexOption.IGNORE_CASE),
                Regex("""trf\s+to\s+([A-Za-z0-9@._&\-\s]{2,36}?)(?:\s+ref|[.,;\n]|$)""", RegexOption.IGNORE_CASE),
                Regex("""(?:paid|sent)\s+([A-Za-z0-9\s]{2,28}?)\s+(?:₹|rs\.?|inr)""", RegexOption.IGNORE_CASE)
            )
        }
        for (p in patterns) {
            val match = p.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank() && !match.equals("your", ignoreCase = true) && !match.equals("a/c", ignoreCase = true)) {
                return match.replace(Regex("\\s+"), " ").take(40)
            }
        }
        return title.ifBlank { appName }.take(40)
    }

    private fun suggestCategory(text: String, isCredit: Boolean, isReward: Boolean): String {
        val lower = text.lowercase()
        if (isReward) return "Micro-Earnings"
        if (isCredit) {
            return when {
                lower.contains("mother") || lower.contains("mom") || lower.contains("amma") -> "From Mother"
                lower.contains("salary") || lower.contains("stipend") -> "Earnings"
                lower.contains("refund") -> "Refund"
                lower.contains("interest") -> "Bank Interest"
                else -> "General Income"
            }
        }
        return when {
            listOf("swiggy", "zomato", "cafe", "restaurant", "hotel", "bakery", "tea", "coffee", "food").any { lower.contains(it) } -> "Food & Dining"
            listOf("blinkit", "zepto", "bigbasket", "dmart", "supermarket", "grocery", "groceries", "milk").any { lower.contains(it) } -> "Groceries"
            listOf("uber", "ola", "rapido", "metro", "irctc", "bus", "petrol", "fuel", "train").any { lower.contains(it) } -> "Transport"
            listOf("airtel", "jio", "vi ", "bsnl", "recharge", "electricity", "bill", "broadband", "wifi").any { lower.contains(it) } -> "Recharge & Bills"
            listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "store", "mart").any { lower.contains(it) } -> "Shopping"
            listOf("pharmacy", "apollo", "medplus", "hospital", "clinic", "doctor", "medical").any { lower.contains(it) } -> "Health"
            listOf("book", "college", "tuition", "exam", "course", "fee", "stationery").any { lower.contains(it) } -> "Education"
            else -> "General Expense"
        }
    }

    private fun suggestBucket(
        text: String,
        party: String,
        isCredit: Boolean,
        isReward: Boolean
    ): FinancialBucket? {
        if (isReward) return null // Off-bank!
        if (!isCredit) return FinancialBucket.AVAILABLE_TO_SPEND
        val lower = "$text $party".lowercase()
        return if (lower.contains("mother") || lower.contains("mom") || lower.contains("amma")) {
            FinancialBucket.MOTHERS_SAVINGS
        } else {
            FinancialBucket.UNALLOCATED
        }
    }
}
