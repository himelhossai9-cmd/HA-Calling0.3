package com.example.data.system

import android.telecom.PhoneAccountHandle

enum class CallLineType {
    SIM_1,
    SIM_2,
    SIP
}

data class SimSlotInfo(
    val slotNumber: Int, // 1 or 2
    val label: String,   // "SIM 1" or "SIM 2"
    val carrierName: String,
    val phoneNumber: String,
    val phoneAccountHandle: PhoneAccountHandle?,
    val isAvailable: Boolean
)

data class DeviceContact(
    val id: Long,
    val name: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val isStarred: Boolean = false
)

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED
}

data class CallHistoryItem(
    val id: String,
    val displayName: String,
    val numberOrUri: String,
    val direction: CallDirection,
    val lineType: CallLineType,
    val lineLabel: String,
    val timestampMillis: Long,
    val durationSeconds: Long
)
