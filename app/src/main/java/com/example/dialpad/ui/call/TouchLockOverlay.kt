package com.example.dialpad.ui.call

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure black touch-blocking overlay for calls.
 * Blocks all normal touches; unlocks only on double-tap and hold for 1 second.
 */
@Composable
fun TouchLockOverlay(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var holdProgress by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                var lastTapUpTime = 0L
                var holdJob: Job? = null

                awaitPointerEventScope {
                    var downTime = 0L
                    var isSecondTapHolding = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }

                        val activePointers = event.changes.count { it.pressed }
                        val anyJustPressed = event.changes.any { it.pressed && !it.previousPressed }
                        val allReleased = activePointers == 0

                        if (anyJustPressed && activePointers == 1) {
                            val now = System.currentTimeMillis()
                            downTime = now

                            if (now - lastTapUpTime <= DOUBLE_TAP_WINDOW_MS) {
                                isSecondTapHolding = true
                                holdJob?.cancel()
                                holdJob = scope.launch {
                                    val start = System.currentTimeMillis()
                                    while (true) {
                                        val elapsed = System.currentTimeMillis() - start
                                        val progress = (elapsed / UNLOCK_HOLD_MS.toFloat()).coerceIn(0f, 1f)
                                        holdProgress = progress
                                        if (elapsed >= UNLOCK_HOLD_MS) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            holdProgress = 0f
                                            onUnlock()
                                            break
                                        }
                                        delay(16L)
                                    }
                                }
                            } else {
                                isSecondTapHolding = false
                                holdProgress = 0f
                            }
                        }

                        if (allReleased) {
                            val releaseTime = System.currentTimeMillis()
                            holdJob?.cancel()
                            holdJob = null
                            holdProgress = 0f

                            if (!isSecondTapHolding && (releaseTime - downTime) <= TAP_MAX_DURATION_MS) {
                                lastTapUpTime = releaseTime
                            } else {
                                lastTapUpTime = 0L
                            }
                            isSecondTapHolding = false
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
                if (holdProgress > 0f) {
                    CircularProgressIndicator(
                        progress = { holdProgress },
                        modifier = Modifier.size(80.dp),
                        color = Color(0xFF7A7A7A),
                        trackColor = Color(0xFF1F1F1F),
                        strokeWidth = 3.dp
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Touch locked",
                    tint = Color(0xFF424242),
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Touch locked\nDouble-tap and hold 1s to unlock",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF424242),
                textAlign = TextAlign.Center
            )
        }
    }
}

private const val TAP_MAX_DURATION_MS = 350L
private const val DOUBLE_TAP_WINDOW_MS = 450L
private const val UNLOCK_HOLD_MS = 1000L
