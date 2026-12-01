package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sip_accounts")
data class SipAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val username: String,
    val authId: String = "",
    val encryptedPassword: String,
    val domain: String,
    val port: Int = 5060,
    val transport: String = "UDP",
    val isActive: Boolean = true,
    val autoRegister: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sip_call_history")
data class SipCallHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val remoteUri: String,
    val remoteDisplayName: String,
    val accountLabel: String,
    val direction: String, // INCOMING, OUTGOING, MISSED
    val durationSeconds: Long = 0,
    val timestamp: Long = System.currentTimeMillis()
)
