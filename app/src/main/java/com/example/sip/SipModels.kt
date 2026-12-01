package com.example.sip

enum class SipTransport {
    UDP,
    TCP
}

enum class SipRegistrationState {
    UNREGISTERED,
    REGISTERING,
    REGISTERED,
    FAILED
}

data class SipRegistrationStatus(
    val accountId: Long? = null,
    val accountLabel: String = "",
    val sipUri: String = "",
    val transport: SipTransport = SipTransport.UDP,
    val state: SipRegistrationState = SipRegistrationState.UNREGISTERED,
    val statusCode: Int? = null,
    val message: String = "Not logged in"
)

enum class SipCallState {
    IDLE,
    OUTGOING_DIALING,
    RINGING_OUTGOING,
    RINGING_INCOMING,
    CONNECTED,
    ON_HOLD,
    ENDED
}

data class SipCallSnapshot(
    val callId: String = "",
    val remoteUri: String = "",
    val remoteDisplayName: String = "",
    val accountLabel: String = "",
    val isIncoming: Boolean = false,
    val state: SipCallState = SipCallState.IDLE,
    val connectedAtMillis: Long? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isOnHold: Boolean = false,
    val statusDetail: String = ""
)
