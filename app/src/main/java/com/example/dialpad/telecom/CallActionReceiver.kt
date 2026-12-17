package com.example.dialpad.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.dialpad.OpenDialApp

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? OpenDialApp ?: return
        val callManager = app.callManager

        when (intent?.action) {
            ACTION_ANSWER -> callManager.answerIncomingCall()
            ACTION_REJECT -> callManager.rejectIncomingCall()
            ACTION_HANGUP -> callManager.endPrimaryCall()
        }
    }

    companion object {
        const val ACTION_ANSWER = "com.example.dialpad.ACTION_ANSWER_CALL"
        const val ACTION_REJECT = "com.example.dialpad.ACTION_REJECT_CALL"
        const val ACTION_HANGUP = "com.example.dialpad.ACTION_HANGUP_CALL"
    }
}
