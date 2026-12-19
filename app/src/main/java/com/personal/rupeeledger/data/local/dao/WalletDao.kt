package com.personal.rupeeledger.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.personal.rupeeledger.data.local.entity.DigitalWalletEntity
import com.personal.rupeeledger.data.local.entity.GiftCardEntity
import com.personal.rupeeledger.data.local.entity.WalletTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WalletDao {
    // ---- Digital Wallets ----
    @Query("SELECT * FROM digital_wallets ORDER BY isActive DESC, currentBalancePaise DESC, name ASC")
    fun observeWallets(): Flow<List<DigitalWalletEntity>>

    @Query("SELECT * FROM digital_wallets ORDER BY name ASC")
    suspend fun getWallets(): List<DigitalWalletEntity>

    @Query("SELECT * FROM digital_wallets WHERE id = :id LIMIT 1")
    suspend fun getWalletById(id: Long): DigitalWalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWallet(entity: DigitalWalletEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllWallets(entities: List<DigitalWalletEntity>)

    @Update
    suspend fun updateWallet(entity: DigitalWalletEntity)

    @Delete
    suspend fun deleteWallet(entity: DigitalWalletEntity)

    @Query("DELETE FROM digital_wallets")
    suspend fun deleteAllWallets()

    // ---- Gift Cards & Vouchers ----
    @Query("SELECT * FROM gift_cards ORDER BY dateReceived DESC, id DESC")
    fun observeGiftCards(): Flow<List<GiftCardEntity>>

    @Query("SELECT * FROM gift_cards ORDER BY dateReceived DESC, id DESC")
    suspend fun getGiftCards(): List<GiftCardEntity>

    @Query("SELECT * FROM gift_cards WHERE id = :id LIMIT 1")
    suspend fun getGiftCardById(id: Long): GiftCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGiftCard(entity: GiftCardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllGiftCards(entities: List<GiftCardEntity>)

    @Update
    suspend fun updateGiftCard(entity: GiftCardEntity)

    @Delete
    suspend fun deleteGiftCard(entity: GiftCardEntity)

    @Query("DELETE FROM gift_cards")
    suspend fun deleteAllGiftCards()

    // ---- Wallet Transactions ----
    @Query("SELECT * FROM wallet_transactions ORDER BY timestamp DESC, id DESC")
    fun observeTransactions(): Flow<List<WalletTransactionEntity>>

    @Query("SELECT * FROM wallet_transactions ORDER BY timestamp DESC, id DESC")
    suspend fun getTransactions(): List<WalletTransactionEntity>

    @Query("SELECT * FROM wallet_transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): WalletTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(entity: WalletTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTransactions(entities: List<WalletTransactionEntity>)

    @Update
    suspend fun updateTransaction(entity: WalletTransactionEntity)

    @Query("DELETE FROM wallet_transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM wallet_transactions WHERE walletId = :walletId")
    suspend fun deleteTransactionsForWallet(walletId: Long)

    @Query("DELETE FROM wallet_transactions WHERE giftCardId = :giftCardId")
    suspend fun deleteTransactionsForGiftCard(giftCardId: Long)

    @Query("DELETE FROM wallet_transactions")
    suspend fun deleteAllTransactions()
}
