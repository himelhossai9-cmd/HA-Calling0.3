package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SipAccountEntity
import com.example.data.prefs.PreferredCallLine
import com.example.sip.SipRegistrationState
import com.example.ui.MainUiState
import com.example.ui.components.DefaultDialerBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SimAmber
import com.example.ui.theme.TelecomCobalt
import com.example.ui.theme.ThemeMode

@Composable
fun SipSettingsScreen(
    state: MainUiState,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onAddSipAccount: () -> Unit,
    onEditSipAccount: (SipAccountEntity) -> Unit,
    onActivateSipAccount: (SipAccountEntity) -> Unit,
    onDeleteSipAccount: (SipAccountEntity) -> Unit,
    onReconnectSip: () -> Unit,
    onDisconnectSip: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPreferredLineChange: (PreferredCallLine) -> Unit,
    onDialpadTonesChange: (Boolean) -> Unit,
    onDialpadHapticsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "SIP Accounts & Setup",
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            // Default Phone App Role Card
            item {
                DefaultDialerBanner(
                    isDefaultDialer = state.isDefaultDialer,
                    onRequestDefault = onRequestDefaultDialer
                )
            }

            // Hero SIP Network Telemetry Card
            item {
                val activeAccount = state.activeSipAccount
                val statusColor = when (state.sipStatus.state) {
                    SipRegistrationState.REGISTERED -> SignalEmerald
                    SipRegistrationState.REGISTERING -> SimAmber
                    SipRegistrationState.FAILED -> MaterialTheme.colorScheme.error
                    SipRegistrationState.UNREGISTERED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val statusText = when (state.sipStatus.state) {
                    SipRegistrationState.REGISTERED -> "REGISTERED"
                    SipRegistrationState.REGISTERING -> "CONNECTING"
                    SipRegistrationState.FAILED -> "FAILED"
                    SipRegistrationState.UNREGISTERED -> "OFFLINE"
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = R.drawable.img_sip_network),
                            contentDescription = "SIP VoIP Network Status",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xCC0B101B),
                                            Color(0xEB0B101B)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = null,
                                        tint = SignalEmerald
                                    )
                                    Text(
                                        text = "Active SIP Line",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusColor.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (activeAccount != null) {
                                Text(
                                    text = activeAccount.displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "${activeAccount.username}@${activeAccount.domain}:${activeAccount.port} (${activeAccount.transport})",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = Color(0xFFCBD5E1)
                                )
                                Text(
                                    text = state.sipStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColor
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onReconnectSip,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SignalEmerald,
                                            contentColor = Color(0xFF022C22)
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Register")
                                    }
                                    OutlinedButton(
                                        onClick = onDisconnectSip,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                                    ) {
                                        Icon(
                                            Icons.Rounded.PowerSettingsNew,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Disconnect", color = Color.White)
                                    }
                                }
                            } else {
                                Text(
                                    text = "No SIP account configured yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Log in with your SIP username, password, and server domain to place & receive VoIP calls.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCBD5E1)
                                )
                                Button(
                                    onClick = onAddSipAccount,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SignalEmerald,
                                        contentColor = Color(0xFF022C22)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("hero_sip_login_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Login SIP Account", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Saved SIP Accounts Header + Add CTA
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saved SIP Accounts (${state.sipAccounts.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedButton(
                        onClick = onAddSipAccount,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_sip_account_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add SIP")
                    }
                }
            }

            items(state.sipAccounts, key = { it.id }) { account ->
                val isCurrent = account.isActive
                Surface(
                    onClick = { onActivateSipAccount(account) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = if (isCurrent) {
                        BorderStroke(1.5.dp, SignalEmerald.copy(alpha = 0.6f))
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = account.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SignalEmerald.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SignalEmerald,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${account.username}@${account.domain}:${account.port} • ${account.transport}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onEditSipAccount(account) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit SIP account")
                        }
                        IconButton(onClick = { onDeleteSipAccount(account) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete SIP account",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Calling Line Preference
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Outgoing Call Selection",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Choose whether to ask between SIM 1, SIM 2 & SIP on every call or dial directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                PreferredCallLine.ASK_ALWAYS to "Always Ask (3)",
                                PreferredCallLine.SIM_1 to "SIM 1",
                                PreferredCallLine.SIM_2 to "SIM 2",
                                PreferredCallLine.SIP to "SIP"
                            ).forEach { (line, label) ->
                                FilterChip(
                                    selected = state.settings.preferredLine == line,
                                    onClick = { onPreferredLineChange(line) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Appearance & Feedback Preferences
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Appearance & Dialpad",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemeMode.DARK to "Obsidian Dark",
                                ThemeMode.LIGHT to "Porcelain Light",
                                ThemeMode.SYSTEM to "System"
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = state.settings.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Dialpad DTMF Tones", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = state.settings.dialpadTones,
                                onCheckedChange = onDialpadTonesChange
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Dialpad Haptic Feedback", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = state.settings.dialpadHaptics,
                                onCheckedChange = onDialpadHapticsChange
                            )
                        }
                    }
                }
            }

            // Permissions Status Card
            item {
                val allGranted = state.hasCallPhonePermission &&
                    state.hasPhoneStatePermission &&
                    state.hasContactsPermission &&
                    state.hasCallLogPermission &&
                    state.hasMicPermission

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = if (allGranted) SignalEmerald else TelecomCobalt
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Phone, Contacts & Mic Permissions", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (allGranted) "All calling permissions granted" else "Tap to grant remaining calling permissions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!allGranted) {
                            OutlinedButton(onClick = onRequestPermissions) {
                                Text("Grant")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
