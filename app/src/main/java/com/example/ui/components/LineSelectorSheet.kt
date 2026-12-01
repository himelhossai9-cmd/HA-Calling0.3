package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SipAccountEntity
import com.example.data.system.CallLineType
import com.example.data.system.SimSlotInfo
import com.example.sip.SipRegistrationState
import com.example.sip.SipRegistrationStatus
import com.example.ui.PendingCallRequest
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SimAmber
import com.example.ui.theme.TelecomCobalt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineSelectorSheet(
    request: PendingCallRequest,
    simSlots: List<SimSlotInfo>,
    activeSipAccount: SipAccountEntity?,
    sipStatus: SipRegistrationStatus,
    onSelectLine: (CallLineType) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sim1 = simSlots.getOrNull(0)
    val sim2 = simSlots.getOrNull(1)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Select Calling Line",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.displayName?.takeIf { it.isNotBlank() } ?: request.target,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!request.displayName.isNullOrBlank() && request.displayName != request.target) {
                        Text(
                            text = request.target,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Option 1: SIM 1
            CallLineOptionCard(
                title = "SIM 1",
                subtitle = buildSimSubtitle(sim1, "Slot 1"),
                badgeText = if (sim1?.isAvailable == true) "READY" else "NO SIM",
                badgeColor = if (sim1?.isAvailable == true) TelecomCobalt else MaterialTheme.colorScheme.onSurfaceVariant,
                accentColor = TelecomCobalt,
                icon = Icons.Rounded.SimCard,
                enabled = true,
                testTag = "line_option_sim_1",
                onClick = { onSelectLine(CallLineType.SIM_1) }
            )

            // Option 2: SIM 2
            CallLineOptionCard(
                title = "SIM 2",
                subtitle = buildSimSubtitle(sim2, "Slot 2"),
                badgeText = if (sim2?.isAvailable == true) "READY" else "NO SIM",
                badgeColor = if (sim2?.isAvailable == true) SimAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                accentColor = SimAmber,
                icon = Icons.Rounded.SimCard,
                enabled = true,
                testTag = "line_option_sim_2",
                onClick = { onSelectLine(CallLineType.SIM_2) }
            )

            // Option 3: SIP Calling
            val sipSubtitle = if (activeSipAccount != null) {
                "${activeSipAccount.username}@${activeSipAccount.domain}"
            } else {
                "Tap to log in with a SIP account"
            }
            val (sipBadge, sipBadgeColor) = when {
                activeSipAccount == null -> "SIGN IN" to MaterialTheme.colorScheme.secondary
                sipStatus.state == SipRegistrationState.REGISTERED -> "ONLINE" to SignalEmerald
                sipStatus.state == SipRegistrationState.REGISTERING -> "CONNECTING" to SimAmber
                sipStatus.state == SipRegistrationState.FAILED -> "RETRY" to MaterialTheme.colorScheme.error
                else -> "OFFLINE" to MaterialTheme.colorScheme.onSurfaceVariant
            }

            CallLineOptionCard(
                title = "SIP Calling",
                subtitle = sipSubtitle,
                badgeText = sipBadge,
                badgeColor = sipBadgeColor,
                accentColor = SignalEmerald,
                icon = Icons.Rounded.Language,
                isMonospaceSubtitle = activeSipAccount != null,
                enabled = true,
                testTag = "line_option_sip",
                onClick = { onSelectLine(CallLineType.SIP) }
            )
        }
    }
}

private fun buildSimSubtitle(slot: SimSlotInfo?, fallback: String): String {
    if (slot == null) return fallback
    return if (slot.phoneNumber.isNotBlank()) {
        "${slot.carrierName} • ${slot.phoneNumber}"
    } else {
        slot.carrierName
    }
}

@Composable
private fun CallLineOptionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    accentColor: Color,
    icon: ImageVector,
    isMonospaceSubtitle: Boolean = false,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = if (isMonospaceSubtitle) {
                        MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
