package com.example.dialpad.ui.recents

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dialpad.data.CallDirection
import com.example.dialpad.data.GroupedCallLogItem
import com.example.dialpad.ui.theme.OpenDialGreen
import com.example.dialpad.ui.theme.OpenDialRed

@Composable
fun RecentsScreen(
    calls: List<GroupedCallLogItem>,
    missedOnly: Boolean,
    hasCallLogPermission: Boolean,
    listState: LazyListState = rememberLazyListState(),
    onToggleMissedFilter: (Boolean) -> Unit,
    onCall: (String) -> Unit,
    onOpenNumberInKeypad: (String) -> Unit,
    onRequestPermission: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (!hasCallLogPermission) {
            PermissionEmptyState(
                title = "Call log permission needed",
                subtitle = "Grant call log access to see incoming, outgoing, and missed calls.",
                onRequestPermission = onRequestPermission
            )
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = !missedOnly,
                onClick = { onToggleMissedFilter(false) },
                label = { Text("All calls") },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
            FilterChip(
                selected = missedOnly,
                onClick = { onToggleMissedFilter(true) },
                label = { Text("Missed") },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        val displayedCalls = remember(calls, missedOnly) {
            if (missedOnly) calls.filter { it.isMissed } else calls
        }
        val nowMillis = remember(displayedCalls) { System.currentTimeMillis() }

        if (displayedCalls.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (missedOnly) "No missed calls" else "No recent calls",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = displayedCalls,
                    key = { it.groupKey },
                    contentType = { "recent_call" }
                ) { item ->
                    RecentCallCard(
                        item = item,
                        nowMillis = nowMillis,
                        onCall = {
                            if (item.number.isNotBlank()) onCall(item.number)
                        },
                        onLongOrEdit = {
                            if (item.number.isNotBlank()) onOpenNumberInKeypad(item.number)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentCallCard(
    item: GroupedCallLogItem,
    nowMillis: Long,
    onCall: () -> Unit,
    onLongOrEdit: () -> Unit
) {
    val metaLine = remember(item.groupKey, item.timestampMillis, item.simLabel, item.durationSeconds, nowMillis) {
        buildMetaLine(item, nowMillis)
    }
    val cardColor = MaterialTheme.colorScheme.surface
    val avatarBg = if (item.isMissed) {
        OpenDialRed.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardColor)
            .clickable(enabled = item.number.isNotBlank(), onClick = onCall)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            val letter = item.displayName.firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()
            if (letter != null) {
                Text(
                    text = letter.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.isMissed) OpenDialRed else MaterialTheme.colorScheme.onSurface
                )
            } else {
                Icon(
                    imageVector = directionIcon(item.direction),
                    contentDescription = null,
                    tint = if (item.isMissed) OpenDialRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (item.isMissed) OpenDialRed else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.count > 1) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(${item.count})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = directionIcon(item.direction),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (item.isMissed) {
                        OpenDialRed
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (item.number.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onLongOrEdit),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dialpad,
                    contentDescription = "Edit ${item.number} in keypad",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionEmptyState(
    title: String,
    subtitle: String,
    onRequestPermission: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Grant permission")
            }
        }
    }
}

private fun directionIcon(direction: CallDirection) = when (direction) {
    CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
    CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
    CallDirection.MISSED, CallDirection.REJECTED -> Icons.AutoMirrored.Rounded.CallMissed
    CallDirection.VOICEMAIL -> Icons.Rounded.Voicemail
}

private fun buildMetaLine(item: GroupedCallLogItem, nowMillis: Long): String {
    val relTime = DateUtils.getRelativeTimeSpanString(
        item.timestampMillis,
        nowMillis,
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString()

    return buildString {
        if (!item.simLabel.isNullOrBlank()) {
            append(item.simLabel)
            append(" • ")
        }
        append(relTime)
        if (item.durationSeconds > 0L && !item.isMissed) {
            append(" • ")
            val mins = item.durationSeconds / 60L
            val secs = item.durationSeconds % 60L
            if (mins > 0) {
                append("${mins}m ${secs}s")
            } else {
                append("${secs}s")
            }
        }
    }
}
