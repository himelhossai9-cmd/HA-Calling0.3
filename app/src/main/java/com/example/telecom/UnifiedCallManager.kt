package com.example.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.InCallActivity
import com.example.R
import com.example.data.local.HaCallingDatabase
import com.example.data.local.SipCallHistoryEntity
import com.example.data.system.CallLineType
import com.example.data.system.SystemTelecomRepository
import com.example.sip.SipCallSnapshot
import com.example.sip.SipCallState
import com.example.sip.SipEngine
import com.example.sip.SipEngineEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class UnifiedCallState {
    IDLE,
    INCOMING,
    DIALING,
    RINGING,
    ACTIVE,
    HOLDING,
    DISCONNECTED
}

data class UnifiedCallUiState(
    val isSipCall: Boolean = false,
    val lineType: CallLineType = CallLineType.SIM_1,
    val lineBadgeText: String = "SIM 1",
    val callerName: String = "",
    val callerNumber: String = "",
    val state: UnifiedCallState = UnifiedCallState.IDLE,
    val statusText: String = "",
    val connectedAtMillis: Long? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isOnHold: Boolean = false
)

class UnifiedCallManager private constructor(private val context: Context) {

    companion object {
        const val CHANNEL_INCOMING_CALLS = "ha_calling_incoming"
        const val CHANNEL_ONGOING_CALLS = "ha_calling_ongoing"
        const val NOTIFICATION_ID_INCOMING = 4010
        const val NOTIFICATION_ID_ONGOING = 4011
        const val ACTION_ANSWER_CALL = "com.example.action.ANSWER_CALL"
        const val ACTION_DECLINE_CALL = "com.example.action.DECLINE_CALL"
        const val ACTION_HANGUP_CALL = "com.example.action.HANGUP_CALL"

        @Volatile
        private var INSTANCE: UnifiedCallManager? = null

        fun getInstance(context: Context): UnifiedCallManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: UnifiedCallManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sipEngine = SipEngine.getInstance(context)
    private val telecomRepo = SystemTelecomRepository(context)
    private val dao = HaCallingDatabase.getInstance(context).haCallingDao()

    private val _callState = MutableStateFlow(UnifiedCallUiState())
    val callState: StateFlow<UnifiedCallUiState> = _callState.asStateFlow()

    private var activeTelecomCall: Call? = null
    private var inCallServiceRef: HaInCallService? = null

    init {
        ensureNotificationChannels()
        observeSipEngine()
    }

    fun attachInCallService(service: HaInCallService?) {
        inCallServiceRef = service
    }

    fun onTelecomCallUpdated(call: Call?, audioState: CallAudioState?) {
        activeTelecomCall = call
        if (call == null) {
            cancelIncomingNotification()
            if (!_callState.value.isSipCall) {
                _callState.value = UnifiedCallUiState()
            }
            return
        }

        val details = call.details
        val number = details?.handle?.schemeSpecificPart?.ifBlank { "Unknown" } ?: "Unknown"
        val callerDisplay = details?.callerDisplayName?.takeIf { it.isNotBlank() } ?: number
        val lineType = telecomRepo.resolveSimLabelForHandle(details?.accountHandle)
        val lineLabel = if (lineType == CallLineType.SIM_2) "SIM 2" else "SIM 1"

        val mappedState = when (call.state) {
            Call.STATE_RINGING -> UnifiedCallState.INCOMING
            Call.STATE_DIALING, Call.STATE_CONNECTING -> UnifiedCallState.DIALING
            Call.STATE_ACTIVE -> UnifiedCallState.ACTIVE
            Call.STATE_HOLDING -> UnifiedCallState.HOLDING
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> UnifiedCallState.DISCONNECTED
            else -> UnifiedCallState.DIALING
        }

        val statusLabel = when (mappedState) {
            UnifiedCallState.INCOMING -> "Incoming $lineLabel call"
            UnifiedCallState.DIALING -> "Dialing via $lineLabel..."
            UnifiedCallState.RINGING -> "Ringing..."
            UnifiedCallState.ACTIVE -> "Connected"
            UnifiedCallState.HOLDING -> "On Hold"
            UnifiedCallState.DISCONNECTED -> "Call Ended"
            UnifiedCallState.IDLE -> ""
        }

        val connectTime = if (mappedState == UnifiedCallState.ACTIVE) {
            details?.connectTimeMillis?.takeIf { it > 0L }
                ?: _callState.value.connectedAtMillis
                ?: System.currentTimeMillis()
        } else {
            _callState.value.connectedAtMillis
        }

        val isSpeaker = audioState?.route == CallAudioState.ROUTE_SPEAKER
        val isMuted = audioState?.isMuted ?: false

        _callState.value = UnifiedCallUiState(
            isSipCall = false,
            lineType = lineType,
            lineBadgeText = lineLabel,
            callerName = callerDisplay,
            callerNumber = number,
            state = mappedState,
            statusText = statusLabel,
            connectedAtMillis = connectTime,
            isMuted = isMuted,
            isSpeakerOn = isSpeaker,
            isOnHold = mappedState == UnifiedCallState.HOLDING
        )

        if (mappedState == UnifiedCallState.INCOMING) {
            postIncomingCallNotification(callerDisplay, number, lineLabel)
        } else {
            cancelIncomingNotification()
        }
    }

    fun startOutgoingSipCall(target: String, displayName: String? = null) {
        sipEngine.placeCall(target, displayName)
        startSipForegroundService()
        launchInCallActivity()
    }

    fun answer() {
        val current = _callState.value
        cancelIncomingNotification()
        if (current.isSipCall) {
            sipEngine.answerIncomingCall()
            startSipForegroundService()
        } else {
            activeTelecomCall?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
        }
    }

    fun declineOrHangup() {
        val current = _callState.value
        cancelIncomingNotification()
        if (current.isSipCall) {
            if (current.state == UnifiedCallState.INCOMING) {
                sipEngine.rejectIncomingCall()
            } else {
                sipEngine.hangupCall()
            }
            stopSipForegroundService()
        } else {
            val call = activeTelecomCall
            if (call != null) {
                if (call.state == Call.STATE_RINGING) {
                    call.reject(false, null)
                } else {
                    call.disconnect()
                }
            }
        }
    }

    fun toggleMute() {
        val current = _callState.value
        if (current.isSipCall) {
            sipEngine.toggleMute()
        } else {
            inCallServiceRef?.setMuted(!current.isMuted)
        }
    }

    fun toggleSpeaker() {
        val current = _callState.value
        if (current.isSipCall) {
            sipEngine.toggleSpeaker()
        } else {
            val nextRoute = if (current.isSpeakerOn) {
                CallAudioState.ROUTE_EARPIECE
            } else {
                CallAudioState.ROUTE_SPEAKER
            }
            inCallServiceRef?.setAudioRoute(nextRoute)
        }
    }

    fun toggleHold() {
        val current = _callState.value
        if (current.isSipCall) {
            sipEngine.toggleHold()
        } else {
            val call = activeTelecomCall ?: return
            if (call.state == Call.STATE_HOLDING) {
                call.unhold()
            } else {
                call.hold()
            }
        }
    }

    fun sendDtmf(digit: Char) {
        val current = _callState.value
        if (current.isSipCall) {
            sipEngine.sendDtmf(digit)
        } else {
            activeTelecomCall?.playDtmfTone(digit)
            activeTelecomCall?.stopDtmfTone()
        }
    }

    fun clearEndedState() {
        sipEngine.resetCallSnapshotIfEnded()
        if (_callState.value.state == UnifiedCallState.DISCONNECTED) {
            _callState.value = UnifiedCallUiState()
        }
    }

    fun launchInCallActivity() {
        val intent = Intent(context, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        context.startActivity(intent)
    }

    private fun observeSipEngine() {
        scope.launch {
            sipEngine.callSnapshot.collect { snap ->
                if (snap.state == SipCallState.IDLE) {
                    if (_callState.value.isSipCall) {
                        _callState.value = UnifiedCallUiState()
                        stopSipForegroundService()
                        cancelIncomingNotification()
                    }
                    return@collect
                }
                val mapped = mapSipSnapshot(snap)
                _callState.value = mapped

                when (snap.state) {
                    SipCallState.RINGING_INCOMING -> {
                        postIncomingCallNotification(
                            callerName = mapped.callerName,
                            callerNumber = mapped.callerNumber,
                            lineLabel = mapped.lineBadgeText
                        )
                    }
                    SipCallState.ENDED -> {
                        cancelIncomingNotification()
                        stopSipForegroundService()
                    }
                    else -> cancelIncomingNotification()
                }
            }
        }

        scope.launch {
            sipEngine.events.collect { event ->
                when (event) {
                    is SipEngineEvent.IncomingCall -> {
                        launchInCallActivity()
                    }
                    is SipEngineEvent.CallEnded -> {
                        val dir = when {
                            event.isIncoming && !event.wasConnected -> "MISSED"
                            event.isIncoming -> "INCOMING"
                            else -> "OUTGOING"
                        }
                        dao.insertSipCallHistory(
                            SipCallHistoryEntity(
                                remoteUri = event.remoteUri.removePrefix("sip:"),
                                remoteDisplayName = event.remoteDisplayName,
                                accountLabel = event.accountLabel,
                                direction = dir,
                                durationSeconds = event.durationSeconds
                            )
                        )
                    }
                }
            }
        }
    }

    private fun mapSipSnapshot(snap: SipCallSnapshot): UnifiedCallUiState {
        val state = when (snap.state) {
            SipCallState.IDLE -> UnifiedCallState.IDLE
            SipCallState.OUTGOING_DIALING -> UnifiedCallState.DIALING
            SipCallState.RINGING_OUTGOING -> UnifiedCallState.RINGING
            SipCallState.RINGING_INCOMING -> UnifiedCallState.INCOMING
            SipCallState.CONNECTED -> UnifiedCallState.ACTIVE
            SipCallState.ON_HOLD -> UnifiedCallState.HOLDING
            SipCallState.ENDED -> UnifiedCallState.DISCONNECTED
        }
        return UnifiedCallUiState(
            isSipCall = true,
            lineType = CallLineType.SIP,
            lineBadgeText = if (snap.accountLabel.isNotBlank()) "SIP • ${snap.accountLabel}" else "SIP Calling",
            callerName = snap.remoteDisplayName.ifBlank { snap.remoteUri },
            callerNumber = snap.remoteUri.removePrefix("sip:"),
            state = state,
            statusText = snap.statusDetail,
            connectedAtMillis = snap.connectedAtMillis,
            isMuted = snap.isMuted,
            isSpeakerOn = snap.isSpeakerOn,
            isOnHold = snap.isOnHold
        )
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val incoming = NotificationChannel(
            CHANNEL_INCOMING_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming SIM and SIP phone calls"
            setSound(
                ringtoneUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            enableVibration(true)
        }

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING_CALLS,
            "Active Calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Ongoing SIP call indicator"
        }

        nm.createNotificationChannel(incoming)
        nm.createNotificationChannel(ongoing)
    }

    private fun postIncomingCallNotification(
        callerName: String,
        callerNumber: String,
        lineLabel: String
    ) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val fullScreenIntent = Intent(context, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            101,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerPending = PendingIntent.getBroadcast(
            context,
            102,
            Intent(ACTION_ANSWER_CALL).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val declinePending = PendingIntent.getBroadcast(
            context,
            103,
            Intent(ACTION_DECLINE_CALL).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_INCOMING_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$callerName ($lineLabel)")
            .setContentText(callerNumber)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, "Decline", declinePending)
            .addAction(0, "Answer", answerPending)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID_INCOMING, notification) }
    }

    private fun cancelIncomingNotification() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID_INCOMING)
    }

    private fun startSipForegroundService() {
        val intent = Intent(context, SipForegroundCallService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopSipForegroundService() {
        runCatching {
            context.stopService(Intent(context, SipForegroundCallService::class.java))
        }
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = UnifiedCallManager.getInstance(context)
        when (intent.action) {
            UnifiedCallManager.ACTION_ANSWER_CALL -> {
                manager.answer()
                manager.launchInCallActivity()
            }
            UnifiedCallManager.ACTION_DECLINE_CALL,
            UnifiedCallManager.ACTION_HANGUP_CALL -> {
                manager.declineOrHangup()
            }
        }
    }
}
