package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.system.CallLineType
import com.example.telecom.UnifiedCallState
import com.example.telecom.UnifiedCallUiState
import com.example.ui.components.ContactMonogramAvatar
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SimAmber
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TelecomCobalt
import kotlinx.coroutines.delay

@Composable
fun InCallScreen(
    callState: UnifiedCallUiState,
    onAnswer: () -> Unit,
    onHangupOrDecline: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onSendDtmf: (Char) -> Unit
) {
    var showDtmfKeypad by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(callState.state, callState.connectedAtMillis) {
        while (callState.state == UnifiedCallState.ACTIVE || callState.state == UnifiedCallState.HOLDING) {
            nowMillis = System.currentTimeMillis()
            delay(500)
        }
    }

    val lineColor = when (callState.lineType) {
        CallLineType.SIM_1 -> TelecomCobalt
        CallLineType.SIM_2 -> SimAmber
        CallLineType.SIP -> SignalEmerald
    }

    val pulse = rememberInfiniteTransition(label = "call_pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val durationText = remember(nowMillis, callState.connectedAtMillis, callState.state) {
        val start = callState.connectedAtMillis
        if (start != null && (callState.state == UnifiedCallState.ACTIVE || callState.state == UnifiedCallState.HOLDING)) {
            val totalSec = ((nowMillis - start) / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60
            val s = totalSec % 60
            "%02d:%02d".format(m, s)
        } else {
            callState.statusText.ifBlank { "Connecting..." }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        ObsidianBg,
                        lineColor.copy(alpha = 0.16f),
                        ObsidianBg
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Line Indicator Pill + Caller Info
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = lineColor.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, lineColor.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (callState.isSipCall) Icons.Rounded.Language else Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = lineColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = callState.lineBadgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(contentAlignment = Alignment.Center) {
                    if (callState.state == UnifiedCallState.INCOMING ||
                        callState.state == UnifiedCallState.DIALING ||
                        callState.state == UnifiedCallState.RINGING
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .scale(pulseScale)
                                .background(lineColor.copy(alpha = 0.18f), CircleShape)
                        )
                    }
                    ContactMonogramAvatar(
                        name = callState.callerName.ifBlank { "?" },
                        size = 94.dp
                    )
                }

                Text(
                    text = callState.callerName.ifBlank { "Unknown" },
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (callState.callerNumber.isNotBlank() && callState.callerNumber != callState.callerName) {
                    Text(
                        text = callState.callerNumber,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = Color(0xFFCBD5E1)
                    )
                }

                Text(
                    text = durationText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = SpaceGroteskFontFamily
                    ),
                    color = if (callState.state == UnifiedCallState.ACTIVE) SignalEmerald else Color(0xFF94A3B8)
                )
            }

            // Middle: Optional In-Call DTMF Keypad
            AnimatedVisibility(visible = showDtmfKeypad && callState.state != UnifiedCallState.INCOMING) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (dtmfBuffer.isNotEmpty()) {
                        Text(
                            text = dtmfBuffer,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = Color.White
                        )
                    }
                    val keys = listOf(
                        listOf('1', '2', '3'),
                        listOf('4', '5', '6'),
                        listOf('7', '8', '9'),
                        listOf('*', '0', '#')
                    )
                    keys.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(0.85f)
                        ) {
                            row.forEach { ch ->
                                Surface(
                                    onClick = {
                                        dtmfBuffer += ch
                                        onSendDtmf(ch)
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = ObsidianElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = ch.toString(),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Controls: Incoming vs Active
            if (callState.state == UnifiedCallState.INCOMING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Button(
                            onClick = onHangupOrDecline,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("incall_decline_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "Decline call",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Decline", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Button(
                            onClick = onAnswer,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("incall_answer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Answer call",
                                tint = Color(0xFF022C22),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Answer", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        InCallToggleButton(
                            icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (callState.isMuted) "Unmute" else "Mute",
                            active = callState.isMuted,
                            onClick = onToggleMute,
                            testTag = "incall_mute_button"
                        )
                        InCallToggleButton(
                            icon = Icons.Rounded.Dialpad,
                            label = "Keypad",
                            active = showDtmfKeypad,
                            onClick = { showDtmfKeypad = !showDtmfKeypad },
                            testTag = "incall_keypad_button"
                        )
                        InCallToggleButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = "Speaker",
                            active = callState.isSpeakerOn,
                            onClick = onToggleSpeaker,
                            testTag = "incall_speaker_button"
                        )
                        InCallToggleButton(
                            icon = if (callState.isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            label = if (callState.isOnHold) "Resume" else "Hold",
                            active = callState.isOnHold,
                            onClick = onToggleHold,
                            testTag = "incall_hold_button"
                        )
                    }

                    Button(
                        onClick = onHangupOrDecline,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        modifier = Modifier
                            .size(72.dp)
                            .testTag("incall_end_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End Call",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InCallToggleButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (active) Color.White else ObsidianElevated,
            modifier = Modifier
                .size(60.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) ObsidianBg else Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFFCBD5E1)
        )
    }
}
