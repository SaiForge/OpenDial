package com.example.dialpad.telecom

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import com.example.dialpad.data.PermissionsHelper
import com.example.dialpad.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class CallManager(
    private val context: Context,
    private val notificationManager: CallNotificationManager,
    private val settingsRepository: SettingsRepository,
    private val recordingManager: CallRecordingManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var inCallService: InCallService? = null
    private val trackedCalls = linkedMapOf<String, Call>()
    private val callbacks = mutableMapOf<String, Call.Callback>()
    private val dtmfHistory = mutableMapOf<String, String>()
    private val autoLockedCallIds = mutableSetOf<String>()
    private val autoRecordedCallIds = mutableSetOf<String>()
    private var autoLockJob: Job? = null
    private val contactCache = ConcurrentHashMap<String, ContactMatch>()

    private val _state = MutableStateFlow(CallScreenState())
    val state: StateFlow<CallScreenState> = _state.asStateFlow()
    val recordingState: StateFlow<RecordingUiState> = recordingManager.state

    private data class ContactMatch(
        val name: String?,
        val photoUri: String?
    )

    fun attachService(service: InCallService) {
        inCallService = service
        @Suppress("DEPRECATION")
        updateAudioState(service.callAudioState)
    }

    fun detachService(service: InCallService) {
        if (inCallService === service) {
            inCallService = null
        }
    }

    fun onCallAdded(call: Call) {
        val id = callId(call)
        trackedCalls[id] = call

        // Requirement: Remove touch lock overlay when a new call arrives
        autoLockJob?.cancel()
        _state.update { it.copy(touchLocked = false) }

        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                refreshState()
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                refreshState()
            }

            override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: List<Call>) {
                refreshState()
            }

            override fun onCallDestroyed(call: Call) {
                onCallRemoved(call)
            }
        }
        callbacks[id] = callback
        call.registerCallback(callback)

        val number = extractNumber(call)
        if (number.isNotBlank() && !contactCache.containsKey(number)) {
            lookupContactAsync(number)
        }

        refreshState()
    }

    fun onCallRemoved(call: Call) {
        val id = callId(call)
        callbacks.remove(id)?.let { call.unregisterCallback(it) }
        trackedCalls.remove(id)
        dtmfHistory.remove(id)
        autoLockedCallIds.remove(id)
        autoRecordedCallIds.remove(id)

        if (trackedCalls.isEmpty()) {
            autoLockJob?.cancel()
            recordingManager.stopRecording()
            _state.update { it.copy(touchLocked = false) }
        }
        refreshState()
    }

    fun toggleRecording(): Boolean {
        if (recordingManager.state.value.isRecording) {
            recordingManager.stopRecording()
            return false
        }
        val primary = _state.value.primaryCall ?: return false
        val label = primary.displayName.ifBlank { primary.number.ifBlank { "Call" } }
        return recordingManager.startRecording(label)
    }

    fun startRecordingIfPermitted() {
        if (recordingManager.state.value.isRecording) return
        val primary = _state.value.primaryCall ?: return
        val label = primary.displayName.ifBlank { primary.number.ifBlank { "Call" } }
        recordingManager.startRecording(label)
    }

    @Suppress("DEPRECATION")
    fun updateAudioState(audioState: CallAudioState?) {
        if (audioState == null) return
        val btDevices = audioState.supportedBluetoothDevices.orEmpty().map { device ->
            BluetoothDeviceInfo(
                address = device.address.orEmpty(),
                name = safeBluetoothName(device),
                device = device
            )
        }
        val activeBtName = audioState.activeBluetoothDevice?.let { safeBluetoothName(it) }

        _state.update {
            it.copy(
                audioState = CallAudioUiState(
                    isMuted = audioState.isMuted,
                    route = audioState.route,
                    supportedRouteMask = audioState.supportedRouteMask,
                    bluetoothDevices = btDevices,
                    activeBluetoothName = activeBtName
                )
            )
        }
    }

    fun setTouchLocked(locked: Boolean) {
        if (!_state.value.hasAnyCall && locked) return
        _state.update { it.copy(touchLocked = locked) }
    }

    fun answerIncomingCall() {
        val incoming = findIncomingCall() ?: return
        incoming.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectIncomingCall() {
        val incoming = findIncomingCall() ?: return
        incoming.reject(false, null)
    }

    fun endPrimaryCall() {
        val target = findPrimaryCall() ?: findIncomingCall() ?: return
        if (compatState(target) == Call.STATE_RINGING) {
            target.reject(false, null)
        } else {
            target.disconnect()
        }
    }

    fun toggleHoldPrimaryCall() {
        val call = findPrimaryCall() ?: return
        when (compatState(call)) {
            Call.STATE_HOLDING -> call.unhold()
            Call.STATE_ACTIVE -> call.hold()
        }
    }

    fun toggleMute() {
        val service = inCallService ?: return
        val nextMuted = !_state.value.audioState.isMuted
        service.setMuted(nextMuted)
    }

    @Suppress("DEPRECATION")
    fun setAudioRoute(route: Int, bluetoothDevice: BluetoothDevice? = null) {
        val service = inCallService ?: return
        if (route == CallAudioState.ROUTE_BLUETOOTH && bluetoothDevice != null) {
            service.requestBluetoothAudio(bluetoothDevice)
        } else {
            service.setAudioRoute(route)
        }
    }

    @Suppress("DEPRECATION")
    fun toggleSpeakerOrCycleAudio() {
        val audio = _state.value.audioState
        if (audio.isSpeakerOn) {
            val targetRoute = when {
                (audio.supportedRouteMask and CallAudioState.ROUTE_WIRED_HEADSET) != 0 ->
                    CallAudioState.ROUTE_WIRED_HEADSET
                else -> CallAudioState.ROUTE_EARPIECE
            }
            setAudioRoute(targetRoute)
        } else {
            setAudioRoute(CallAudioState.ROUTE_SPEAKER)
        }
    }

    fun mergeCalls() {
        val calls = trackedCalls.values.toList()
        val conferenceCapable = calls.firstOrNull {
            it.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)
        }
        if (conferenceCapable != null) {
            conferenceCapable.mergeConference()
            return
        }
        val active = calls.firstOrNull { compatState(it) == Call.STATE_ACTIVE }
        val conferenceable = active?.conferenceableCalls?.firstOrNull()
            ?: calls.firstOrNull { it.conferenceableCalls.isNotEmpty() }?.conferenceableCalls?.firstOrNull()
        val base = if (active?.conferenceableCalls?.isNotEmpty() == true) {
            active
        } else {
            calls.firstOrNull { it.conferenceableCalls.isNotEmpty() }
        }
        if (base != null && conferenceable != null) {
            base.conference(conferenceable)
        }
    }

    fun swapCalls() {
        val calls = trackedCalls.values.toList()
        val swappable = calls.firstOrNull {
            it.details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE)
        }
        if (swappable != null) {
            swappable.swapConference()
            return
        }
        val active = calls.firstOrNull { compatState(it) == Call.STATE_ACTIVE }
        val holding = calls.firstOrNull { compatState(it) == Call.STATE_HOLDING }
        if (active != null && holding != null) {
            holding.unhold()
        } else {
            holding?.unhold() ?: active?.hold()
        }
    }

    fun sendDtmfDigit(digit: Char) {
        val call = findPrimaryCall() ?: return
        val id = callId(call)
        dtmfHistory[id] = (dtmfHistory[id].orEmpty() + digit).takeLast(32)
        refreshState()

        call.playDtmfTone(digit)
        scope.launch {
            delay(180)
            try {
                call.stopDtmfTone()
            } catch (_: Exception) {
                // Ignore if call ended before tone stopped
            }
        }
    }

    private fun refreshState() {
        val allCalls = trackedCalls.values.toList()
        val uiItems = allCalls.map { toUiItem(it, allCalls.size) }

        val incoming = uiItems.firstOrNull { it.state == Call.STATE_RINGING }
        val primary = uiItems.firstOrNull {
            it.state == Call.STATE_ACTIVE ||
                it.state == Call.STATE_DIALING ||
                it.state == Call.STATE_CONNECTING ||
                it.state == Call.STATE_SELECT_PHONE_ACCOUNT
        } ?: uiItems.firstOrNull { it.state == Call.STATE_HOLDING }
            ?: uiItems.firstOrNull { it.state != Call.STATE_RINGING }

        val secondary = uiItems.firstOrNull { item ->
            item.id != primary?.id && item.id != incoming?.id
        }

        val hasAny = uiItems.any {
            it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING
        }

        val newState = _state.value.copy(
            calls = uiItems,
            primaryCall = primary,
            secondaryCall = secondary,
            incomingCall = incoming,
            touchLocked = if (hasAny) _state.value.touchLocked else false,
            hasAnyCall = hasAny
        )
        _state.value = newState

        val notifyTarget = incoming ?: primary
        notificationManager.updateCallNotification(notifyTarget)
        scheduleAutoTouchLockIfNeeded(incoming = incoming, primary = primary, hasAny = hasAny)
        triggerAutoRecordIfNeeded(incoming = incoming, primary = primary)
    }

    private fun triggerAutoRecordIfNeeded(
        incoming: CallUiItem?,
        primary: CallUiItem?
    ) {
        if (incoming != null || primary == null || primary.state != Call.STATE_ACTIVE) return
        if (!settingsRepository.settings.value.autoRecordCalls) return
        if (autoRecordedCallIds.contains(primary.id)) return
        if (!PermissionsHelper.isGranted(context, Manifest.permission.RECORD_AUDIO)) return

        autoRecordedCallIds.add(primary.id)
        val label = primary.displayName.ifBlank { primary.number.ifBlank { "Call" } }
        recordingManager.startRecording(label)
    }

    private fun scheduleAutoTouchLockIfNeeded(
        incoming: CallUiItem?,
        primary: CallUiItem?,
        hasAny: Boolean
    ) {
        if (!hasAny || incoming != null || primary == null || primary.state != Call.STATE_ACTIVE) {
            if (!hasAny || incoming != null) {
                autoLockJob?.cancel()
            }
            return
        }
        if (!settingsRepository.settings.value.autoTouchLockEnabled) {
            autoLockJob?.cancel()
            return
        }
        if (_state.value.touchLocked || autoLockedCallIds.contains(primary.id)) {
            return
        }
        autoLockJob?.cancel()
        val targetCallId = primary.id
        autoLockJob = scope.launch {
            delay(5000L)
            val current = _state.value
            val stillActive = current.primaryCall?.id == targetCallId &&
                current.primaryCall.state == Call.STATE_ACTIVE &&
                current.incomingCall == null &&
                settingsRepository.settings.value.autoTouchLockEnabled
            if (stillActive) {
                autoLockedCallIds.add(targetCallId)
                _state.update { it.copy(touchLocked = true) }
            }
        }
    }

    private fun toUiItem(call: Call, totalCalls: Int): CallUiItem {
        val id = callId(call)
        val details = call.details
        val state = compatState(call)
        val isConference = details.hasProperty(Call.Details.PROPERTY_CONFERENCE)
        val number = if (isConference) "" else extractNumber(call)
        val cachedContact = if (number.isNotBlank()) contactCache[number] else null

        val contactName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            details.contactDisplayName?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val systemName = contactName ?: details.callerDisplayName?.takeIf { it.isNotBlank() }

        val displayName = when {
            isConference -> "Conference call"
            !cachedContact?.name.isNullOrBlank() -> cachedContact!!.name!!
            !systemName.isNullOrBlank() -> systemName
            number.isNotBlank() -> number
            else -> "Unknown caller"
        }

        val simLabel = resolveSimLabel(details)
        val canHold = details.can(Call.Details.CAPABILITY_HOLD) ||
            details.can(Call.Details.CAPABILITY_SUPPORT_HOLD)
        val canMerge = details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) ||
            call.conferenceableCalls.isNotEmpty()
        val canSwap = details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) || totalCalls >= 2

        val systemPhotoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            details.contactPhotoUri?.toString()
        } else {
            null
        }

        return CallUiItem(
            id = id,
            number = number,
            displayName = displayName,
            photoUri = cachedContact?.photoUri ?: systemPhotoUri,
            simLabel = simLabel,
            state = state,
            connectTimeMillis = details.connectTimeMillis,
            isConference = isConference,
            canHold = canHold,
            canMerge = canMerge,
            canSwap = canSwap,
            dtmfDigits = dtmfHistory[id].orEmpty()
        )
    }

    private fun resolveSimLabel(details: Call.Details): String? {
        val handle = details.accountHandle ?: return null
        return try {
            val telecomManager = context.getSystemService(TelecomManager::class.java)
            telecomManager?.getPhoneAccount(handle)?.label?.toString()?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun lookupContactAsync(number: String) {
        if (!PermissionsHelper.isGranted(context, Manifest.permission.READ_CONTACTS)) {
            return
        }
        scope.launch(Dispatchers.IO) {
            val match = queryContactByNumber(number)
            contactCache[number] = match
            scope.launch(Dispatchers.Main.immediate) {
                refreshState()
            }
        }
    }

    private fun queryContactByNumber(number: String): ContactMatch {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI)
                    ContactMatch(
                        name = if (nameIdx >= 0) cursor.getString(nameIdx) else null,
                        photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    )
                } else {
                    ContactMatch(null, null)
                }
            } ?: ContactMatch(null, null)
        } catch (_: SecurityException) {
            ContactMatch(null, null)
        } catch (_: Exception) {
            ContactMatch(null, null)
        }
    }

    private fun safeBluetoothName(device: BluetoothDevice): String {
        return try {
            device.name?.takeIf { it.isNotBlank() } ?: "Bluetooth"
        } catch (_: SecurityException) {
            "Bluetooth"
        }
    }

    private fun findIncomingCall(): Call? =
        trackedCalls.values.firstOrNull { compatState(it) == Call.STATE_RINGING }

    private fun findPrimaryCall(): Call? =
        trackedCalls.values.firstOrNull {
            val s = compatState(it)
            s == Call.STATE_ACTIVE || s == Call.STATE_DIALING || s == Call.STATE_CONNECTING
        } ?: trackedCalls.values.firstOrNull { compatState(it) == Call.STATE_HOLDING }
            ?: trackedCalls.values.firstOrNull { compatState(it) != Call.STATE_RINGING }

    private fun extractNumber(call: Call): String {
        return call.details.handle?.schemeSpecificPart.orEmpty()
    }

    private fun callId(call: Call): String {
        return System.identityHashCode(call).toString()
    }

    private fun compatState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }
}
