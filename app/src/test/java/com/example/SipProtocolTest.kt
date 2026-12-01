package com.example

import com.example.sip.SipProtocol
import com.example.sip.SipTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SipProtocolTest {

    @Test
    fun parseDigestChallengeAndComputeAuthorization() {
        val header = """Digest realm="sip.linphone.org", nonce="abc123xyz", qop="auth", algorithm=MD5"""
        val challenge = SipProtocol.parseDigestChallenge(header)
        assertNotNull(challenge)
        assertEquals("sip.linphone.org", challenge!!.realm)
        assertEquals("abc123xyz", challenge.nonce)
        assertEquals("auth", challenge.qop)

        val auth = SipProtocol.buildDigestAuthorization(
            username = "1001",
            password = "secret",
            method = "REGISTER",
            uri = "sip:sip.linphone.org",
            challenge = challenge,
            nc = "00000001",
            cnonce = "deadbeef"
        )
        assertTrue(auth.contains("username=\"1001\""))
        assertTrue(auth.contains("realm=\"sip.linphone.org\""))
        assertTrue(auth.contains("qop=auth"))
        assertTrue(auth.contains("response=\""))
    }

    @Test
    fun parseSipResponseWithSdpMedia() {
        val sdp = SipProtocol.buildSdp("192.168.1.55", 41000)
        val raw = buildString {
            append("SIP/2.0 200 OK\r\n")
            append("Via: SIP/2.0/UDP 192.168.1.55:5060;branch=z9hG4bK-1\r\n")
            append("From: <sip:1001@pbx.local>;tag=t1\r\n")
            append("To: <sip:1002@pbx.local>;tag=t2\r\n")
            append("Call-ID: call-1@192.168.1.55\r\n")
            append("CSeq: 2 INVITE\r\n")
            append("Content-Type: application/sdp\r\n")
            append("Content-Length: ${sdp.toByteArray().size}\r\n\r\n")
            append(sdp)
        }

        val parsed = SipProtocol.parseMessage(raw)
        assertNotNull(parsed)
        assertEquals(200, parsed!!.statusCode)
        assertEquals("INVITE", parsed.method)

        val media = SipProtocol.parseSdpMedia(parsed.body)
        assertNotNull(media)
        assertEquals("192.168.1.55", media!!.remoteIp)
        assertEquals(41000, media.remotePort)
        assertEquals(0, media.payloadType)
    }

    @Test
    fun formatTargetSipUriResolvesNumberAndFullUri() {
        assertEquals("sip:+8801711000000@pbx.example.com", SipProtocol.formatTargetSipUri("+880 1711-000000", "pbx.example.com"))
        assertEquals("sip:alice@other.org", SipProtocol.formatTargetSipUri("alice@other.org", "pbx.example.com"))
        assertEquals("sip:bob@other.org", SipProtocol.formatTargetSipUri("sip:bob@other.org", "pbx.example.com"))
    }

    @Test
    fun buildRegisterContainsExpectedHeaders() {
        val reg = SipProtocol.buildRegisterRequest(
            username = "ha100",
            displayName = "HA User",
            domain = "pbx.example.com",
            port = 5060,
            localIp = "10.0.0.5",
            localPort = 51234,
            transport = SipTransport.UDP,
            callId = "cid-1",
            cseq = 1,
            fromTag = "tag-1",
            branch = "z9hG4bK-test"
        )
        assertTrue(reg.startsWith("REGISTER sip:pbx.example.com SIP/2.0"))
        assertTrue(reg.contains("User-Agent: HA-Calling/0.3"))
        assertTrue(reg.contains("CSeq: 1 REGISTER"))
    }
}
