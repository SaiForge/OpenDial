package com.example.dialpad.data

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class PermissionStatus(
    val hasPhonePermission: Boolean,
    val hasContactsPermission: Boolean,
    val hasCallLogPermission: Boolean,
    val hasNotificationPermission: Boolean,
    val hasFullScreenIntentPermission: Boolean,
    val hasRecordAudioPermission: Boolean,
    val missingRuntimePermissions: List<String>
) {
    val allCoreGranted: Boolean
        get() = hasPhonePermission &&
            hasContactsPermission &&
            hasCallLogPermission &&
            hasNotificationPermission &&
            hasFullScreenIntentPermission
}

object PermissionsHelper {

    fun allRuntimePermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.RECORD_AUDIO
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        return list.toTypedArray()
    }

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun getStatus(context: Context): PermissionStatus {
        val hasPhone = isGranted(context, Manifest.permission.CALL_PHONE) &&
            isGranted(context, Manifest.permission.READ_PHONE_STATE)
        val hasContacts = isGranted(context, Manifest.permission.READ_CONTACTS)
        val hasCallLog = isGranted(context, Manifest.permission.READ_CALL_LOG)
        val hasRecordAudio = isGranted(context, Manifest.permission.RECORD_AUDIO)
        val hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val hasFullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.canUseFullScreenIntent() ?: true
        } else {
            true
        }

        val missing = allRuntimePermissions().filter { !isGranted(context, it) }

        return PermissionStatus(
            hasPhonePermission = hasPhone,
            hasContactsPermission = hasContacts,
            hasCallLogPermission = hasCallLog,
            hasNotificationPermission = hasNotification,
            hasFullScreenIntentPermission = hasFullScreenIntent,
            hasRecordAudioPermission = hasRecordAudio,
            missingRuntimePermissions = missing
        )
    }

    fun createFullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.fromParts("package", context.packageName, null)
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        }
    }

    fun createAppDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
    }
}
