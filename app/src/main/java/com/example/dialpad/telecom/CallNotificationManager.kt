package com.example.dialpad.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import androidx.core.app.NotificationCompat
import com.example.dialpad.R
import com.example.dialpad.data.PermissionsHelper
import com.example.dialpad.ui.call.CallActivity

class CallNotificationManager(private val context: Context) {

    private val notificationManager: NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    init {
        ensureChannels()
    }

    private fun ensureChannels() {
        val incomingChannel = NotificationChannel(
            CHANNEL_INCOMING_CALL,
            "Incoming calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen alerts for incoming phone calls"
            // Let system Telecom play the ringtone without duplicating notification sound
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL,
            "Ongoing calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Active and held phone call controls"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        notificationManager.createNotificationChannel(incomingChannel)
        notificationManager.createNotificationChannel(ongoingChannel)
    }

    @SuppressLint("MissingPermission")
    fun updateCallNotification(call: CallUiItem?) {
        if (call == null) {
            clearNotifications()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionsHelper.isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            return
        }

        val notification = when (call.state) {
            Call.STATE_RINGING -> buildIncomingNotification(call)
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> {
                clearNotifications()
                return
            }
            else -> buildOngoingNotification(call)
        }

        try {
            notificationManager.notify(NOTIFICATION_ID_CALL, notification)
        } catch (_: Exception) {
            // Never crash active call handling if OEM notification policy rejects notify
        }
    }

    fun clearNotifications() {
        notificationManager.cancel(NOTIFICATION_ID_CALL)
    }

    private fun buildIncomingNotification(call: CallUiItem): Notification {
        val fullScreenIntent = createCallActivityPendingIntent(wakeScreen = true)
        val answerIntent = createActionPendingIntent(CallActionReceiver.ACTION_ANSWER, 101)
        val rejectIntent = createActionPendingIntent(CallActionReceiver.ACTION_REJECT, 102)

        val callerLabel = call.displayName.ifBlank {
            call.number.ifBlank { "Unknown caller" }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val person = Person.Builder()
                .setName(callerLabel)
                .setImportant(true)
                .build()

            val style = Notification.CallStyle.forIncomingCall(person, rejectIntent, answerIntent)
            return Notification.Builder(context, CHANNEL_INCOMING_CALL)
                .setSmallIcon(R.drawable.ic_notification_call)
                .setContentTitle(callerLabel)
                .setContentText(
                    buildString {
                        append("Incoming call")
                        if (!call.simLabel.isNullOrBlank()) {
                            append(" • ${call.simLabel}")
                        }
                    }
                )
                .setStyle(style)
                .setCategory(Notification.CATEGORY_CALL)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fullScreenIntent)
                .setFullScreenIntent(fullScreenIntent, true)
                .build()
        }

        return NotificationCompat.Builder(context, CHANNEL_INCOMING_CALL)
            .setSmallIcon(R.drawable.ic_notification_call)
            .setContentTitle(callerLabel)
            .setContentText(
                if (call.number.isNotBlank() && call.number != callerLabel) {
                    "Incoming call • ${call.number}"
                } else {
                    "Incoming call"
                }
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenIntent)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(0, "Reject", rejectIntent)
            .addAction(0, "Answer", answerIntent)
            .build()
    }

    private fun buildOngoingNotification(call: CallUiItem): Notification {
        val contentIntent = createCallActivityPendingIntent(wakeScreen = false)
        val hangupIntent = createActionPendingIntent(CallActionReceiver.ACTION_HANGUP, 103)

        val callerLabel = call.displayName.ifBlank {
            call.number.ifBlank { "Ongoing call" }
        }
        val stateText = when (call.state) {
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
            Call.STATE_HOLDING -> "On hold"
            else -> "Ongoing call"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val person = Person.Builder()
                .setName(callerLabel)
                .setImportant(true)
                .build()

            val style = Notification.CallStyle.forOngoingCall(person, hangupIntent)
            return Notification.Builder(context, CHANNEL_ONGOING_CALL)
                .setSmallIcon(R.drawable.ic_notification_call)
                .setContentTitle(callerLabel)
                .setContentText(stateText)
                .setStyle(style)
                .setCategory(Notification.CATEGORY_CALL)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setUsesChronometer(call.state == Call.STATE_ACTIVE && call.connectTimeMillis > 0L)
                .apply {
                    if (call.state == Call.STATE_ACTIVE && call.connectTimeMillis > 0L) {
                        setWhen(call.connectTimeMillis)
                    }
                }
                .setContentIntent(contentIntent)
                .build()
        }

        return NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL)
            .setSmallIcon(R.drawable.ic_notification_call)
            .setContentTitle(callerLabel)
            .setContentText(stateText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(0, "End call", hangupIntent)
            .build()
    }

    private fun createCallActivityPendingIntent(wakeScreen: Boolean): PendingIntent {
        val intent = Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(CallActivity.EXTRA_WAKE_SCREEN, wakeScreen)
        }
        return PendingIntent.getActivity(
            context,
            if (wakeScreen) 201 else 202,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val CHANNEL_INCOMING_CALL = "opendial_incoming_call"
        private const val CHANNEL_ONGOING_CALL = "opendial_ongoing_call"
        private const val NOTIFICATION_ID_CALL = 4100
    }
}
