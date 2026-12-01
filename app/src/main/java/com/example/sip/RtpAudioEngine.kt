package com.example.sip

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.min
import kotlin.random.Random

class RtpAudioEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var rtpSocket: DatagramSocket? = null
    private var sendJob: Job? = null
    private var receiveJob: Job? = null

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    var isOnHold: Boolean = false

    @Volatile
    private var running: Boolean = false

    private val dtmfQueue = ConcurrentLinkedQueue<ByteArray>()
    private var sequenceNumber = Random.nextInt(1000, 30000)
    private var timestamp = Random.nextLong(10000L, 900000L)
    private val ssrc = Random.nextInt()

    val localRtpPort: Int
        get() = rtpSocket?.localPort ?: 0

    fun allocatePort(): Int {
        if (rtpSocket == null || rtpSocket?.isClosed == true) {
            rtpSocket = DatagramSocket(0).apply {
                soTimeout = 500
            }
        }
        return rtpSocket!!.localPort
    }

    @SuppressLint("MissingPermission")
    fun startAudio(remoteIp: String, remotePort: Int, payloadType: Int) {
        stopAudio(closeSocket = false)
        val socket = rtpSocket ?: DatagramSocket(0).apply {
            soTimeout = 500
            rtpSocket = this
        }
        running = true
        setCommunicationAudioMode(speakerOn = false)

        val remoteAddress = runCatching { InetAddress.getByName(remoteIp) }.getOrNull() ?: return

        sendJob = scope.launch {
            val sampleRate = 8000
            val frameSamples = 160 // 20ms at 8kHz
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(frameSamples * 4)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                return@launch
            }

            val pcmBuffer = ShortArray(frameSamples)
            val rtpPacket = ByteArray(12 + frameSamples)
            runCatching { recorder.startRecording() }

            try {
                while (isActive && running) {
                    val read = recorder.read(pcmBuffer, 0, frameSamples)
                    if (read <= 0) continue

                    val dtmfPayload = dtmfQueue.poll()
                    if (dtmfPayload != null) {
                        val dtmfPacket = buildRtpHeader(
                            payloadType = 101,
                            marker = false,
                            seq = sequenceNumber++,
                            ts = timestamp
                        ) + dtmfPayload
                        runCatching {
                            socket.send(DatagramPacket(dtmfPacket, dtmfPacket.size, remoteAddress, remotePort))
                        }
                        continue
                    }

                    if (!isMuted && !isOnHold) {
                        val header = buildRtpHeader(
                            payloadType = payloadType,
                            marker = false,
                            seq = sequenceNumber++,
                            ts = timestamp
                        )
                        System.arraycopy(header, 0, rtpPacket, 0, 12)
                        val count = min(read, frameSamples)
                        for (i in 0 until count) {
                            rtpPacket[12 + i] = if (payloadType == 8) {
                                linearToAlaw(pcmBuffer[i])
                            } else {
                                linearToUlaw(pcmBuffer[i])
                            }
                        }
                        runCatching {
                            socket.send(DatagramPacket(rtpPacket, 12 + count, remoteAddress, remotePort))
                        }
                    }
                    timestamp += frameSamples
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }

        receiveJob = scope.launch {
            val sampleRate = 8000
            val minTrackBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(1280)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minTrackBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                track?.release()
                return@launch
            }

            runCatching { track.play() }
            val receiveBuffer = ByteArray(1500)
            val pcmOut = ShortArray(640)

            try {
                while (isActive && running) {
                    val packet = DatagramPacket(receiveBuffer, receiveBuffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Throwable) {
                        break
                    }
                    if (isOnHold || packet.length <= 12) continue

                    val pt = receiveBuffer[1].toInt() and 0x7F
                    if (pt != 0 && pt != 8) continue

                    val csrcCount = receiveBuffer[0].toInt() and 0x0F
                    val headerLen = 12 + csrcCount * 4
                    if (packet.length <= headerLen) continue

                    val payloadLen = min(packet.length - headerLen, pcmOut.size)
                    for (i in 0 until payloadLen) {
                        val b = receiveBuffer[headerLen + i]
                        pcmOut[i] = if (pt == 8) alawToLinear(b) else ulawToLinear(b)
                    }
                    track.write(pcmOut, 0, payloadLen)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun sendDtmfDigit(digit: Char) {
        val code = when (digit) {
            '0' -> 0
            '1' -> 1
            '2' -> 2
            '3' -> 3
            '4' -> 4
            '5' -> 5
            '6' -> 6
            '7' -> 7
            '8' -> 8
            '9' -> 9
            '*' -> 10
            '#' -> 11
            else -> return
        }
        // RFC 2833 4-byte payload: event, E/R/volume, duration (2 bytes)
        repeat(3) {
            dtmfQueue.add(byteArrayOf(code.toByte(), 10, 0x01, 0x40))
        }
        dtmfQueue.add(byteArrayOf(code.toByte(), (0x80 or 10).toByte(), 0x03, 0x20.toByte()))
    }

    fun setSpeakerphone(enabled: Boolean) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        @Suppress("DEPRECATION")
        am.isSpeakerphoneOn = enabled
    }

    private fun setCommunicationAudioMode(speakerOn: Boolean) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        am.isSpeakerphoneOn = speakerOn
    }

    fun stopAudio(closeSocket: Boolean = true) {
        running = false
        sendJob?.cancel()
        receiveJob?.cancel()
        sendJob = null
        receiveJob = null
        dtmfQueue.clear()

        if (closeSocket) {
            runCatching { rtpSocket?.close() }
            rtpSocket = null
        }

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun buildRtpHeader(payloadType: Int, marker: Boolean, seq: Int, ts: Long): ByteArray {
        val b = ByteArray(12)
        b[0] = 0x80.toByte()
        b[1] = ((if (marker) 0x80 else 0) or (payloadType and 0x7F)).toByte()
        b[2] = ((seq shr 8) and 0xFF).toByte()
        b[3] = (seq and 0xFF).toByte()
        b[4] = ((ts shr 24) and 0xFF).toByte()
        b[5] = ((ts shr 16) and 0xFF).toByte()
        b[6] = ((ts shr 8) and 0xFF).toByte()
        b[7] = (ts and 0xFF).toByte()
        b[8] = ((ssrc shr 24) and 0xFF).toByte()
        b[9] = ((ssrc shr 16) and 0xFF).toByte()
        b[10] = ((ssrc shr 8) and 0xFF).toByte()
        b[11] = (ssrc and 0xFF).toByte()
        return b
    }

    // Standard ITU-T G.711 u-law & A-law conversions
    private fun linearToUlaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = (s shr 8) and 0x80
        if (sign != 0) s = -s
        if (s > 32635) s = 32635
        s += 0x84
        var exponent = 7
        var expMask = 0x4000
        while (exponent > 0 && (s and expMask) == 0) {
            exponent--
            expMask = expMask shr 1
        }
        val mantissa = (s shr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    private fun ulawToLinear(ulawByte: Byte): Short {
        val u = ulawByte.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exponent = (u shr 4) and 0x07
        val mantissa = u and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        return (if (sign != 0) -sample else sample).toShort()
    }

    private fun linearToAlaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = if (s >= 0) 0x80 else {
            s = -s
            0x00
        }
        if (s > 32767) s = 32767
        val comp: Int
        if (s >= 256) {
            var exponent = 7
            var mask = 0x4000
            while (exponent > 1 && (s and mask) == 0) {
                exponent--
                mask = mask shr 1
            }
            val mantissa = (s shr (exponent + 3)) and 0x0F
            comp = (exponent shl 4) or mantissa
        } else {
            comp = s shr 4
        }
        return ((comp or sign) xor 0x55).toByte()
    }

    private fun alawToLinear(alawByte: Byte): Short {
        val a = alawByte.toInt() xor 0x55
        val sign = a and 0x80
        val exponent = (a and 0x70) shr 4
        var data = ((a and 0x0F) shl 4) + 8
        if (exponent != 0) {
            data = (data + 0x100) shl (exponent - 1)
        }
        return (if (sign != 0) data else -data).toShort()
    }
}
