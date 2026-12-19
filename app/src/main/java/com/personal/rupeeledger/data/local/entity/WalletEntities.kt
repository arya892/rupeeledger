package com.personal.rupeeledger.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.personal.rupeeledger.domain.model.BalanceSourceStatus
import com.personal.rupeeledger.domain.model.DigitalWallet
import com.personal.rupeeledger.domain.model.GiftCard
import com.personal.rupeeledger.domain.model.GiftCardStatus
import com.personal.rupeeledger.domain.model.WalletTransaction
import com.personal.rupeeledger.domain.model.WalletTxType
import com.personal.rupeeledger.domain.model.WalletType
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "digital_wallets",
    indices = [Index(value = ["platform"]), Index(value = ["isActive"])]
)
data class DigitalWalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
) {
    fun toDomain() = DigitalWallet(
        id, name, platform, walletType, currentBalancePaise, rewardPointsCount,
        currency, dateAdded, lastUpdated, notes, isActive, balanceSourceStatus
    )

    companion object {
        fun fromDomain(m: DigitalWallet) = DigitalWalletEntity(
            m.id, m.name, m.platform, m.walletType, m.currentBalancePaise, m.rewardPointsCount,
            m.currency, m.dateAdded, m.lastUpdated, m.notes, m.isActive, m.balanceSourceStatus
        )
    }
}

@Serializable
@Entity(
    tableName = "gift_cards",
    indices = [Index(value = ["platform"]), Index(value = ["status"]), Index(value = ["expiryEpochDay"])]
)
data class GiftCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String,
    val voucherName: String,
    val originalValuePaise: Long,
    val remainingValuePaise: Long,
    val dateReceived: Long = System.currentTimeMillis(),
    val expiryEpochDay: Long? = null,
    val status: GiftCardStatus = GiftCardStatus.ACTIVE,
    val isVoucher: Boolean = false,
    val notes: String = "",
    val includedInWalletId: Long? = null
) {
    fun toDomain() = GiftCard(
        id, platform, voucherName, originalValuePaise, remainingValuePaise,
        dateReceived, expiryEpochDay, status, isVoucher, notes, includedInWalletId
    )

    companion object {
        fun fromDomain(m: GiftCard) = GiftCardEntity(
            m.id, m.platform, m.voucherName, m.originalValuePaise, m.remainingValuePaise,
            m.dateReceived, m.expiryEpochDay, m.status, m.isVoucher, m.notes, m.includedInWalletId
        )
    }
}

@Serializable
@Entity(
    tableName = "wallet_transactions",
    indices = [
        Index(value = ["walletId"]),
        Index(value = ["giftCardId"]),
        Index(value = ["timestamp"]),
        Index(value = ["platform"])
    ]
)
data class WalletTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val description: String,
    val amountPaise: Long,
    val platform: String,
    val walletId: Long? = null,
    val giftCardId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val type: WalletTxType,
    val remainingBalancePaise: Long = 0,
    val isInflow: Boolean = true,
    val linkedBankTxId: Long? = null,
    val notes: String = ""
) {
    fun toDomain() = WalletTransaction(
        id, description, amountPaise, platform, walletId, giftCardId,
        timestamp, type, remainingBalancePaise, isInflow, linkedBankTxId, notes
    )

    companion object {
        fun fromDomain(m: WalletTransaction) = WalletTransactionEntity(
            m.id, m.description, m.amountPaise, m.platform, m.walletId, m.giftCardId,
            m.timestamp, m.type, m.remainingBalancePaise, m.isInflow, m.linkedBankTxId, m.notes
        )
    }
}
