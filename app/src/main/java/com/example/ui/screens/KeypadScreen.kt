package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sip.SipRegistrationState
import com.example.ui.MainUiState
import com.example.ui.components.ContactMonogramAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SimAmber
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TelecomCobalt

private data class DialKey(
    val digit: String,
    val letters: String,
    val tone: Int
)

private val dialRows = listOf(
    listOf(
        DialKey("1", "∞", ToneGenerator.TONE_DTMF_1),
        DialKey("2", "ABC", ToneGenerator.TONE_DTMF_2),
        DialKey("3", "DEF", ToneGenerator.TONE_DTMF_3)
    ),
    listOf(
        DialKey("4", "GHI", ToneGenerator.TONE_DTMF_4),
        DialKey("5", "JKL", ToneGenerator.TONE_DTMF_5),
        DialKey("6", "MNO", ToneGenerator.TONE_DTMF_6)
    ),
    listOf(
        DialKey("7", "PQRS", ToneGenerator.TONE_DTMF_7),
        DialKey("8", "TUV", ToneGenerator.TONE_DTMF_8),
        DialKey("9", "WXYZ", ToneGenerator.TONE_DTMF_9)
    ),
    listOf(
        DialKey("*", "", ToneGenerator.TONE_DTMF_S),
        DialKey("0", "+", ToneGenerator.TONE_DTMF_0),
        DialKey("#", "", ToneGenerator.TONE_DTMF_P)
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    state: MainUiState,
    onAppendChar: (String) -> Unit,
    onSetInput: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearInput: () -> Unit,
    onCallClick: (String, String?) -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onNavigateToSipTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var sipUriKeyboardMode by remember { mutableStateOf(false) }

    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { toneGenerator?.release() } }
    }

    val sim1 = state.simSlots.getOrNull(0)
    val sim2 = state.simSlots.getOrNull(1)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Line Readiness Strip + Default Dialer Pill
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HA Calling0.3",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (!state.isDefaultDialer) {
                        Surface(
                            onClick = onRequestDefaultDialer,
                            shape = RoundedCornerShape(50),
                            color = TelecomCobalt.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, TelecomCobalt.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("keypad_set_default_pill")
                        ) {
                            Text(
                                text = "Set Default Phone",
                                style = MaterialTheme.typography.labelMedium,
                                color = TelecomCobalt,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SignalEmerald.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Default Dialer",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalEmerald,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 3-Line Status Pills (SIM 1, SIM 2, SIP)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LineStatusChip(
                        label = "SIM 1",
                        sub = sim1?.carrierName?.takeIf { sim1.isAvailable } ?: "Empty",
                        color = if (sim1?.isAvailable == true) TelecomCobalt else MaterialTheme.colorScheme.onSurfaceVariant,
                        isSim = true,
                        modifier = Modifier.weight(1f),
                        onClick = {}
                    )
                    LineStatusChip(
                        label = "SIM 2",
                        sub = sim2?.carrierName?.takeIf { sim2.isAvailable } ?: "Empty",
                        color = if (sim2?.isAvailable == true) SimAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        isSim = true,
                        modifier = Modifier.weight(1f),
                        onClick = {}
                    )
                    val sipColor = when (state.sipStatus.state) {
                        SipRegistrationState.REGISTERED -> SignalEmerald
                        SipRegistrationState.REGISTERING -> SimAmber
                        SipRegistrationState.FAILED -> MaterialTheme.colorScheme.error
                        SipRegistrationState.UNREGISTERED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val sipSub = when (state.sipStatus.state) {
                        SipRegistrationState.REGISTERED -> state.activeSipAccount?.username ?: "Online"
                        SipRegistrationState.REGISTERING -> "Connecting"
                        SipRegistrationState.FAILED -> "Auth Error"
                        SipRegistrationState.UNREGISTERED -> if (state.activeSipAccount != null) "Offline" else "Sign In"
                    }
                    LineStatusChip(
                        label = "SIP",
                        sub = sipSub,
                        color = sipColor,
                        isSim = false,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToSipTab
                    )
                }

                // T9 Quick Contact Matches
                AnimatedVisibility(visible = state.t9Matches.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(state.t9Matches, key = { "${it.id}_${it.phoneNumber}" }) { contact ->
                            Surface(
                                onClick = {
                                    onCallClick(contact.phoneNumber, contact.name)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ContactMonogramAvatar(name = contact.name, size = 30.dp)
                                    Column {
                                        Text(
                                            text = contact.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = contact.phoneNumber,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Number / SIP URI Display Area
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (sipUriKeyboardMode) {
                    OutlinedTextField(
                        value = state.dialInput,
                        onValueChange = onSetInput,
                        placeholder = { Text("Enter SIP user@domain or number") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        trailingIcon = {
                            IconButton(onClick = { sipUriKeyboardMode = false }) {
                                Icon(
                                    imageVector = Icons.Rounded.Dialpad,
                                    contentDescription = "Switch to numeric dialpad"
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sip_uri_text_input")
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { sipUriKeyboardMode = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AlternateEmail,
                                contentDescription = "Type SIP address",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        BasicTextField(
                            value = state.dialInput,
                            onValueChange = onSetInput,
                            readOnly = true,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                                fontSize = when {
                                    state.dialInput.length > 14 -> 22.sp
                                    state.dialInput.length > 10 -> 28.sp
                                    else -> 34.sp
                                }
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (state.dialInput.isEmpty()) {
                                        Text(
                                            text = "Enter number",
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialpad_number_display")
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    enabled = state.dialInput.isNotEmpty(),
                                    onClick = onBackspace,
                                    onLongClick = onClearInput
                                )
                                .testTag("dialpad_backspace_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "Backspace",
                                tint = if (state.dialInput.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                }
                            )
                        }
                    }
                }
            }

            // 3x4 Tactile Keypad + Call CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!sipUriKeyboardMode) {
                    dialRows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { key ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(62.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (state.settings.dialpadHaptics) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                if (state.settings.dialpadTones) {
                                                    runCatching { toneGenerator?.startTone(key.tone, 90) }
                                                }
                                                onAppendChar(key.digit)
                                            },
                                            onLongClick = {
                                                if (key.digit == "0") {
                                                    if (state.settings.dialpadHaptics) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                    onAppendChar("+")
                                                }
                                            }
                                        )
                                        .testTag("dialpad_key_${key.digit}")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = key.digit,
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (key.letters.isNotEmpty()) {
                                            Text(
                                                text = key.letters,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = { onCallClick(state.dialInput, null) },
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalEmerald,
                        contentColor = Color(0xFF022C22)
                    ),
                    modifier = Modifier
                        .fillMaxWidth(0.74f)
                        .height(58.dp)
                        .testTag("dialpad_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Place Call",
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Call • SIM 1 / SIM 2 / SIP",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LineStatusChip(
    label: String,
    sub: String,
    color: Color,
    isSim: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isSim) Icons.Rounded.SimCard else Icons.Rounded.Language,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
