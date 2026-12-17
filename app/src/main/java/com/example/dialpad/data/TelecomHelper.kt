package com.example.dialpad.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable

@Immutable
data class SimAccount(
    val handle: PhoneAccountHandle,
    val id: String,
    val label: String,
    val slotIndex: Int
)

sealed interface CallPlacementResult {
    data object Placed : CallPlacementResult
    data class NeedsSimSelection(
        val number: String,
        val simAccounts: List<SimAccount>
    ) : CallPlacementResult
    data class Failed(val message: String) : CallPlacementResult
}

object TelecomHelper {

    fun isDefaultDialer(context: Context): Boolean {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            return roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        }
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        return telecomManager?.defaultDialerPackage == context.packageName
    }

    fun createRequestDefaultDialerIntent(context: Context): Intent? {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            return roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        }
        return Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
            putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
        }
    }

    @SuppressLint("MissingPermission")
    fun getAvailableSimAccounts(context: Context): List<SimAccount> {
        if (!PermissionsHelper.isGranted(context, Manifest.permission.READ_PHONE_STATE)) {
            return emptyList()
        }
        val telecomManager = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)

        return try {
            val handles = telecomManager.callCapablePhoneAccounts
            val activeSubs = try {
                subscriptionManager?.activeSubscriptionInfoList.orEmpty()
            } catch (_: SecurityException) {
                emptyList()
            }

            handles.mapIndexed { index, handle ->
                val account = try {
                    telecomManager.getPhoneAccount(handle)
                } catch (_: SecurityException) {
                    null
                }
                val matchingSub = activeSubs.firstOrNull { sub ->
                    handle.id.contains(sub.subscriptionId.toString()) ||
                        (sub.iccId != null && handle.id.contains(sub.iccId))
                }
                val slotIndex = matchingSub?.simSlotIndex ?: index
                val rawLabel = account?.label?.toString()?.takeIf { it.isNotBlank() }
                    ?: matchingSub?.carrierName?.toString()?.takeIf { it.isNotBlank() }
                    ?: "SIM ${slotIndex + 1}"

                SimAccount(
                    handle = handle,
                    id = handle.id,
                    label = rawLabel,
                    slotIndex = slotIndex
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    fun isEmergencyNumber(context: Context, rawNumber: String): Boolean {
        val number = sanitizeDialString(rawNumber)
        if (number.isBlank()) return false
        return try {
            val telephony = context.getSystemService(TelephonyManager::class.java)
            telephony?.isEmergencyNumber(number) ?: PhoneNumberUtils.isEmergencyNumber(number)
        } catch (_: Exception) {
            @Suppress("DEPRECATION")
            PhoneNumberUtils.isEmergencyNumber(number)
        }
    }

    fun attemptCall(
        context: Context,
        rawNumber: String,
        defaultSimAccountId: String?,
        explicitSimHandle: PhoneAccountHandle? = null
    ): CallPlacementResult {
        val cleanNumber = sanitizeDialString(rawNumber)
        if (cleanNumber.isBlank()) {
            return CallPlacementResult.Failed("Enter a phone number")
        }

        val isEmergency = isEmergencyNumber(context, cleanNumber)
        if (isEmergency) {
            return placeCallDirectly(context, cleanNumber, explicitSimHandle)
        }

        if (explicitSimHandle != null) {
            return placeCallDirectly(context, cleanNumber, explicitSimHandle)
        }

        val simAccounts = getAvailableSimAccounts(context)
        if (simAccounts.size > 1) {
            val remembered = defaultSimAccountId?.let { id ->
                simAccounts.firstOrNull { it.id == id }
            }
            return if (remembered != null) {
                placeCallDirectly(context, cleanNumber, remembered.handle)
            } else {
                CallPlacementResult.NeedsSimSelection(cleanNumber, simAccounts)
            }
        }

        return placeCallDirectly(context, cleanNumber, simAccounts.firstOrNull()?.handle)
    }

    @SuppressLint("MissingPermission")
    fun placeCallDirectly(
        context: Context,
        rawNumber: String,
        accountHandle: PhoneAccountHandle?
    ): CallPlacementResult {
        val cleanNumber = sanitizeDialString(rawNumber)
        if (cleanNumber.isBlank()) {
            return CallPlacementResult.Failed("Enter a phone number")
        }

        val uri = Uri.fromParts("tel", cleanNumber, null)
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        val hasCallPermission = PermissionsHelper.isGranted(context, Manifest.permission.CALL_PHONE)
        val isEmergency = isEmergencyNumber(context, cleanNumber)

        if (telecomManager != null && (hasCallPermission || isDefaultDialer(context) || isEmergency)) {
            return try {
                val extras = Bundle().apply {
                    if (accountHandle != null) {
                        putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
                    }
                }
                telecomManager.placeCall(uri, extras)
                CallPlacementResult.Placed
            } catch (_: SecurityException) {
                fallbackDialIntent(context, uri, isEmergency)
            } catch (e: Exception) {
                CallPlacementResult.Failed(e.localizedMessage ?: "Unable to place call")
            }
        }

        return fallbackDialIntent(context, uri, isEmergency)
    }

    private fun fallbackDialIntent(
        context: Context,
        uri: Uri,
        isEmergency: Boolean
    ): CallPlacementResult {
        return try {
            val action = if (isEmergency) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            CallPlacementResult.Placed
        } catch (_: SecurityException) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_DIAL, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                CallPlacementResult.Placed
            } catch (e: Exception) {
                CallPlacementResult.Failed(e.localizedMessage ?: "Call permission required")
            }
        } catch (e: Exception) {
            CallPlacementResult.Failed(e.localizedMessage ?: "Unable to place call")
        }
    }

    fun sanitizeDialString(raw: String): String {
        return buildString {
            raw.forEach { ch ->
                if (ch.isDigit() || ch == '+' || ch == '*' || ch == '#' || ch == ',' || ch == ';') {
                    append(ch)
                }
            }
        }
    }

    fun extractNumberFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val action = intent.action
        if (action == Intent.ACTION_DIAL || action == Intent.ACTION_VIEW) {
            val data = intent.data ?: return ""
            if (data.scheme == "tel") {
                return sanitizeDialString(data.schemeSpecificPart.orEmpty())
            }
        }
        return null
    }
}
