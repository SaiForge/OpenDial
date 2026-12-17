package com.example.dialpad

import android.app.Application
import com.example.dialpad.data.SettingsRepository
import com.example.dialpad.telecom.CallManager
import com.example.dialpad.telecom.CallNotificationManager
import com.example.dialpad.telecom.CallRecordingManager

class OpenDialApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var callNotificationManager: CallNotificationManager
        private set

    lateinit var callRecordingManager: CallRecordingManager
        private set

    lateinit var callManager: CallManager
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        callNotificationManager = CallNotificationManager(this)
        callRecordingManager = CallRecordingManager(this)
        callManager = CallManager(
            this,
            callNotificationManager,
            settingsRepository,
            callRecordingManager
        )
    }
}
