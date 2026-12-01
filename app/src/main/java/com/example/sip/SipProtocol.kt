package com.example.sip

import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class SipMessage(
    val startLine: String,
    val headers: Map<String, List<String>>,
    val body: String = ""
) {
    val isResponse: Boolean get() = startLine.startsWith("SIP/2.0 ")

    val statusCode: Int?
        get() = if (isResponse) {
            startLine.split(" ").getOrNull(1)?.toIntOrNull()
        } else null

    val reasonPhrase: String
        get() = if (isResponse) {
            startLine.split(" ", limit = 3).getOrNull(2).orEmpty()
        } else ""

    val method: String
        get() = if (!isResponse) {
            startLine.substringBefore(" ").uppercase(Locale.US)
        } else {
            header("CSeq")?.trim()?.substringAfter(" ")?.uppercase(Locale.US).orEmpty()
        }

    fun header(name: String): String? {
        val key = name.lowercase(Locale.US)
        return headers[key]?.firstOrNull()
    }

    fun headerValues(name: String): List<String> {
        val key = name.lowercase(Locale.US)
        return headers[key].orEmpty()
    }
}

data class DigestChallenge(
    val realm: String,
    val nonce: String,
    val qop: String? = null,
    val opaque: String? = null,
    val algorithm: String = "MD5"
)

data class SdpMediaInfo(
    val remoteIp: String,
    val remotePort: Int,
    val payloadType: Int // 0 = PCMU, 8 = PCMA
)

object SipProtocol {

    private val compactHeaderMap = mapOf(
        "v" to "via",
        "f" to "from",
        "t" to "to",
        "i" to "call-id",
        "m" to "contact",
        "c" to "content-type",
        "l" to "content-length"
    )

    fun newBranch(): String = "z9hG4bK-" + UUID.randomUUID().toString().replace("-", "").take(16)
    fun newTag(): String = UUID.randomUUID().toString().replace("-", "").take(10)
    fun newCallId(host: String): String = "${UUID.randomUUID().toString().replace("-", "").take(16)}@$host"

