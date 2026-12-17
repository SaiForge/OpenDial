package com.example.dialpad.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.example.dialpad.OpenDialApp
import com.example.dialpad.ui.call.CallActivity

class OpenDialInCallService : InCallService() {

    private val app: OpenDialApp
        get() = application as OpenDialApp

    override fun onCreate() {
        super.onCreate()
        app.callManager.attachService(this)
    }

    override fun onDestroy() {
        app.callManager.detachService(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        app.callManager.onCallAdded(call)
        launchCallScreen()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        app.callManager.onCallRemoved(call)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        app.callManager.updateAudioState(audioState)
    }

    private fun launchCallScreen() {
        val intent = Intent(this, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(CallActivity.EXTRA_WAKE_SCREEN, true)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            // Full-screen notification intent serves as the lock-screen/background fallback
        }
    }
}
