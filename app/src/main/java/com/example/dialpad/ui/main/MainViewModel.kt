package com.example.dialpad.ui.main

import android.app.Application
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dialpad.OpenDialApp
import com.example.dialpad.data.AppSettings
import com.example.dialpad.data.CallDirection
import com.example.dialpad.data.CallLogRepository
import com.example.dialpad.data.CallPlacementResult
import com.example.dialpad.data.ContactItem
import com.example.dialpad.data.ContactsRepository
import com.example.dialpad.data.GroupedCallLogItem
import com.example.dialpad.data.PermissionStatus
import com.example.dialpad.data.PermissionsHelper
import com.example.dialpad.data.SimAccount
import com.example.dialpad.data.T9MatchResult
import com.example.dialpad.data.T9Matcher
import com.example.dialpad.data.TelecomHelper
import com.example.dialpad.telecom.CallRecordingItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MainTab(val title: String) {
    KEYPAD("Keypad"),
    RECENTS("Recents"),
    CONTACTS("Contacts")
}

@Immutable
data class PendingSimCall(
    val number: String,
    val simAccounts: List<SimAccount>
)

@Immutable
data class MainUiState(
    val activeTab: MainTab = MainTab.KEYPAD,
    val isDefaultDialer: Boolean = false,
    val permissionStatus: PermissionStatus = PermissionStatus(
        hasPhonePermission = false,
        hasContactsPermission = false,
        hasCallLogPermission = false,
        hasNotificationPermission = true,
        hasFullScreenIntentPermission = true,
        hasRecordAudioPermission = false,
        missingRuntimePermissions = emptyList()
    ),
    val dialNumber: String = "",
    val contacts: List<ContactItem> = emptyList(),
    val contactSearchQuery: String = "",
    val t9Matches: List<T9MatchResult> = emptyList(),
    val recentCalls: List<GroupedCallLogItem> = emptyList(),
    val missedOnlyFilter: Boolean = false,
    val lastDialedNumber: String? = null,
    val availableSims: List<SimAccount> = emptyList(),
    val pendingSimCall: PendingSimCall? = null,
    val statusMessage: String? = null,
    val showSettings: Boolean = false,
    val showRecordings: Boolean = false,
    val recordings: List<CallRecordingItem> = emptyList(),
    val selectedContact: ContactItem? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as OpenDialApp
    val settingsRepository = app.settingsRepository
    val settings: StateFlow<AppSettings> = settingsRepository.settings
    val callState = app.callManager.state

    private val contactsRepository = ContactsRepository(application)
    private val callLogRepository = CallLogRepository(application)
    private val recordingManager = app.callRecordingManager

    private var toneGenerator: ToneGenerator? = null

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            toneGenerator = try {
                ToneGenerator(AudioManager.STREAM_DTMF, 50)
            } catch (_: Exception) {
                null
            }
        }
        refreshSystemStatus()
    }

    override fun onCleared() {
        super.onCleared()
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }

    fun playKeyTone(tone: Int) {
        try {
            toneGenerator?.startTone(tone, 80)
        } catch (_: Exception) {
        }
    }

    fun refreshSystemStatus() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val (isDefault, status, sims) = withContext(Dispatchers.IO) {
                Triple(
                    TelecomHelper.isDefaultDialer(context),
                    PermissionsHelper.getStatus(context),
                    TelecomHelper.getAvailableSimAccounts(context)
                )
            }
            _uiState.update { state ->
                if (state.isDefaultDialer == isDefault &&
                    state.permissionStatus == status &&
                    state.availableSims == sims
                ) {
                    state
                } else {
                    state.copy(
                        isDefaultDialer = isDefault,
                        permissionStatus = status,
                        availableSims = sims
                    )
                }
            }
            refreshContactsAndCallLog(status, sims)
            refreshRecordings()
        }
    }

    fun refreshRecordings() {
        viewModelScope.launch(Dispatchers.IO) {
            val items = recordingManager.listRecordings()
            _uiState.update { state ->
                if (state.recordings == items) state else state.copy(recordings = items)
            }
        }
    }

    fun deleteRecording(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            recordingManager.deleteRecording(file)
            val items = recordingManager.listRecordings()
            _uiState.update { it.copy(recordings = items, statusMessage = "Recording deleted") }
        }
    }

    private fun refreshContactsAndCallLog(
        status: PermissionStatus = _uiState.value.permissionStatus,
        sims: List<SimAccount> = _uiState.value.availableSims
    ) {
        viewModelScope.launch {
            val loadedContacts = if (status.hasContactsPermission) {
                contactsRepository.loadContacts()
            } else {
                emptyList()
            }

            val contactsByNumber = withContext(Dispatchers.Default) {
                buildMap<String, String> {
                    loadedContacts.forEach { contact ->
                        contact.phoneNumbers.forEach { entry ->
                            put(entry.normalizedNumber, contact.displayName)
                            put(entry.number, contact.displayName)
                        }
                    }
                }
            }
            val simLabelMap = sims.associate { it.id to it.label }

            val loadedRecents = if (status.hasCallLogPermission) {
                callLogRepository.loadRecentCalls(
                    simLabelLookup = simLabelMap,
                    contactsByNumber = contactsByNumber
                )
            } else {
                emptyList()
            }

            val lastOutgoing = loadedRecents.firstOrNull {
                it.direction == CallDirection.OUTGOING && it.number.isNotBlank()
            }?.number ?: loadedRecents.firstOrNull { it.number.isNotBlank() }?.number

            _uiState.update { state ->
                val updatedSelected = state.selectedContact?.let { sel ->
                    loadedContacts.firstOrNull { it.id == sel.id } ?: sel
                }
                val nextT9 = if (state.dialNumber.isNotEmpty()) {
                    T9Matcher.filterContacts(loadedContacts, state.dialNumber)
                } else {
                    emptyList()
                }
                if (state.contacts == loadedContacts &&
                    state.recentCalls == loadedRecents &&
                    state.lastDialedNumber == lastOutgoing &&
                    state.selectedContact == updatedSelected &&
                    state.t9Matches == nextT9
                ) {
                    state
                } else {
                    state.copy(
                        contacts = loadedContacts,
                        t9Matches = nextT9,
                        recentCalls = loadedRecents,
                        lastDialedNumber = lastOutgoing,
                        selectedContact = updatedSelected
                    )
                }
            }
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        val extracted = TelecomHelper.extractNumberFromIntent(intent)
        if (extracted != null) {
            _uiState.update { state ->
                val nextNumber = extracted.ifEmpty { state.dialNumber }
                state.copy(
                    activeTab = MainTab.KEYPAD,
                    showSettings = false,
                    showRecordings = false,
                    selectedContact = null,
                    dialNumber = nextNumber,
                    t9Matches = T9Matcher.filterContacts(state.contacts, nextNumber)
                )
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update {
            if (it.activeTab == tab && !it.showSettings && !it.showRecordings && it.selectedContact == null) {
                it
            } else {
                it.copy(
                    activeTab = tab,
                    showSettings = false,
                    showRecordings = false,
                    selectedContact = null
                )
            }
        }
    }

    fun openSettings() {
        refreshRecordings()
        _uiState.update {
            it.copy(showSettings = true, showRecordings = false, selectedContact = null)
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false, showRecordings = false) }
    }

    fun openRecordings() {
        refreshRecordings()
        _uiState.update { it.copy(showRecordings = true) }
    }

    fun closeRecordings() {
        _uiState.update { it.copy(showRecordings = false) }
    }

    fun selectContact(contact: ContactItem) {
        _uiState.update { it.copy(selectedContact = contact) }
    }

    fun clearSelectedContact() {
        _uiState.update { it.copy(selectedContact = null) }
    }

    fun toggleFavourite(contact: ContactItem) {
        viewModelScope.launch {
            val newStarred = !contact.starred
            val ok = contactsRepository.setStarred(contact.id, newStarred)
            if (ok) {
                refreshContactsAndCallLog()
            } else {
                showMessage("Write contacts permission is needed to update favourites")
            }
        }
    }

    fun setContactSearchQuery(query: String) {
        _uiState.update { it.copy(contactSearchQuery = query) }
    }

    fun setMissedOnlyFilter(missedOnly: Boolean) {
        _uiState.update { it.copy(missedOnlyFilter = missedOnly) }
    }

    fun openNumberInKeypad(number: String) {
        val clean = TelecomHelper.sanitizeDialString(number)
        _uiState.update { state ->
            state.copy(
                activeTab = MainTab.KEYPAD,
                selectedContact = null,
                showSettings = false,
                showRecordings = false,
                dialNumber = clean,
                t9Matches = T9Matcher.filterContacts(state.contacts, clean)
            )
        }
    }

    fun appendDialChar(ch: Char) {
        _uiState.update { state ->
            val next = state.dialNumber + ch
            state.copy(
                dialNumber = next,
                t9Matches = T9Matcher.filterContacts(state.contacts, next)
            )
        }
    }

    fun backspaceDialNumber() {
        _uiState.update { state ->
            if (state.dialNumber.isEmpty()) return@update state
            val next = state.dialNumber.dropLast(1)
            state.copy(
                dialNumber = next,
                t9Matches = T9Matcher.filterContacts(state.contacts, next)
            )
        }
    }

    fun clearDialNumber() {
        _uiState.update { state ->
            state.copy(dialNumber = "", t9Matches = emptyList())
        }
    }

    fun setDialNumber(number: String) {
        val clean = TelecomHelper.sanitizeDialString(number)
        _uiState.update { state ->
            state.copy(
                dialNumber = clean,
                t9Matches = T9Matcher.filterContacts(state.contacts, clean)
            )
        }
    }

    fun placeCall(number: String) {
        val context = getApplication<Application>()
        val result = TelecomHelper.attemptCall(
            context = context,
            rawNumber = number,
            defaultSimAccountId = settings.value.defaultSimAccountId
        )
        when (result) {
            CallPlacementResult.Placed -> Unit
            is CallPlacementResult.NeedsSimSelection -> {
                _uiState.update {
                    it.copy(pendingSimCall = PendingSimCall(result.number, result.simAccounts))
                }
            }
            is CallPlacementResult.Failed -> {
                _uiState.update { it.copy(statusMessage = result.message) }
            }
        }
    }

    fun confirmSimSelection(sim: SimAccount, rememberChoice: Boolean) {
        val pending = _uiState.value.pendingSimCall ?: return
        _uiState.update { it.copy(pendingSimCall = null) }
        if (rememberChoice) {
            settingsRepository.setDefaultSimAccountId(sim.id)
        }
        val result = TelecomHelper.placeCallDirectly(
            context = getApplication(),
            rawNumber = pending.number,
            accountHandle = sim.handle
        )
        if (result is CallPlacementResult.Failed) {
            _uiState.update { it.copy(statusMessage = result.message) }
        }
    }

    fun dismissSimSelection() {
        _uiState.update { it.copy(pendingSimCall = null) }
    }

    fun openAddContact(number: String) {
        val context = getApplication<Application>()
        try {
            val intent = contactsRepository.createInsertContactIntent(number).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            showMessage("No contacts editor available")
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
