package com.example.dialpad.ui.keypad

import android.content.ClipData
import android.content.ClipboardManager
import android.media.ToneGenerator
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dialpad.data.T9MatchResult
import com.example.dialpad.data.TelecomHelper
import com.example.dialpad.ui.theme.OpenDialGreen

private data class DialKey(
    val digit: Char,
    val letters: String,
    val longPressChar: Char? = null,
    val tone: Int
)

private val dialRows = listOf(
    listOf(
        DialKey('1', "", null, ToneGenerator.TONE_DTMF_1),
        DialKey('2', "ABC", null, ToneGenerator.TONE_DTMF_2),
        DialKey('3', "DEF", null, ToneGenerator.TONE_DTMF_3)
    ),
    listOf(
        DialKey('4', "GHI", null, ToneGenerator.TONE_DTMF_4),
        DialKey('5', "JKL", null, ToneGenerator.TONE_DTMF_5),
        DialKey('6', "MNO", null, ToneGenerator.TONE_DTMF_6)
    ),
    listOf(
        DialKey('7', "PQRS", null, ToneGenerator.TONE_DTMF_7),
        DialKey('8', "TUV", null, ToneGenerator.TONE_DTMF_8),
        DialKey('9', "WXYZ", null, ToneGenerator.TONE_DTMF_9)
    ),
    listOf(
        DialKey('*', "", null, ToneGenerator.TONE_DTMF_S),
        DialKey('0', "+", '+', ToneGenerator.TONE_DTMF_0),
        DialKey('#', "", null, ToneGenerator.TONE_DTMF_P)
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    dialNumber: String,
    t9Matches: List<T9MatchResult>,
    hasContactsPermission: Boolean,
    lastDialedNumber: String?,
    hasTopBanner: Boolean,
    onPlayTone: (Int) -> Unit,
    onAppendChar: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClearNumber: () -> Unit,
    onSelectNumber: (String) -> Unit,
    onCall: (String) -> Unit,
    onAddContact: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showClipboardMenu by remember { mutableStateOf(false) }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val raw = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        val sanitized = TelecomHelper.sanitizeDialString(raw)
        if (sanitized.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectNumber(sanitized)
        } else {
            onShowMessage("No phone number in clipboard")
        }
    }

    fun copyToClipboard() {
        if (dialNumber.isEmpty()) return
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Phone number", dialNumber))
        onShowMessage("Number copied")
    }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val compactMode = screenHeightDp < 720 || (hasTopBanner && screenHeightDp < 820)

    val keySize: Dp = when {
        screenHeightDp < 660 -> 60.dp
        compactMode -> 68.dp
        else -> 76.dp
    }
    val rowGap: Dp = if (compactMode) 8.dp else 12.dp
    val callButtonSize: Dp = if (compactMode) 62.dp else 68.dp
    val digitFontSize: TextUnit = if (compactMode) 25.sp else 28.sp
    val displayHeight: Dp = if (compactMode) 48.dp else 56.dp
    val callTopSpacing: Dp = if (compactMode) 10.dp else 16.dp
    val padBottomSpacing: Dp = if (compactMode) 8.dp else 14.dp

    val scrollState = rememberScrollState()
    LaunchedEffect(dialNumber) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Bottom
    ) {
        // T9 search results area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (dialNumber.isNotEmpty() && t9Matches.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = t9Matches,
                        key = { "${it.contact.id}_${it.matchedNumber}" },
                        contentType = { "t9_match" }
                    ) { match ->
                        T9MatchRow(
                            match = match,
                            onRowClick = { onSelectNumber(match.matchedNumber) },
                            onCallClick = { onCall(match.matchedNumber) }
                        )
                    }
                }
            } else if (dialNumber.isNotEmpty() && hasContactsPermission) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    TextButton(
                        onClick = { onAddContact(dialNumber) },
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create contact")
                    }
                }
            }
        }

        // Number display + Paste + Backspace
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(displayHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { pasteFromClipboard() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = "Paste number",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(
                        onClick = {
                            if (dialNumber.isEmpty()) {
                                showClipboardMenu = true
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showClipboardMenu = true
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.horizontalScroll(scrollState),
                    contentAlignment = Alignment.Center
                ) {
                    val numberFontSize = when {
                        dialNumber.length <= 11 -> 34.sp
                        dialNumber.length <= 15 -> 28.sp
                        else -> 22.sp
                    }
                    Text(
                        text = dialNumber.ifEmpty { "Enter number" },
                        fontSize = if (dialNumber.isEmpty()) 22.sp else numberFontSize,
                        fontWeight = if (dialNumber.isEmpty()) FontWeight.Normal else FontWeight.Medium,
                        color = if (dialNumber.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                        maxLines = 1
                    )
                }

                DropdownMenu(
                    expanded = showClipboardMenu,
                    onDismissRequest = { showClipboardMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Paste") },
                        leadingIcon = {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                        },
                        onClick = {
                            showClipboardMenu = false
                            pasteFromClipboard()
                        }
                    )
                    if (dialNumber.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Copy") },
                            leadingIcon = {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            },
                            onClick = {
                                showClipboardMenu = false
                                copyToClipboard()
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (dialNumber.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBackspace()
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClearNumber()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Backspace",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(rowGap))

        // 3x4 Number pad
        Column(
            verticalArrangement = Arrangement.spacedBy(rowGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            dialRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { key ->
                        DialPadButton(
                            key = key,
                            size = keySize,
                            digitFontSize = digitFontSize,
                            onTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayTone(key.tone)
                                onAppendChar(key.digit)
                            },
                            onLongPress = if (key.longPressChar != null) {
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onAppendChar(key.longPressChar)
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(callTopSpacing))

        // Green Call button
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val canRecallLast = dialNumber.isBlank() && !lastDialedNumber.isNullOrBlank()
            FilledIconButton(
                onClick = {
                    val target = dialNumber.ifBlank { lastDialedNumber.orEmpty() }
                    if (target.isNotBlank()) {
                        if (dialNumber.isBlank()) {
                            onSelectNumber(target)
                        } else {
                            onCall(target)
                        }
                    }
                },
                modifier = Modifier.size(callButtonSize),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = OpenDialGreen,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = if (canRecallLast) "Fill last dialed number" else "Call",
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(padBottomSpacing))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialPadButton(
    key: DialKey,
    size: Dp,
    digitFontSize: TextUnit,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)?
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "key_scale"
    )

    Surface(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onTap,
                onLongClick = onLongPress
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = key.digit.toString(),
                fontSize = digitFontSize,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (key.letters.isNotEmpty()) {
                Text(
                    text = key.letters,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun T9MatchRow(
    match: T9MatchResult,
    onRowClick: () -> Unit,
    onCallClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onRowClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = match.contact.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = match.contact.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = match.matchedNumber,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledIconButton(
                onClick = onCallClick,
                modifier = Modifier.size(38.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = OpenDialGreen.copy(alpha = 0.16f),
                    contentColor = OpenDialGreen
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call ${match.contact.displayName}",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
