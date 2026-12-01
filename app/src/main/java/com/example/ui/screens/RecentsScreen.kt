package com.example.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.system.CallDirection
import com.example.data.system.CallHistoryItem
import com.example.ui.MainUiState
import com.example.ui.RecentsFilter
import com.example.ui.components.ContactMonogramAvatar
import com.example.ui.components.LineBadgePill
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelecomCobalt

@Composable
fun RecentsScreen(
    state: MainUiState,
    onFilterSelected: (RecentsFilter) -> Unit,
    onCallItem: (CallHistoryItem) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Recent Calls",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(RecentsFilter.entries) { filter ->
                    val label = when (filter) {
                        RecentsFilter.ALL -> "All"
                        RecentsFilter.MISSED -> "Missed"
                        RecentsFilter.SIM -> "SIM Calls"
                        RecentsFilter.SIP -> "SIP Calls"
                    }
                    FilterChip(
                        selected = state.recentsFilter == filter,
                        onClick = { onFilterSelected(filter) },
                        label = { Text(label) }
                    )
                }
            }

            if (!state.hasCallLogPermission) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, TelecomCobalt.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Call Log Permission Needed",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Allow access to view cellular SIM 1 & SIM 2 call history.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onRequestPermissions) {
                            Text("Allow")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val itemsList = state.filteredCallHistory
            if (itemsList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "No recent calls yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Calls made on SIM 1, SIM 2, or SIP will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(itemsList, key = { it.id }) { item ->
                        RecentCallCard(
                            item = item,
                            onCallClick = { onCallItem(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCallCard(
    item: CallHistoryItem,
    onCallClick: () -> Unit
) {
    val isMissed = item.direction == CallDirection.MISSED
    val dirIcon = when (item.direction) {
        CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
    }
    val dirColor = when (item.direction) {
        CallDirection.INCOMING -> SignalEmerald
        CallDirection.OUTGOING -> TelecomCobalt
        CallDirection.MISSED -> CrimsonAlert
    }

    val timeLabel = DateUtils.getRelativeTimeSpanString(
        item.timestampMillis,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS
    ).toString()

    Surface(
        onClick = onCallClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_call_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ContactMonogramAvatar(name = item.displayName, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isMissed) CrimsonAlert else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = item.direction.name,
                        tint = dirColor,
                        modifier = Modifier.size(14.dp)
                    )
                    LineBadgePill(lineType = item.lineType)
                    Text(
                        text = formatCallMeta(timeLabel, item.durationSeconds),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onCallClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call ${item.displayName}",
                    tint = SignalEmerald
                )
            }
        }
    }
}

private fun formatCallMeta(relativeTime: String, durationSeconds: Long): String {
    if (durationSeconds <= 0) return relativeTime
    val mins = durationSeconds / 60
    val secs = durationSeconds % 60
    val durText = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    return "$relativeTime • $durText"
}
