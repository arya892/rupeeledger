package com.personal.rupeeledger.data.local

import androidx.room.TypeConverter
import com.personal.rupeeledger.domain.model.AllocationRuleSplit
import com.personal.rupeeledger.domain.model.AllocationSplit
import com.personal.rupeeledger.domain.model.BalanceSourceStatus
import com.personal.rupeeledger.domain.model.ConfidenceLevel
import com.personal.rupeeledger.domain.model.DetectionMethod
import com.personal.rupeeledger.domain.model.FinancialBucket
import com.personal.rupeeledger.domain.model.GiftCardStatus
import com.personal.rupeeledger.domain.model.MicroEarningKind
import com.personal.rupeeledger.domain.model.MicroEarningStatus
import com.personal.rupeeledger.domain.model.TransactionType
import com.personal.rupeeledger.domain.model.WalletTxType
import com.personal.rupeeledger.domain.model.WalletType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter fun fromBucket(v: FinancialBucket?): String? = v?.name
    @TypeConverter fun toBucket(v: String?): FinancialBucket? = v?.let { FinancialBucket.valueOf(it) }

    @TypeConverter fun fromTxType(v: TransactionType): String = v.name
    @TypeConverter fun toTxType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun fromDetectionMethod(v: DetectionMethod): String = v.name
    @TypeConverter fun toDetectionMethod(v: String): DetectionMethod = DetectionMethod.valueOf(v)

    @TypeConverter fun fromMicroStatus(v: MicroEarningStatus): String = v.name
    @TypeConverter fun toMicroStatus(v: String): MicroEarningStatus = MicroEarningStatus.valueOf(v)

    @TypeConverter fun fromMicroKind(v: MicroEarningKind): String = v.name
    @TypeConverter fun toMicroKind(v: String): MicroEarningKind = MicroEarningKind.valueOf(v)

    @TypeConverter fun fromConfidence(v: ConfidenceLevel): String = v.name
    @TypeConverter fun toConfidence(v: String): ConfidenceLevel = ConfidenceLevel.valueOf(v)

    @TypeConverter fun fromWalletType(v: WalletType): String = v.name
    @TypeConverter fun toWalletType(v: String): WalletType = WalletType.valueOf(v)

    @TypeConverter fun fromBalanceSourceStatus(v: BalanceSourceStatus): String = v.name
    @TypeConverter fun toBalanceSourceStatus(v: String): BalanceSourceStatus = BalanceSourceStatus.valueOf(v)

    @TypeConverter fun fromGiftCardStatus(v: GiftCardStatus): String = v.name
    @TypeConverter fun toGiftCardStatus(v: String): GiftCardStatus = GiftCardStatus.valueOf(v)

    @TypeConverter fun fromWalletTxType(v: WalletTxType): String = v.name
    @TypeConverter fun toWalletTxType(v: String): WalletTxType = WalletTxType.valueOf(v)

    @TypeConverter fun fromSplits(v: List<AllocationSplit>): String = json.encodeToString(v)
    @TypeConverter fun toSplits(v: String): List<AllocationSplit> =
        if (v.isBlank()) emptyList() else runCatching { json.decodeFromString<List<AllocationSplit>>(v) }.getOrDefault(emptyList())

    @TypeConverter fun fromRuleSplits(v: List<AllocationRuleSplit>): String = json.encodeToString(v)
    @TypeConverter fun toRuleSplits(v: String): List<AllocationRuleSplit> =
        if (v.isBlank()) emptyList() else runCatching { json.decodeFromString<List<AllocationRuleSplit>>(v) }.getOrDefault(emptyList())
}
