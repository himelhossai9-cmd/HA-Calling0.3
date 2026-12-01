package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HaCallingDao {
    @Query("SELECT * FROM sip_accounts ORDER BY isActive DESC, createdAt DESC")
    fun observeSipAccounts(): Flow<List<SipAccountEntity>>

    @Query("SELECT * FROM sip_accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveSipAccount(): SipAccountEntity?

    @Query("SELECT * FROM sip_accounts WHERE id = :id LIMIT 1")
    suspend fun getSipAccountById(id: Long): SipAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSipAccount(account: SipAccountEntity): Long

    @Update
    suspend fun updateSipAccount(account: SipAccountEntity)

    @Query("UPDATE sip_accounts SET isActive = 0")
    suspend fun deactivateAllAccounts()

    @Query("UPDATE sip_accounts SET isActive = 1 WHERE id = :id")
    suspend fun activateAccount(id: Long)

    @Transaction
    suspend fun setOnlyActiveAccount(id: Long) {
        deactivateAllAccounts()
        activateAccount(id)
    }

    @Query("DELETE FROM sip_accounts WHERE id = :id")
    suspend fun deleteSipAccount(id: Long)

    @Query("SELECT * FROM sip_call_history ORDER BY timestamp DESC LIMIT 200")
    fun observeSipCallHistory(): Flow<List<SipCallHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSipCallHistory(entry: SipCallHistoryEntity): Long

    @Query("DELETE FROM sip_call_history")
    suspend fun clearSipCallHistory()
}
