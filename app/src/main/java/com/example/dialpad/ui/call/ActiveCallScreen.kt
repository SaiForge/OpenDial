package com.example.dialpad.ui.call

import android.bluetooth.BluetoothDevice
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dialpad.telecom.CallAudioUiState
import com.example.dialpad.telecom.CallUiItem
import com.example.dialpad.telecom.RecordingUiState
import kotlinx.coroutines.delay
import java.util.Locale

private val IosEndRed = Color(0xFFFF3B30)
private val IosGlass = Color.White.copy(alpha = 0.14f)
private val IosGlassSubtle = Color.White.copy(alpha = 0.09f)

@Composable
fun ActiveCallScreen(
    primaryCall: CallUiItem,
    secondaryCall: CallUiItem?,
    audioState: CallAudioUiState,
    recordingState: RecordingUiState,
    onToggleMute: () -> Unit,
    onToggleSpeakerOrCycleAudio: () -> Unit,
    onSelectAudioRoute: (Int, BluetoothDevice?) -> Unit,
    onToggleHold: () -> Unit,
    onAddCall: () -> Unit,
    onMergeCalls: () -> Unit,
    onSwapCalls: () -> Unit,
    onToggleRecord: () -> Unit,
    onDtmfDigit: (Char) -> Unit,
    onLockTouch: () -> Unit,
    onEndCall: () -> Unit
) {
    var showKeypad by remember { mutableStateOf(false) }
    var showAudioPicker by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val compactHeight = screenHeightDp < 700

    LaunchedEffect(primaryCall.id, primaryCall.state, primaryCall.connectTimeMillis) {
        while (primaryCall.state == Call.STATE_ACTIVE && primaryCall.connectTimeMillis > 0L) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    if (showAudioPicker) {
        AudioRouteDialog(
            audioState = audioState,
            onSelectRoute = { route, device ->
                onSelectAudioRoute(route, device)
                showAudioPicker = false
            },
            onDismiss = { showAudioPicker = false }
        )
    }

    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1D2637),
            Color(0xFF0E131D),
            Color(0xFF07090D)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = if (compactHeight) 14.dp else 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // iPhone-style top header: timer/status, recording badge, caller name & number
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compactHeight) 8.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val statusText = formatCallStatus(primaryCall, nowMillis)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!primaryCall.simLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = IosGlassSubtle
                    ) {
                        Text(
                            text = primaryCall.simLabel,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                Text(
                    text = statusText,
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.78f),
                        fontFeatureSettings = "tnum"
                    )
                )

                if (recordingState.isRecording) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = IosEndRed.copy(alpha = 0.24f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(IosEndRed)
                            )
                            Text(
                                text = "REC ${formatSeconds(recordingState.durationSeconds)}",
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }
            }

            if (!showKeypad) {
                Spacer(modifier = Modifier.height(if (compactHeight) 10.dp else 16.dp))
                Text(
                    text = primaryCall.displayName,
                    fontSize = if (compactHeight) 30.sp else 34.sp,
                    lineHeight = if (compactHeight) 36.sp else 40.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (primaryCall.number.isNotBlank() && primaryCall.number != primaryCall.displayName) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = primaryCall.number,
                        fontSize = 16.sp,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }

            if (secondaryCall != null) {
                Spacer(modifier = Modifier.height(12.dp))
                SecondaryCallBanner(
                    call = secondaryCall,
                    canMerge = primaryCall.canMerge || secondaryCall.canMerge,
                    onSwap = onSwapCalls,
                    onMerge = onMergeCalls
                )
            }
        }

        // Middle area: either spacious iOS breathing room OR iOS-style DTMF keypad
        if (showKeypad) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = primaryCall.dtmfDigits.ifEmpty { " " },
                    style = TextStyle(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color.White,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))
                IosDtmfPad(
                    keySize = if (compactHeight) 60.dp else 70.dp,
                    onDigit = onDtmfDigit
                )
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Bottom iPhone circular control grid + Lock touch + End Call
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (compactHeight) 8.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 14.dp else 20.dp)
        ) {
            if (!showKeypad) {
                val buttonSize = if (compactHeight) 64.dp else 72.dp
                Column(verticalArrangement = Arrangement.spacedBy(if (compactHeight) 14.dp else 18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        val audioIcon = when {
                            audioState.isBluetoothOn -> Icons.Rounded.BluetoothAudio
                            audioState.isSpeakerOn -> Icons.AutoMirrored.Rounded.VolumeUp
                            audioState.isWiredHeadsetOn -> Icons.Rounded.Headset
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        }
                        val audioLabel = when {
                            audioState.isBluetoothOn -> audioState.activeBluetoothName ?: "bluetooth"
                            audioState.isSpeakerOn -> "speaker"
                            audioState.isWiredHeadsetOn -> "headset"
                            else -> "speaker"
                        }
                        IosCallActionButton(
                            icon = audioIcon,
                            label = audioLabel,
                            size = buttonSize,
                            active = audioState.isSpeakerOn || audioState.isBluetoothOn,
                            onClick = {
                                if (audioState.hasBluetoothAvailable) {
                                    showAudioPicker = true
                                } else {
                                    onToggleSpeakerOrCycleAudio()
                                }
                            }
                        )
                        IosCallActionButton(
                            icon = if (audioState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = "mute",
                            size = buttonSize,
                            active = audioState.isMuted,
                            onClick = onToggleMute
                        )
                        IosCallActionButton(
                            icon = Icons.Rounded.Dialpad,
                            label = "keypad",
                            size = buttonSize,
                            active = false,
                            onClick = { showKeypad = true }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IosCallActionButton(
                            icon = if (recordingState.isRecording) {
                                Icons.Rounded.Stop
                            } else {
                                Icons.Rounded.FiberManualRecord
                            },
                            label = if (recordingState.isRecording) "stop rec" else "record",
                            size = buttonSize,
                            active = recordingState.isRecording,
                            activeTint = IosEndRed,
                            activeIconTint = Color.White,
                            onClick = onToggleRecord
                        )
                        IosCallActionButton(
                            icon = Icons.Rounded.AddIcCall,
                            label = "add call",
                            size = buttonSize,
                            active = false,
                            onClick = onAddCall
                        )
                        val isOnHold = primaryCall.state == Call.STATE_HOLDING
                        when {
                            primaryCall.canMerge -> {
                                IosCallActionButton(
                                    icon = Icons.AutoMirrored.Rounded.CallMerge,
                                    label = "merge",
                                    size = buttonSize,
                                    active = false,
                                    onClick = onMergeCalls
                                )
                            }
                            secondaryCall != null && primaryCall.canSwap -> {
                                IosCallActionButton(
                                    icon = Icons.Rounded.SwapCalls,
                                    label = "swap",
                                    size = buttonSize,
                                    active = false,
                                    onClick = onSwapCalls
                                )
                            }
                            else -> {
                                IosCallActionButton(
                                    icon = if (isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    label = if (isOnHold) "resume" else "hold",
                                    size = buttonSize,
                                    active = isOnHold,
                                    enabled = primaryCall.canHold || isOnHold,
                                    onClick = onToggleHold
                                )
                            }
                        }
                    }
                }

                // Touch Lock pill for OnePlus Nord 2 broken proximity sensor
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onLockTouch),
                    shape = RoundedCornerShape(50),
                    color = IosGlass
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Lock touch",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom End Call row (with "Hide" button on the right in Keypad mode, just like iPhone)
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                FilledIconButton(
                    onClick = onEndCall,
                    modifier = Modifier.size(if (compactHeight) 68.dp else 74.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = IosEndRed,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "End call",
                        modifier = Modifier.size(30.dp)
                    )
                }

                if (showKeypad) {
                    TextButton(
                        onClick = { showKeypad = false },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = "Hide",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosCallActionButton(
    icon: ImageVector,
    label: String,
    size: Dp,
    active: Boolean,
    enabled: Boolean = true,
    activeTint: Color = Color.White,
    activeIconTint: Color = Color(0xFF111315),
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(86.dp)
    ) {
        val containerColor = when {
            !enabled -> IosGlassSubtle.copy(alpha = 0.05f)
            active -> activeTint
            else -> IosGlass
        }
        val contentColor = when {
            !enabled -> Color.White.copy(alpha = 0.35f)
            active -> activeIconTint
            else -> Color.White
        }

        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(size),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = containerColor,
                disabledContentColor = contentColor
            )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.35f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SecondaryCallBanner(
    call: CallUiItem,
    canMerge: Boolean,
    onSwap: () -> Unit,
    onMerge: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = IosGlass
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = call.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (call.state == Call.STATE_HOLDING) "On hold" else "Second call",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onSwap),
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = "Swap",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                if (canMerge) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onMerge),
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "Merge",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosDtmfPad(
    keySize: Dp,
    onDigit: (Char) -> Unit
) {
    val rows = listOf(
        listOf('1' to "", '2' to "ABC", '3' to "DEF"),
        listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
        listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
        listOf('*' to "", '0' to "+", '#' to "")
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { (digit, letters) ->
                    Surface(
                        modifier = Modifier
                            .size(keySize)
                            .clip(CircleShape)
                            .clickable { onDigit(digit) },
                        shape = CircleShape,
                        color = IosGlass
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = digit.toString(),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White
                            )
                            if (letters.isNotEmpty()) {
                                Text(
                                    text = letters,
                                    fontSize = 9.sp,
                                    letterSpacing = 1.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioRouteDialog(
    audioState: CallAudioUiState,
    onSelectRoute: (Int, BluetoothDevice?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Audio output") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val earpieceRoute = if ((audioState.supportedRouteMask and CallAudioState.ROUTE_WIRED_HEADSET) != 0) {
                    CallAudioState.ROUTE_WIRED_HEADSET
                } else {
                    CallAudioState.ROUTE_EARPIECE
                }
                val earpieceLabel = if (earpieceRoute == CallAudioState.ROUTE_WIRED_HEADSET) {
                    "Wired headset"
                } else {
                    "Phone earpiece"
                }
                AudioRouteOption(
                    icon = if (earpieceRoute == CallAudioState.ROUTE_WIRED_HEADSET) {
                        Icons.Rounded.Headset
                    } else {
                        Icons.Rounded.PhoneInTalk
                    },
                    label = earpieceLabel,
                    selected = !audioState.isSpeakerOn && !audioState.isBluetoothOn,
                    onClick = { onSelectRoute(earpieceRoute, null) }
                )
                AudioRouteOption(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "Speaker",
                    selected = audioState.isSpeakerOn,
                    onClick = { onSelectRoute(CallAudioState.ROUTE_SPEAKER, null) }
                )
                audioState.bluetoothDevices.forEach { bt ->
                    AudioRouteOption(
                        icon = Icons.Rounded.BluetoothAudio,
                        label = bt.name,
                        selected = audioState.isBluetoothOn && audioState.activeBluetoothName == bt.name,
                        onClick = { onSelectRoute(CallAudioState.ROUTE_BLUETOOTH, bt.device) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun AudioRouteOption(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Spacer(modifier = Modifier.width(12.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun formatCallStatus(call: CallUiItem, nowMillis: Long): String {
    return when (call.state) {
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "calling…"
        Call.STATE_SELECT_PHONE_ACCOUNT -> "connecting…"
        Call.STATE_HOLDING -> "on hold"
        Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "call ended"
        Call.STATE_ACTIVE -> {
            if (call.connectTimeMillis <= 0L) {
                "connected"
            } else {
                val totalSeconds = ((nowMillis - call.connectTimeMillis).coerceAtLeast(0L)) / 1000L
                formatSeconds(totalSeconds)
            }
        }
        else -> "calling…"
    }
}

private fun formatSeconds(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
