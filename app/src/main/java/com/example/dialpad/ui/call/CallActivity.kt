package com.example.dialpad.ui.call

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dialpad.MainActivity
import com.example.dialpad.OpenDialApp
import com.example.dialpad.data.PermissionsHelper
import com.example.dialpad.ui.theme.OpenDialTheme

class CallActivity : ComponentActivity() {

    private val app: OpenDialApp
        get() = application as OpenDialApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureCallWindow()
        enableEdgeToEdge()

        setContent {
            val settings by app.settingsRepository.settings.collectAsStateWithLifecycle()
            val callState by app.callManager.state.collectAsStateWithLifecycle()
            val recordingState by app.callManager.recordingState.collectAsStateWithLifecycle()

            val recordAudioLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    app.callManager.startRecordingIfPermitted()
                } else {
                    Toast.makeText(
                        this,
                        "Microphone permission is required for call recording",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val isTouchLocked = callState.touchLocked && callState.incomingCall == null

            BackHandler(enabled = isTouchLocked) {
                // Consume back gestures while touch-locked
            }

            LaunchedEffect(callState.hasAnyCall, callState.calls.size) {
                if (!callState.hasAnyCall && callState.calls.isEmpty()) {
                    restoreNormalBrightness()
                    finishAndRemoveTask()
                }
            }

            LaunchedEffect(isTouchLocked) {
                applyTouchLockBrightness(isTouchLocked)
            }

            LaunchedEffect(recordingState.statusMessage) {
                val msg = recordingState.statusMessage ?: return@LaunchedEffect
                Toast.makeText(this@CallActivity, msg, Toast.LENGTH_SHORT).show()
                app.callRecordingManager.clearStatusMessage()
            }

            DisposableEffect(Unit) {
                onDispose {
                    restoreNormalBrightness()
                }
            }

            OpenDialTheme(themeMode = settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val incoming = callState.incomingCall
                    val primary = callState.primaryCall

                    when {
                        incoming != null -> {
                            IncomingCallScreen(
                                call = incoming,
                                onAnswer = { app.callManager.answerIncomingCall() },
                                onReject = { app.callManager.rejectIncomingCall() }
                            )
                        }
                        primary != null -> {
                            ActiveCallScreen(
                                primaryCall = primary,
                                secondaryCall = callState.secondaryCall,
                                audioState = callState.audioState,
                                recordingState = recordingState,
                                onToggleMute = { app.callManager.toggleMute() },
                                onToggleSpeakerOrCycleAudio = {
                                    app.callManager.toggleSpeakerOrCycleAudio()
                                },
                                onSelectAudioRoute = { route, device ->
                                    app.callManager.setAudioRoute(route, device)
                                },
                                onToggleHold = { app.callManager.toggleHoldPrimaryCall() },
                                onAddCall = { openDialerForSecondCall() },
                                onMergeCalls = { app.callManager.mergeCalls() },
                                onSwapCalls = { app.callManager.swapCalls() },
                                onToggleRecord = {
                                    if (recordingState.isRecording) {
                                        app.callManager.toggleRecording()
                                    } else if (PermissionsHelper.isGranted(
                                            this@CallActivity,
                                            Manifest.permission.RECORD_AUDIO
                                        )
                                    ) {
                                        app.callManager.toggleRecording()
                                    } else {
                                        recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onDtmfDigit = { digit -> app.callManager.sendDtmfDigit(digit) },
                                onLockTouch = { app.callManager.setTouchLocked(true) },
                                onEndCall = { app.callManager.endPrimaryCall() }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isTouchLocked,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        TouchLockOverlay(
                            onUnlock = { app.callManager.setTouchLocked(false) }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Always keep screen on during calls; never use PROXIMITY_SCREEN_OFF_WAKE_LOCK.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val locked = app.callManager.state.value.let { it.touchLocked && it.incomingCall == null }
        applyTouchLockBrightness(locked)
    }

    override fun onPause() {
        super.onPause()
        restoreNormalBrightness()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureCallWindow()
    }

    private fun configureCallWindow() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun applyTouchLockBrightness(locked: Boolean) {
        val params = window.attributes
        params.screenBrightness = if (locked) {
            0.01f
        } else {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        window.attributes = params
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun restoreNormalBrightness() {
        val params = window.attributes
        if (params.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = params
        }
    }

    private fun openDialerForSecondCall() {
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        if (keyguardManager != null && keyguardManager.isKeyguardLocked) {
            keyguardManager.requestDismissKeyguard(this, null)
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_DIAL
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    companion object {
        const val EXTRA_WAKE_SCREEN = "extra_wake_screen"
    }
}
