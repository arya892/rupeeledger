package com.personal.rupeeledger.domain.model

enum class WalletType(val displayName: String, val isMonetaryEligible: Boolean) {
    CASH_WALLET("Cash Wallet", true),
    STORE_CREDIT("Store Credit", true),
    GIFT_BALANCE("Gift Balance", true),
    PROMOTIONAL_CREDIT("Promotional Credit", true),
    REWARD_POINTS("Reward Points (unknown ₹ value)", false),
    PENDING_REWARD("Pending Reward", false)
}

enum class BalanceSourceStatus(val displayName: String) {
    MANUAL("Manually entered"),
    AUTO_SYNCED("Automatically synchronised"),
    UNVERIFIED("Unverified")
}

enum class GiftCardStatus(val displayName: String) {
    ACTIVE("Active"),
    PARTIALLY_REDEEMED("Partially redeemed"),
    FULLY_REDEEMED("Fully redeemed"),
    EXPIRED("Expired")
}

enum class WalletTxType(val displayName: String) {
    BALANCE_ADDED("Balance added"),
    GIFT_CARD_RECEIVED("Gift card received"),
    VOUCHER_RECEIVED("Voucher received"),
    AMOUNT_REDEEMED("Amount redeemed"),
    PARTIAL_REDEMPTION("Partial redemption"),
    BALANCE_ADJUSTMENT("Balance adjustment"),
    EXPIRY("Expiry"),
    TRANSFER_TO_BANK("Transfer to bank")
}

enum class WalletAnalyticsRange(val displayName: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    ALL("All Time")
}

enum class ExpiryFilter(val displayName: String) {
    ALL("All"),
    EXPIRING_SOON("Expiring Soon"),
    ACTIVE("Active"),
    PARTIALLY_REDEEMED("Partially Redeemed"),
    EXPIRED("Expired"),
    FULLY_REDEEMED("Fully Redeemed")
}

val DEFAULT_WALLET_PLATFORMS = listOf(
    "Amazon",
    "Amazon Pay",
    "Zomato",
    "Myntra",
    "Flipkart",
    "BookMyShow"
)

data class DigitalWallet(
    val id: Long = 0,
    val name: String,
    val platform: String,
    val walletType: WalletType = WalletType.CASH_WALLET,
    val currentBalancePaise: Long = 0,
    val rewardPointsCount: Long = 0,
    val currency: String = "INR",
    val dateAdded: Long = System.currentTimeMillis(),
    val lastUpdated: Long = System.currentTimeMillis(),
    val notes: String = "",
    val isActive: Boolean = true,
    val balanceSourceStatus: BalanceSourceStatus = BalanceSourceStatus.MANUAL
)

data class GiftCard(
    val id: Long = 0,
    val platform: String,
    val voucherName: String,
    val originalValuePaise: Long,
    val remainingValuePaise: Long,
    val dateReceived: Long = System.currentTimeMillis(),
    val expiryEpochDay: Long? = null,
    val status: GiftCardStatus = GiftCardStatus.ACTIVE,
    val isVoucher: Boolean = false,
    val notes: String = "",
    /** If set, links to a wallet whose balance already includes this gift card (prevents double counting). */
    val includedInWalletId: Long? = null
)

data class WalletTransaction(
    val id: Long = 0,
    val description: String,
    val amountPaise: Long,
    val platform: String,
    val walletId: Long? = null,
    val giftCardId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val type: WalletTxType,
    val remainingBalancePaise: Long = 0,
    /** Positive increases wallet/voucher value; negative reduces it. */
    val isInflow: Boolean = true,
    val linkedBankTxId: Long? = null,
    val notes: String = ""
)

data class DonutSegment(
    val id: String,
    val label: String,
    val platform: String,
    val valuePaise: Long,
    val percentage: Float,
    val isGiftCardAggregate: Boolean = false,
    val walletId: Long? = null
)

data class WalletAnalyticsPoint(
    val label: String,
    val valuePaise: Long
)

data class WalletSnapshot(
    val totalEligibleValuePaise: Long,
    val totalCashWalletValuePaise: Long,
    val totalEligibleGiftCardValuePaise: Long,
    val activeWalletCount: Int,
    val activeGiftCardCount: Int,
    val expiringSoonCount: Int,
    val expiredGiftCardCount: Int,
    val fullyRedeemedCount: Int,
    val totalAddedPaise: Long,
    val totalRedeemedPaise: Long,
    val totalUnknownPointsCount: Long,
    val donutSegments: List<DonutSegment>,
    val expiringSoonCards: List<GiftCard>
)
