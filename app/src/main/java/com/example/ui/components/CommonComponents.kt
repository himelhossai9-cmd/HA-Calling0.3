package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.system.CallLineType
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SimAmber
import com.example.ui.theme.TelecomCobalt

@Composable
fun ContactMonogramAvatar(
    name: String,
    size: Dp = 44.dp,
    accentSeed: Int = name.hashCode()
) {
    val palette = listOf(
        TelecomCobalt to Color(0xFF1D4ED8),
        SignalEmerald to Color(0xFF047857),
        SimAmber to Color(0xFFB45309),
        Color(0xFF6366F1) to Color(0xFF4338CA)
    )
    val pair = palette[(accentSeed and 0x7FFFFFFF) % palette.size]
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "#" }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(pair.first, pair.second)))
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun LineBadgePill(lineType: CallLineType, label: String? = null) {
    val (color, defaultText) = when (lineType) {
        CallLineType.SIM_1 -> TelecomCobalt to "SIM 1"
        CallLineType.SIM_2 -> SimAmber to "SIM 2"
        CallLineType.SIP -> SignalEmerald to "SIP"
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = label ?: defaultText,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun DefaultDialerBanner(
    isDefaultDialer: Boolean,
    onRequestDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isDefaultDialer) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SignalEmerald.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.35f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Default dialer active",
                    tint = SignalEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "HA Calling0.3 is active as your Default Phone App",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, TelecomCobalt.copy(alpha = 0.4f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TelecomCobalt.copy(alpha = 0.18f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = TelecomCobalt
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Set as Default Phone App",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Handle SIM 1, SIM 2 & incoming calls directly",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onRequestDefault,
                    colors = ButtonDefaults.buttonColors(containerColor = TelecomCobalt),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("set_default_dialer_button")
                ) {
                    Text("Set Default", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
