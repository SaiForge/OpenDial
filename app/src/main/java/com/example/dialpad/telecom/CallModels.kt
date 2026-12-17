package com.example.dialpad.telecom

import android.bluetooth.BluetoothDevice
import android.telecom.CallAudioState

data class BluetoothDeviceInfo(
    val address: String,
    val name: String,
    val device: BluetoothDevice
)

data class CallAudioUiState(
    val isMuted: Boolean = false,
    val route: Int = CallAudioState.ROUTE_EARPIECE,
    val supportedRouteMask: Int = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER,
    val bluetoothDevices: List<BluetoothDeviceInfo> = emptyList(),
    val activeBluetoothName: String? = null
) {
    val isSpeakerOn: Boolean
        get() = (route and CallAudioState.ROUTE_SPEAKER) != 0

    val isBluetoothOn: Boolean
        get() = (route and CallAudioState.ROUTE_BLUETOOTH) != 0

    val hasBluetoothAvailable: Boolean
        get() = (supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH) != 0

    val isWiredHeadsetOn: Boolean
        get() = (route and CallAudioState.ROUTE_WIRED_HEADSET) != 0
}

data class CallUiItem(
    val id: String,
    val number: String,
    val displayName: String,
    val photoUri: String?,
    val simLabel: String?,
    val state: Int,
    val connectTimeMillis: Long,
    val isConference: Boolean,
    val canHold: Boolean,
    val canMerge: Boolean,
    val canSwap: Boolean,
    val dtmfDigits: String = ""
)

data class CallScreenState(
    val calls: List<CallUiItem> = emptyList(),
    val primaryCall: CallUiItem? = null,
    val secondaryCall: CallUiItem? = null,
    val incomingCall: CallUiItem? = null,
    val audioState: CallAudioUiState = CallAudioUiState(),
    val touchLocked: Boolean = false,
    val hasAnyCall: Boolean = false
)