    fun parseMessage(raw: String): SipMessage? {
        val normalized = raw.replace("\r\n", "\n")
        val splitIdx = normalized.indexOf("\n\n")
        val headerSection = if (splitIdx >= 0) normalized.substring(0, splitIdx) else normalized
        val body = if (splitIdx >= 0) normalized.substring(splitIdx + 2) else ""
        val lines = headerSection.split("\n").filter { it.isNotBlank() }
        if (lines.isEmpty()) return null

        val startLine = lines.first().trim()
        val headers = linkedMapOf<String, MutableList<String>>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val rawName = line.substring(0, colon).trim().lowercase(Locale.US)
            val canonicalName = compactHeaderMap[rawName] ?: rawName
            val value = line.substring(colon + 1).trim()
            headers.getOrPut(canonicalName) { mutableListOf() }.add(value)
        }
        return SipMessage(startLine = startLine, headers = headers, body = body)
    }

    fun parseDigestChallenge(headerValue: String): DigestChallenge? {
        if (!headerValue.startsWith("Digest", ignoreCase = true)) return null
        val params = mutableMapOf<String, String>()
        val content = headerValue.substringAfter(" ", "").trim()
        val regex = Regex("""([a-zA-Z0-9_-]+)=("([^"]*)"|([^,\s]+))""")
        regex.findAll(content).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.US)
            val value = match.groupValues[3].ifEmpty { match.groupValues[4] }
            params[key] = value
        }
        val realm = params["realm"] ?: return null
        val nonce = params["nonce"] ?: return null
        return DigestChallenge(
            realm = realm,
            nonce = nonce,
            qop = params["qop"],
            opaque = params["opaque"],
            algorithm = params["algorithm"] ?: "MD5"
        )
    }

    fun buildDigestAuthorization(
        username: String,
        password: String,
        method: String,
        uri: String,
        challenge: DigestChallenge,
        nc: String = "00000001",
        cnonce: String = newTag()
    ): String {
        val ha1 = md5Hex("$username:${challenge.realm}:$password")
        val ha2 = md5Hex("$method:$uri")
        val qopOptions = challenge.qop?.split(",")?.map { it.trim().lowercase(Locale.US) }.orEmpty()
        val selectedQop = if (qopOptions.contains("auth")) "auth" else null

        val response = if (selectedQop != null) {
            md5Hex("$ha1:${challenge.nonce}:$nc:$cnonce:$selectedQop:$ha2")
        } else {
            md5Hex("$ha1:${challenge.nonce}:$ha2")
        }

        val sb = StringBuilder()
        sb.append("Digest username=\"").append(username).append("\", ")
        sb.append("realm=\"").append(challenge.realm).append("\", ")
        sb.append("nonce=\"").append(challenge.nonce).append("\", ")
        sb.append("uri=\"").append(uri).append("\", ")
        sb.append("response=\"").append(response).append("\", ")
        sb.append("algorithm=MD5")
        if (selectedQop != null) {
            sb.append(", qop=").append(selectedQop)
            sb.append(", nc=").append(nc)
            sb.append(", cnonce=\"").append(cnonce).append("\"")
        }
        if (!challenge.opaque.isNullOrEmpty()) {
            sb.append(", opaque=\"").append(challenge.opaque).append("\"")
        }
        return sb.toString()
    }

    fun buildRegisterRequest(
        username: String,
        displayName: String,
        domain: String,
        port: Int,
        localIp: String,
        localPort: Int,
        transport: SipTransport,
        callId: String,
        cseq: Int,
        fromTag: String,
        branch: String,
        expires: Int = 300,
        authHeaderName: String? = null,
        authHeaderValue: String? = null
    ): String {
        val requestUri = if (port == 5060) "sip:$domain" else "sip:$domain:$port"
        val aor = "sip:$username@$domain"
        val transportName = transport.name
        val contact = "<sip:$username@$localIp:$localPort;transport=${transportName.lowercase(Locale.US)}>"
        val via = "SIP/2.0/$transportName $localIp:$localPort;branch=$branch;rport"
        val fromName = displayName.ifBlank { username }

        return buildString {
            append("REGISTER $requestUri SIP/2.0\r\n")
            append("Via: $via\r\n")
            append("Max-Forwards: 70\r\n")
            append("From: \"$fromName\" <$aor>;tag=$fromTag\r\n")
            append("To: \"$fromName\" <$aor>\r\n")
            append("Call-ID: $callId\r\n")
            append("CSeq: $cseq REGISTER\r\n")
            append("Contact: $contact\r\n")
            append("Expires: $expires\r\n")
            append("Allow: INVITE, ACK, CANCEL, BYE, OPTIONS, INFO\r\n")
            append("User-Agent: HA-Calling/0.3\r\n")
            if (authHeaderName != null && authHeaderValue != null) {
                append("$authHeaderName: $authHeaderValue\r\n")
            }
            append("Content-Length: 0\r\n\r\n")
        }
    }

    fun buildInviteRequest(
        username: String,
        displayName: String,
        domain: String,
        targetUri: String,
        localIp: String,
        localPort: Int,
        transport: SipTransport,
        callId: String,
        cseq: Int,
        fromTag: String,
        branch: String,
        sdpBody: String,
        authHeaderName: String? = null,
        authHeaderValue: String? = null
    ): String {
        val transportName = transport.name
        val aor = "sip:$username@$domain"
        val contact = "<sip:$username@$localIp:$localPort;transport=${transportName.lowercase(Locale.US)}>"
        val via = "SIP/2.0/$transportName $localIp:$localPort;branch=$branch;rport"
        val fromName = displayName.ifBlank { username }
        val contentBytes = sdpBody.toByteArray(Charsets.UTF_8)

        return buildString {
            append("INVITE $targetUri SIP/2.0\r\n")
            append("Via: $via\r\n")
            append("Max-Forwards: 70\r\n")
            append("From: \"$fromName\" <$aor>;tag=$fromTag\r\n")
            append("To: <$targetUri>\r\n")
            append("Call-ID: $callId\r\n")
            append("CSeq: $cseq INVITE\r\n")
            append("Contact: $contact\r\n")
            append("Allow: INVITE, ACK, CANCEL, BYE, OPTIONS, INFO\r\n")
            append("User-Agent: HA-Calling/0.3\r\n")
            if (authHeaderName != null && authHeaderValue != null) {
                append("$authHeaderName: $authHeaderValue\r\n")
            }
            append("Content-Type: application/sdp\r\n")
            append("Content-Length: ${contentBytes.size}\r\n\r\n")
            append(sdpBody)
        }
    }

    fun buildAckRequest(
        targetUri: String,
        fromHeader: String,
        toHeader: String,
        callId: String,
        cseq: Int,
        localIp: String,
        localPort: Int,
        transport: SipTransport,
        branch: String
    ): String {
        val via = "SIP/2.0/${transport.name} $localIp:$localPort;branch=$branch;rport"
        return buildString {
            append("ACK $targetUri SIP/2.0\r\n")
            append("Via: $via\r\n")
            append("Max-Forwards: 70\r\n")
            append("From: $fromHeader\r\n")
            append("To: $toHeader\r\n")
            append("Call-ID: $callId\r\n")
            append("CSeq: $cseq ACK\r\n")
            append("User-Agent: HA-Calling/0.3\r\n")
            append("Content-Length: 0\r\n\r\n")
        }
    }

    fun buildInDialogRequest(
        method: String,
        targetUri: String,
        fromHeader: String,
        toHeader: String,
        callId: String,
        cseq: Int,
        localIp: String,
        localPort: Int,
        transport: SipTransport,
        branch: String,
        extraHeaders: Map<String, String> = emptyMap(),
        body: String = "",
        contentType: String? = null
    ): String {
        val via = "SIP/2.0/${transport.name} $localIp:$localPort;branch=$branch;rport"
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        return buildString {
            append("$method $targetUri SIP/2.0\r\n")
            append("Via: $via\r\n")
            append("Max-Forwards: 70\r\n")
            append("From: $fromHeader\r\n")
            append("To: $toHeader\r\n")
            append("Call-ID: $callId\r\n")
            append("CSeq: $cseq $method\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("User-Agent: HA-Calling/0.3\r\n")
            if (contentType != null && bodyBytes.isNotEmpty()) {
                append("Content-Type: $contentType\r\n")
            }
            append("Content-Length: ${bodyBytes.size}\r\n\r\n")
            if (bodyBytes.isNotEmpty()) {
                append(body)
            }
        }
    }

    fun buildResponse(
        request: SipMessage,
        statusCode: Int,
        reasonPhrase: String,
        localIp: String,
        localPort: Int,
        username: String,
        transport: SipTransport,
        toTag: String? = null,
        sdpBody: String = ""
    ): String {
        val vias = request.headerValues("via")
        val from = request.header("from").orEmpty()
        var to = request.header("to").orEmpty()
        if (!to.contains("tag=", ignoreCase = true) && !toTag.isNullOrEmpty()) {
            to = "$to;tag=$toTag"
        }
        val callId = request.header("call-id").orEmpty()
        val cseq = request.header("cseq").orEmpty()
        val contact = "<sip:$username@$localIp:$localPort;transport=${transport.name.lowercase(Locale.US)}>"
        val bodyBytes = sdpBody.toByteArray(Charsets.UTF_8)

        return buildString {
            append("SIP/2.0 $statusCode $reasonPhrase\r\n")
            vias.forEach { append("Via: $it\r\n") }
            append("From: $from\r\n")
            append("To: $to\r\n")
            append("Call-ID: $callId\r\n")
            append("CSeq: $cseq\r\n")
            append("Contact: $contact\r\n")
            append("User-Agent: HA-Calling/0.3\r\n")
            if (bodyBytes.isNotEmpty()) {
                append("Content-Type: application/sdp\r\n")
            }
            append("Content-Length: ${bodyBytes.size}\r\n\r\n")
            if (bodyBytes.isNotEmpty()) {
                append(sdpBody)
            }
        }
    }

    fun buildSdp(localIp: String, rtpPort: Int, sendOnly: Boolean = false): String {
        val sessionId = System.currentTimeMillis() / 1000L
        val direction = if (sendOnly) "a=sendonly" else "a=sendrecv"
        return buildString {
            append("v=0\r\n")
            append("o=hacalling $sessionId $sessionId IN IP4 $localIp\r\n")
            append("s=HA Calling0.3 Audio\r\n")
            append("c=IN IP4 $localIp\r\n")
            append("t=0 0\r\n")
            append("m=audio $rtpPort RTP/AVP 0 8 101\r\n")
            append("a=rtpmap:0 PCMU/8000\r\n")
            append("a=rtpmap:8 PCMA/8000\r\n")
            append("a=rtpmap:101 telephone-event/8000\r\n")
            append("a=fmtp:101 0-16\r\n")
            append("a=ptime:20\r\n")
            append("$direction\r\n")
        }
    }

    fun parseSdpMedia(sdp: String): SdpMediaInfo? {
        if (sdp.isBlank()) return null
        var remoteIp: String? = null
        var remotePort: Int? = null
        var payloadType = 0

        sdp.replace("\r\n", "\n").split("\n").forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("c=IN IP4 ")) {
                remoteIp = line.removePrefix("c=IN IP4 ").substringBefore("/").trim()
            } else if (line.startsWith("m=audio ")) {
                val parts = line.split(Regex("\\s+"))
                remotePort = parts.getOrNull(1)?.toIntOrNull()
                val codecs = parts.drop(3).mapNotNull { it.toIntOrNull() }
                payloadType = when {
                    codecs.contains(0) -> 0
                    codecs.contains(8) -> 8
                    else -> codecs.firstOrNull() ?: 0
                }
            }
        }
        val ip = remoteIp ?: return null
        val port = remotePort ?: return null
        if (port <= 0) return null
        return SdpMediaInfo(remoteIp = ip, remotePort = port, payloadType = payloadType)
    }

    fun formatTargetSipUri(input: String, domain: String): String {
        val trimmed = input.trim()
        if (trimmed.startsWith("sip:", ignoreCase = true) ||
            trimmed.startsWith("sips:", ignoreCase = true)
        ) {
            return trimmed
        }
        return if (trimmed.contains("@")) {
            "sip:$trimmed"
        } else {
            val cleanedNumber = trimmed.replace(Regex("[\\s()\\-]"), "")
            "sip:$cleanedNumber@$domain"
        }
    }

    fun extractUriAddress(headerValue: String?): String {
        if (headerValue.isNullOrBlank()) return ""
        val lt = headerValue.indexOf('<')
        val gt = headerValue.indexOf('>')
        return if (lt >= 0 && gt > lt) {
            headerValue.substring(lt + 1, gt).substringBefore(";")
        } else {
            headerValue.substringBefore(";").trim()
        }
    }

    fun extractDisplayName(headerValue: String?): String {
        if (headerValue.isNullOrBlank()) return "Unknown"
        val lt = headerValue.indexOf('<')
        if (lt > 0) {
            val name = headerValue.substring(0, lt).trim().trim('"')
            if (name.isNotBlank()) return name
        }
        val uri = extractUriAddress(headerValue)
        return uri.removePrefix("sip:").removePrefix("sips:").substringBefore("@").ifBlank { uri }
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
