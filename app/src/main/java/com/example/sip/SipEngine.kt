package com.example.sip

import android.content.Context
import com.example.data.local.SipAccountEntity
import com.example.data.security.PasswordCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

sealed interface SipEngineEvent {
    data class IncomingCall(val snapshot: SipCallSnapshot) : SipEngineEvent
    data class CallEnded(
        val remoteUri: String,
        val remoteDisplayName: String,
        val accountLabel: String,
        val isIncoming: Boolean,
        val wasConnected: Boolean,
        val durationSeconds: Long
    ) : SipEngineEvent
}

class SipEngine private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var INSTANCE: SipEngine? = null

        fun getInstance(context: Context): SipEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SipEngine(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rtpEngine = RtpAudioEngine(context)
    private val cseqCounter = AtomicInteger(1)

    private val _registrationStatus = MutableStateFlow(SipRegistrationStatus())
    val registrationStatus: StateFlow<SipRegistrationStatus> = _registrationStatus.asStateFlow()

    private val _callSnapshot = MutableStateFlow(SipCallSnapshot())
    val callSnapshot: StateFlow<SipCallSnapshot> = _callSnapshot.asStateFlow()

    private val _events = MutableSharedFlow<SipEngineEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<SipEngineEvent> = _events.asSharedFlow()

    private var activeAccount: SipAccountEntity? = null
    private var activePassword: String = ""
    private var serverAddress: InetAddress? = null
    private var serverPort: Int = 5060
    private var transport: SipTransport = SipTransport.UDP
    private var localIp: String = "0.0.0.0"
    private var localPort: Int = 0

    private var udpSocket: DatagramSocket? = null
    private var tcpSocket: Socket? = null
    private var tcpOut: OutputStream? = null
    private var listenerJob: Job? = null
    private var keepAliveJob: Job? = null

    private var registerCallId: String = ""
    private var registerFromTag: String = ""
    private var registerAuthRetrySent = false

    // Active Call Session state
    private var activeCallId: String = ""
    private var activeFromHeader: String = ""
    private var activeToHeader: String = ""
    private var activeTargetUri: String = ""
    private var activeInviteCseq: Int = 1
    private var activeInviteBranch: String = ""
    private var activeInviteFromTag: String = ""
    private var activeInviteAuthRetried = false
    private var pendingIncomingInvite: SipMessage? = null
    private var activeRemoteRtpIp: String = ""
    private var activeRemoteRtpPort: Int = 0
    private var activePayloadType: Int = 0

    fun registerAccount(account: SipAccountEntity) {
        scope.launch {
            disconnectInternal(sendUnregister = false)
            activeAccount = account
            activePassword = PasswordCrypto.decrypt(account.encryptedPassword)
            transport = runCatching { SipTransport.valueOf(account.transport.uppercase()) }
                .getOrDefault(SipTransport.UDP)
            serverPort = account.port.coerceIn(1, 65535)

            _registrationStatus.value = SipRegistrationStatus(
                accountId = account.id,
                accountLabel = account.displayName.ifBlank { account.username },
                sipUri = "${account.username}@${account.domain}",
                transport = transport,
                state = SipRegistrationState.REGISTERING,
                message = "Connecting to ${account.domain}:$serverPort..."
            )

            try {
                val resolved = InetAddress.getByName(account.domain)
                serverAddress = resolved
                localIp = resolveLocalIpForRemote(resolved, serverPort)
                openTransportSocket(resolved, serverPort)

                registerCallId = SipProtocol.newCallId(localIp)
                registerFromTag = SipProtocol.newTag()
                registerAuthRetrySent = false

                startSocketListener()
                sendRegister(expires = 300)
                startKeepAliveLoop()
            } catch (t: Throwable) {
                _registrationStatus.value = _registrationStatus.value.copy(
                    state = SipRegistrationState.FAILED,
                    message = t.localizedMessage ?: "Connection failed"
                )
            }
        }
    }

    fun unregister() {
        scope.launch {
            disconnectInternal(sendUnregister = true)
            activeAccount = null
            activePassword = ""
            _registrationStatus.value = SipRegistrationStatus(
                state = SipRegistrationState.UNREGISTERED,
                message = "Disconnected"
            )
        }
    }

    fun placeCall(targetInput: String, displayLabel: String? = null) {
        scope.launch {
            val account = activeAccount
            if (account == null || serverAddress == null || (udpSocket == null && tcpSocket == null)) {
                _callSnapshot.value = SipCallSnapshot(
                    remoteUri = targetInput,
                    remoteDisplayName = displayLabel ?: targetInput,
                    state = SipCallState.ENDED,
                    statusDetail = "Please login & register a SIP account first"
                )
                return@launch
            }

            val rtpPort = rtpEngine.allocatePort()
            val targetUri = SipProtocol.formatTargetSipUri(targetInput, account.domain)
            val callId = SipProtocol.newCallId(localIp)
            val fromTag = SipProtocol.newTag()
            val branch = SipProtocol.newBranch()
            val cseq = cseqCounter.incrementAndGet()
            val fromName = account.displayName.ifBlank { account.username }

            activeCallId = callId
            activeTargetUri = targetUri
            activeInviteCseq = cseq
            activeInviteBranch = branch
            activeInviteFromTag = fromTag
            activeInviteAuthRetried = false
            activeFromHeader = "\"$fromName\" <sip:${account.username}@${account.domain}>;tag=$fromTag"
            activeToHeader = "<$targetUri>"
            pendingIncomingInvite = null

            _callSnapshot.value = SipCallSnapshot(
                callId = callId,
                remoteUri = targetUri,
                remoteDisplayName = displayLabel?.ifBlank { targetInput } ?: targetInput,
                accountLabel = "${account.username}@${account.domain}",
                isIncoming = false,
                state = SipCallState.OUTGOING_DIALING,
                statusDetail = "Dialing via SIP..."
            )

            val sdp = SipProtocol.buildSdp(localIp = localIp, rtpPort = rtpPort)
            val invite = SipProtocol.buildInviteRequest(
                username = account.username,
                displayName = account.displayName,
                domain = account.domain,
                targetUri = targetUri,
                localIp = localIp,
                localPort = localPort,
                transport = transport,
                callId = callId,
                cseq = cseq,
                fromTag = fromTag,
                branch = branch,
                sdpBody = sdp
            )
            sendRawSip(invite)
        }
    }

    fun answerIncomingCall() {
        scope.launch {
            val invite = pendingIncomingInvite ?: return@launch
            val account = activeAccount ?: return@launch
            val rtpPort = rtpEngine.allocatePort()
            val remoteMedia = SipProtocol.parseSdpMedia(invite.body)
            val sdpAnswer = SipProtocol.buildSdp(localIp = localIp, rtpPort = rtpPort)
            val toTag = SipProtocol.newTag()

            val okResponse = SipProtocol.buildResponse(
                request = invite,
                statusCode = 200,
                reasonPhrase = "OK",
                localIp = localIp,
                localPort = localPort,
                username = account.username,
                transport = transport,
                toTag = toTag,
                sdpBody = sdpAnswer
            )
            sendRawSip(okResponse)

            // Flip From/To for any subsequent BYE we send
            val rawTo = invite.header("to").orEmpty()
            val toWithTag = if (rawTo.contains("tag=", ignoreCase = true)) rawTo else "$rawTo;tag=$toTag"
            activeFromHeader = toWithTag
            activeToHeader = invite.header("from").orEmpty()
            activeTargetUri = SipProtocol.extractUriAddress(invite.header("contact"))
                .ifBlank { SipProtocol.extractUriAddress(invite.header("from")) }
            pendingIncomingInvite = null

            if (remoteMedia != null) {
                activeRemoteRtpIp = remoteMedia.remoteIp
                activeRemoteRtpPort = remoteMedia.remotePort
                activePayloadType = remoteMedia.payloadType
                rtpEngine.startAudio(remoteMedia.remoteIp, remoteMedia.remotePort, remoteMedia.payloadType)
            }

            _callSnapshot.value = _callSnapshot.value.copy(
                state = SipCallState.CONNECTED,
                connectedAtMillis = System.currentTimeMillis(),
                statusDetail = "Connected"
            )
        }
    }

    fun rejectIncomingCall() {
        scope.launch {
            val invite = pendingIncomingInvite
            val account = activeAccount
            if (invite != null && account != null) {
                val decline = SipProtocol.buildResponse(
                    request = invite,
                    statusCode = 603,
                    reasonPhrase = "Decline",
                    localIp = localIp,
                    localPort = localPort,
                    username = account.username,
                    transport = transport,
                    toTag = SipProtocol.newTag()
                )
                sendRawSip(decline)
            }
            finishCallSession(statusDetail = "Declined")
        }
    }

    fun hangupCall() {
        scope.launch {
            val current = _callSnapshot.value
            if (current.state == SipCallState.RINGING_INCOMING && pendingIncomingInvite != null) {
                rejectIncomingCall()
                return@launch
            }
            when (current.state) {
                SipCallState.OUTGOING_DIALING, SipCallState.RINGING_OUTGOING -> {
                    val cancel = SipProtocol.buildInDialogRequest(
                        method = "CANCEL",
                        targetUri = activeTargetUri,
                        fromHeader = activeFromHeader,
                        toHeader = activeToHeader,
                        callId = activeCallId,
                        cseq = activeInviteCseq,
                        localIp = localIp,
                        localPort = localPort,
                        transport = transport,
                        branch = activeInviteBranch
                    )
                    sendRawSip(cancel)
                }
                SipCallState.CONNECTED, SipCallState.ON_HOLD -> {
                    val bye = SipProtocol.buildInDialogRequest(
                        method = "BYE",
                        targetUri = activeTargetUri,
                        fromHeader = activeFromHeader,
                        toHeader = activeToHeader,
                        callId = activeCallId,
                        cseq = cseqCounter.incrementAndGet(),
                        localIp = localIp,
                        localPort = localPort,
                        transport = transport,
                        branch = SipProtocol.newBranch()
                    )
                    sendRawSip(bye)
                }
                else -> Unit
            }
            finishCallSession(statusDetail = "Call ended")
        }
    }

    fun toggleMute() {
        val next = !_callSnapshot.value.isMuted
        rtpEngine.isMuted = next
        _callSnapshot.value = _callSnapshot.value.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val next = !_callSnapshot.value.isSpeakerOn
        rtpEngine.setSpeakerphone(next)
        _callSnapshot.value = _callSnapshot.value.copy(isSpeakerOn = next)
    }

    fun toggleHold() {
        val next = !_callSnapshot.value.isOnHold
        rtpEngine.isOnHold = next
        val nextState = if (next) SipCallState.ON_HOLD else SipCallState.CONNECTED
        _callSnapshot.value = _callSnapshot.value.copy(
            isOnHold = next,
            state = nextState,
            statusDetail = if (next) "On Hold" else "Connected"
        )
        scope.launch {
            if (activeRemoteRtpPort > 0 && activeCallId.isNotEmpty()) {
                val sdp = SipProtocol.buildSdp(
                    localIp = localIp,
                    rtpPort = rtpEngine.localRtpPort,
                    sendOnly = next
                )
                val reInvite = SipProtocol.buildInDialogRequest(
                    method = "INVITE",
                    targetUri = activeTargetUri,
                    fromHeader = activeFromHeader,
                    toHeader = activeToHeader,
                    callId = activeCallId,
                    cseq = cseqCounter.incrementAndGet(),
                    localIp = localIp,
                    localPort = localPort,
                    transport = transport,
                    branch = SipProtocol.newBranch(),
                    body = sdp,
                    contentType = "application/sdp"
                )
                sendRawSip(reInvite)
            }
        }
    }

    fun sendDtmf(digit: Char) {
        rtpEngine.sendDtmfDigit(digit)
        scope.launch {
            if (activeCallId.isNotEmpty() && _callSnapshot.value.state == SipCallState.CONNECTED) {
                val info = SipProtocol.buildInDialogRequest(
                    method = "INFO",
                    targetUri = activeTargetUri,
                    fromHeader = activeFromHeader,
                    toHeader = activeToHeader,
                    callId = activeCallId,
                    cseq = cseqCounter.incrementAndGet(),
                    localIp = localIp,
                    localPort = localPort,
                    transport = transport,
                    branch = SipProtocol.newBranch(),
                    body = "Signal=$digit\r\nDuration=160\r\n",
                    contentType = "application/dtmf-relay"
                )
                sendRawSip(info)
            }
        }
    }

    fun resetCallSnapshotIfEnded() {
        if (_callSnapshot.value.state == SipCallState.ENDED) {
            _callSnapshot.value = SipCallSnapshot()
        }
    }

    private fun finishCallSession(statusDetail: String) {
        val current = _callSnapshot.value
        rtpEngine.stopAudio(closeSocket = true)
        pendingIncomingInvite = null
        val connectedAt = current.connectedAtMillis
        val durationSec = if (connectedAt != null) {
            ((System.currentTimeMillis() - connectedAt) / 1000L).coerceAtLeast(0L)
        } else 0L

        if (current.callId.isNotEmpty() && current.state != SipCallState.ENDED && current.state != SipCallState.IDLE) {
            _events.tryEmit(
                SipEngineEvent.CallEnded(
                    remoteUri = current.remoteUri,
                    remoteDisplayName = current.remoteDisplayName,
                    accountLabel = current.accountLabel,
                    isIncoming = current.isIncoming,
                    wasConnected = connectedAt != null,
                    durationSeconds = durationSec
                )
            )
        }
        _callSnapshot.value = current.copy(
            state = SipCallState.ENDED,
            statusDetail = statusDetail
        )
        activeCallId = ""
    }

    private fun openTransportSocket(remote: InetAddress, port: Int) {
        if (transport == SipTransport.UDP) {
            val socket = DatagramSocket(0).apply {
                soTimeout = 1000
            }
            udpSocket = socket
            localPort = socket.localPort
        } else {
            val socket = Socket()
            socket.connect(InetSocketAddress(remote, port), 5000)
            socket.soTimeout = 1000
            tcpSocket = socket
            tcpOut = socket.getOutputStream()
            localPort = socket.localPort
        }
    }

    private fun startSocketListener() {
        listenerJob?.cancel()
        listenerJob = scope.launch {
            if (transport == SipTransport.UDP) {
                val buf = ByteArray(8192)
                while (isActive) {
                    val sock = udpSocket ?: break
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        if (text.trim().isNotEmpty()) {
                            handleIncomingPacket(text)
                        }
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Throwable) {
                        break
                    }
                }
            } else {
                val sock = tcpSocket ?: return@launch
                val input = BufferedInputStream(sock.getInputStream())
                val buf = ByteArray(8192)
                val acc = StringBuilder()
                while (isActive && !sock.isClosed) {
                    try {
                        val read = input.read(buf)
                        if (read <= 0) break
                        acc.append(String(buf, 0, read, Charsets.UTF_8))
                        val content = acc.toString()
                        if (content.contains("\r\n\r\n") || content.contains("\n\n")) {
                            acc.clear()
                            handleIncomingPacket(content)
                        }
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Throwable) {
                        break
                    }
                }
            }
        }
    }

    private fun startKeepAliveLoop() {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            var elapsed = 0
            while (isActive) {
                delay(20_000)
                elapsed += 20
                if (activeAccount == null) break
                if (elapsed >= 240) {
                    elapsed = 0
                    registerAuthRetrySent = false
                    sendRegister(expires = 300)
                } else {
                    // CRLF NAT keepalive
                    sendRawSip("\r\n\r\n")
                }
            }
        }
    }

    private fun sendRegister(
        expires: Int,
        authHeaderName: String? = null,
        authHeaderValue: String? = null
    ) {
        val account = activeAccount ?: return
        val msg = SipProtocol.buildRegisterRequest(
            username = account.username,
            displayName = account.displayName,
            domain = account.domain,
            port = serverPort,
            localIp = localIp,
            localPort = localPort,
            transport = transport,
            callId = registerCallId,
            cseq = cseqCounter.incrementAndGet(),
            fromTag = registerFromTag,
            branch = SipProtocol.newBranch(),
            expires = expires,
            authHeaderName = authHeaderName,
            authHeaderValue = authHeaderValue
        )
        sendRawSip(msg)
    }

    private fun handleIncomingPacket(raw: String) {
        val msg = SipProtocol.parseMessage(raw) ?: return
        if (msg.isResponse) {
            handleSipResponse(msg)
        } else {
            handleSipRequest(msg)
        }
    }

    private fun handleSipResponse(msg: SipMessage) {
        val code = msg.statusCode ?: return
        val method = msg.method
        val callId = msg.header("call-id").orEmpty()

        if (method == "REGISTER" && callId == registerCallId) {
            when (code) {
                200 -> {
                    _registrationStatus.value = _registrationStatus.value.copy(
                        state = SipRegistrationState.REGISTERED,
                        statusCode = 200,
                        message = "Registered"
                    )
                }
                401, 407 -> {
                    if (registerAuthRetrySent) {
                        _registrationStatus.value = _registrationStatus.value.copy(
                            state = SipRegistrationState.FAILED,
                            statusCode = code,
                            message = "Authentication failed ($code)"
                        )
                        return
                    }
                    registerAuthRetrySent = true
                    val isProxy = code == 407
                    val headerRaw = msg.header(if (isProxy) "proxy-authenticate" else "www-authenticate")
                    val challenge = headerRaw?.let { SipProtocol.parseDigestChallenge(it) }
                    val account = activeAccount ?: return
                    if (challenge == null) {
                        _registrationStatus.value = _registrationStatus.value.copy(
                            state = SipRegistrationState.FAILED,
                            statusCode = code,
                            message = "Unsupported auth challenge ($code)"
                        )
                        return
                    }
                    val authUser = account.authId.ifBlank { account.username }
                    val requestUri = if (serverPort == 5060) "sip:${account.domain}" else "sip:${account.domain}:$serverPort"
                    val authVal = SipProtocol.buildDigestAuthorization(
                        username = authUser,
                        password = activePassword,
                        method = "REGISTER",
                        uri = requestUri,
                        challenge = challenge
                    )
                    sendRegister(
                        expires = 300,
                        authHeaderName = if (isProxy) "Proxy-Authorization" else "Authorization",
                        authHeaderValue = authVal
                    )
                }
                else -> if (code >= 400) {
                    _registrationStatus.value = _registrationStatus.value.copy(
                        state = SipRegistrationState.FAILED,
                        statusCode = code,
                        message = "SIP $code ${msg.reasonPhrase}"
                    )
                }
            }
            return
        }

        if (callId != activeCallId || activeCallId.isEmpty()) return

        when (method) {
            "INVITE" -> when (code) {
                100 -> _callSnapshot.value = _callSnapshot.value.copy(
                    state = SipCallState.OUTGOING_DIALING,
                    statusDetail = "Trying..."
                )
                180, 183 -> _callSnapshot.value = _callSnapshot.value.copy(
                    state = SipCallState.RINGING_OUTGOING,
                    statusDetail = "Ringing..."
                )
                200 -> {
                    activeToHeader = msg.header("to") ?: activeToHeader
                    val remoteContact = SipProtocol.extractUriAddress(msg.header("contact"))
                    if (remoteContact.isNotBlank()) activeTargetUri = remoteContact

                    val ack = SipProtocol.buildAckRequest(
                        targetUri = activeTargetUri,
                        fromHeader = activeFromHeader,
                        toHeader = activeToHeader,
                        callId = activeCallId,
                        cseq = activeInviteCseq,
                        localIp = localIp,
                        localPort = localPort,
                        transport = transport,
                        branch = SipProtocol.newBranch()
                    )
                    sendRawSip(ack)

                    val media = SipProtocol.parseSdpMedia(msg.body)
                    if (media != null) {
                        activeRemoteRtpIp = media.remoteIp
                        activeRemoteRtpPort = media.remotePort
                        activePayloadType = media.payloadType
                        rtpEngine.startAudio(media.remoteIp, media.remotePort, media.payloadType)
                    }

                    _callSnapshot.value = _callSnapshot.value.copy(
                        state = SipCallState.CONNECTED,
                        connectedAtMillis = _callSnapshot.value.connectedAtMillis ?: System.currentTimeMillis(),
                        statusDetail = "Connected"
                    )
                }
                401, 407 -> {
                    val ack = SipProtocol.buildAckRequest(
                        targetUri = activeTargetUri,
                        fromHeader = activeFromHeader,
                        toHeader = msg.header("to") ?: activeToHeader,
                        callId = activeCallId,
                        cseq = activeInviteCseq,
                        localIp = localIp,
                        localPort = localPort,
                        transport = transport,
                        branch = activeInviteBranch
                    )
                    sendRawSip(ack)

                    if (activeInviteAuthRetried) {
                        finishCallSession("SIP Auth failed ($code)")
                        return
                    }
                    activeInviteAuthRetried = true

                    val account = activeAccount ?: return
                    val isProxy = code == 407
                    val challenge = msg.header(if (isProxy) "proxy-authenticate" else "www-authenticate")
                        ?.let { SipProtocol.parseDigestChallenge(it) }
                    if (challenge == null) {
                        finishCallSession("SIP Error $code")
                        return
                    }
                    val authUser = account.authId.ifBlank { account.username }
                    val authVal = SipProtocol.buildDigestAuthorization(
                        username = authUser,
                        password = activePassword,
                        method = "INVITE",
                        uri = activeTargetUri,
                        challenge = challenge
                    )
                    activeInviteCseq = cseqCounter.incrementAndGet()
                    activeInviteBranch = SipProtocol.newBranch()
                    val sdp = SipProtocol.buildSdp(localIp = localIp, rtpPort = rtpEngine.localRtpPort)
                    val authInvite = SipProtocol.buildInviteRequest(
                        username = account.username,
                        displayName = account.displayName,
                        domain = account.domain,
                        targetUri = activeTargetUri,
                        localIp = localIp,
                        localPort = localPort,
                        transport = transport,
                        callId = activeCallId,
                        cseq = activeInviteCseq,
                        fromTag = activeInviteFromTag,
                        branch = activeInviteBranch,
                        sdpBody = sdp,
                        authHeaderName = if (isProxy) "Proxy-Authorization" else "Authorization",
                        authHeaderValue = authVal
                    )
                    sendRawSip(authInvite)
                }
                else -> if (code >= 400) {
                    val ack = SipProtocol.buildAckRequest(
                        targetUri = activeTargetUri,
                        fromHeader = activeFromHeader,
                        toHeader = msg.header("to") ?: activeToHeader,
                        callId = activeCallId,
                        cseq = activeInviteCseq,
                        localIp = localIp,
                        localPort = localPort,
                        transport = transport,
                        branch = activeInviteBranch
                    )
                    sendRawSip(ack)
                    finishCallSession("SIP $code ${msg.reasonPhrase}")
                }
            }
        }
    }

    private fun handleSipRequest(msg: SipMessage) {
        val account = activeAccount ?: return
        val callId = msg.header("call-id").orEmpty()
        when (msg.method) {
            "INVITE" -> {
                if (activeCallId.isNotEmpty() && activeCallId != callId) {
                    val busy = SipProtocol.buildResponse(
                        request = msg,
                        statusCode = 486,
                        reasonPhrase = "Busy Here",
                        localIp = localIp,
                        localPort = localPort,
                        username = account.username,
                        transport = transport,
                        toTag = SipProtocol.newTag()
                    )
                    sendRawSip(busy)
                    return
                }
                pendingIncomingInvite = msg
                activeCallId = callId
                val ringing = SipProtocol.buildResponse(
                    request = msg,
                    statusCode = 180,
                    reasonPhrase = "Ringing",
                    localIp = localIp,
                    localPort = localPort,
                    username = account.username,
                    transport = transport,
                    toTag = SipProtocol.newTag()
                )
                sendRawSip(ringing)

                val fromHeader = msg.header("from")
                val remoteUri = SipProtocol.extractUriAddress(fromHeader)
                val remoteName = SipProtocol.extractDisplayName(fromHeader)
                val snapshot = SipCallSnapshot(
                    callId = callId,
                    remoteUri = remoteUri,
                    remoteDisplayName = remoteName,
                    accountLabel = "${account.username}@${account.domain}",
                    isIncoming = true,
                    state = SipCallState.RINGING_INCOMING,
                    statusDetail = "Incoming SIP call"
                )
                _callSnapshot.value = snapshot
                _events.tryEmit(SipEngineEvent.IncomingCall(snapshot))
            }
            "BYE", "CANCEL" -> {
                val ok = SipProtocol.buildResponse(
                    request = msg,
                    statusCode = 200,
                    reasonPhrase = "OK",
                    localIp = localIp,
                    localPort = localPort,
                    username = account.username,
                    transport = transport
                )
                sendRawSip(ok)
                if (callId == activeCallId) {
                    finishCallSession("Remote party ended call")
                }
            }
            "OPTIONS" -> {
                val ok = SipProtocol.buildResponse(
                    request = msg,
                    statusCode = 200,
                    reasonPhrase = "OK",
                    localIp = localIp,
                    localPort = localPort,
                    username = account.username,
                    transport = transport
                )
                sendRawSip(ok)
            }
        }
    }

    private fun sendRawSip(payload: String) {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        runCatching {
            if (transport == SipTransport.UDP) {
                val target = serverAddress ?: return
                udpSocket?.send(DatagramPacket(bytes, bytes.size, target, serverPort))
            } else {
                tcpOut?.apply {
                    write(bytes)
                    flush()
                }
            }
        }
    }

    private fun resolveLocalIpForRemote(remote: InetAddress, port: Int): String {
        return runCatching {
            DatagramSocket().use { probe ->
                probe.connect(remote, port)
                probe.localAddress?.hostAddress ?: "0.0.0.0"
            }
        }.getOrDefault("0.0.0.0")
    }

    private fun disconnectInternal(sendUnregister: Boolean) {
        keepAliveJob?.cancel()
        keepAliveJob = null
        if (sendUnregister && activeAccount != null) {
            runCatching { sendRegister(expires = 0) }
        }
        listenerJob?.cancel()
        listenerJob = null
        runCatching { udpSocket?.close() }
        udpSocket = null
        runCatching { tcpOut?.close() }
        tcpOut = null
        runCatching { tcpSocket?.close() }
        tcpSocket = null
    }
}
