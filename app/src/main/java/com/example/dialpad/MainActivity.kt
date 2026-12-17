package com.example.dialpad

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dialpad.data.AppSettings
import com.example.dialpad.data.PermissionsHelper
import com.example.dialpad.data.TelecomHelper
import com.example.dialpad.telecom.CallScreenState
import com.example.dialpad.ui.call.CallActivity
import com.example.dialpad.ui.contacts.ContactDetailScreen
import com.example.dialpad.ui.contacts.ContactsScreen
import com.example.dialpad.ui.keypad.KeypadScreen
import com.example.dialpad.ui.main.MainTab
import com.example.dialpad.ui.main.MainUiState
import com.example.dialpad.ui.main.MainViewModel
import com.example.dialpad.ui.main.SimPickerDialog
import com.example.dialpad.ui.recents.RecentsScreen
import com.example.dialpad.ui.settings.CallRecordingsScreen
import com.example.dialpad.ui.settings.SettingsScreen
import com.example.dialpad.ui.theme.OpenDialGreen
import com.example.dialpad.ui.theme.OpenDialTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val callState by viewModel.callState.collectAsStateWithLifecycle()

            OpenDialTheme(themeMode = settings.themeMode) {
                OpenDialMainScreen(
                    settings = settings,
                    uiState = uiState,
                    callState = callState,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }
}

@Composable
private fun OpenDialMainScreen(
    settings: AppSettings,
    uiState: MainUiState,
    callState: CallScreenState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSetupDialog by remember { mutableStateOf(false) }
    val recentsListState = rememberLazyListState()
    val contactsListState = rememberLazyListState()

    BackHandler(
        enabled = uiState.selectedContact != null || uiState.showRecordings || uiState.showSettings
    ) {
        when {
            uiState.selectedContact != null -> viewModel.clearSelectedContact()
            uiState.showRecordings -> viewModel.closeRecordings()
            uiState.showSettings -> viewModel.closeSettings()
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemStatus()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshSystemStatus()
        val denied = results.filterValues { !it }.keys
        if (denied.isNotEmpty()) {
            viewModel.showMessage(
                "Some permissions were denied. You can grant them anytime in Settings."
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    var hadCallPreviously by remember { mutableStateOf(false) }
    LaunchedEffect(callState.hasAnyCall) {
        if (hadCallPreviously && !callState.hasAnyCall) {
            delay(800L)
            viewModel.refreshSystemStatus()
        }
        hadCallPreviously = callState.hasAnyCall
    }

    val needsSetup = !uiState.isDefaultDialer || !uiState.permissionStatus.allCoreGranted
    LaunchedEffect(needsSetup) {
        if (!needsSetup) {
            showSetupDialog = false
        }
    }

    uiState.pendingSimCall?.let { pending ->
        SimPickerDialog(
            pendingCall = pending,
            onSelectSim = { sim, rememberChoice ->
                viewModel.confirmSimSelection(sim, rememberChoice)
            },
            onDismiss = { viewModel.dismissSimSelection() }
        )
    }

    if (showSetupDialog) {
        SetupModalDialog(
            uiState = uiState,
            onRequestDefaultDialer = {
                val intent = TelecomHelper.createRequestDefaultDialerIntent(context)
                if (intent != null) {
                    roleLauncher.launch(intent)
                } else {
                    viewModel.showMessage("Default dialer role unavailable on this device")
                }
            },
            onRequestPermissions = {
                val missing = uiState.permissionStatus.missingRuntimePermissions
                if (missing.isNotEmpty()) {
                    permissionLauncher.launch(missing.toTypedArray())
                } else {
                    context.startActivity(PermissionsHelper.createAppDetailsIntent(context))
                }
            },
            onRequestFullScreenIntent = {
                try {
                    context.startActivity(
                        PermissionsHelper.createFullScreenIntentSettingsIntent(context)
                    )
                } catch (_: Exception) {
                    context.startActivity(PermissionsHelper.createAppDetailsIntent(context))
                }
            },
            onOpenAppSettings = {
                context.startActivity(PermissionsHelper.createAppDetailsIntent(context))
            },
            onDismiss = { showSetupDialog = false }
        )
    }

    val showBottomBar = !uiState.showSettings && uiState.selectedContact == null

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val icon = when (tab) {
                                MainTab.KEYPAD -> Icons.Rounded.Dialpad
                                MainTab.RECENTS -> Icons.Rounded.History
                                MainTab.CONTACTS -> Icons.Rounded.Contacts
                            }
                            NavigationBarItem(
                                selected = uiState.activeTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = tab.title) },
                                label = {
                                    Text(
                                        text = tab.title,
                                        fontWeight = if (uiState.activeTab == tab) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        }
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            AnimatedVisibility(visible = callState.hasAnyCall) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            context.startActivity(
                                Intent(context, CallActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                                }
                            )
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = OpenDialGreen
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneInTalk,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Return to active call",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = callState.primaryCall?.displayName.orEmpty(),
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (uiState.selectedContact != null) {
                ContactDetailScreen(
                    contact = uiState.selectedContact,
                    onBack = viewModel::clearSelectedContact,
                    onToggleFavourite = viewModel::toggleFavourite,
                    onCallNumber = viewModel::placeCall,
                    onOpenInKeypad = viewModel::openNumberInKeypad
                )
            } else if (uiState.showRecordings) {
                CallRecordingsScreen(
                    recordings = uiState.recordings,
                    onDelete = viewModel::deleteRecording,
                    onBack = viewModel::closeRecordings
                )
            } else if (uiState.showSettings) {
                SettingsScreen(
                    settings = settings,
                    availableSims = uiState.availableSims,
                    isDefaultDialer = uiState.isDefaultDialer,
                    permissionStatus = uiState.permissionStatus,
                    recordingsCount = uiState.recordings.size,
                    onSelectTheme = viewModel.settingsRepository::setThemeMode,
                    onSelectDefaultSim = viewModel.settingsRepository::setDefaultSimAccountId,
                    onToggleAutoTouchLock = viewModel.settingsRepository::setAutoTouchLockEnabled,
                    onToggleAutoRecordCalls = viewModel.settingsRepository::setAutoRecordCalls,
                    onOpenRecordings = viewModel::openRecordings,
                    onRequestDefaultDialer = {
                        val intent = TelecomHelper.createRequestDefaultDialerIntent(context)
                        if (intent != null) {
                            roleLauncher.launch(intent)
                        } else {
                            viewModel.showMessage("Default dialer role unavailable on this device")
                        }
                    },
                    onRequestPermissions = {
                        val missing = uiState.permissionStatus.missingRuntimePermissions
                        if (missing.isNotEmpty()) {
                            permissionLauncher.launch(missing.toTypedArray())
                        } else {
                            context.startActivity(PermissionsHelper.createAppDetailsIntent(context))
                        }
                    },
                    onRequestFullScreenIntent = {
                        try {
                            context.startActivity(
                                PermissionsHelper.createFullScreenIntentSettingsIntent(context)
                            )
                        } catch (_: Exception) {
                            context.startActivity(PermissionsHelper.createAppDetailsIntent(context))
                        }
                    },
                    onBack = viewModel::closeSettings
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.activeTab.title,
                        style = MaterialTheme.typography.headlineLarge
                    )
                    IconButton(onClick = viewModel::openSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }

                if (needsSetup) {
                    Spacer(modifier = Modifier.height(6.dp))
                    CompactSetupBanner(
                        uiState = uiState,
                        onOpenSetup = { showSetupDialog = true }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Crossfade(
                        targetState = uiState.activeTab,
                        animationSpec = tween(durationMillis = 110),
                        label = "tab_content"
                    ) { tab ->
                        when (tab) {
                            MainTab.KEYPAD -> KeypadScreen(
                                dialNumber = uiState.dialNumber,
                                t9Matches = uiState.t9Matches,
                                hasContactsPermission = uiState.permissionStatus.hasContactsPermission,
                                lastDialedNumber = uiState.lastDialedNumber,
                                hasTopBanner = needsSetup || callState.hasAnyCall,
                                onPlayTone = viewModel::playKeyTone,
                                onAppendChar = viewModel::appendDialChar,
                                onBackspace = viewModel::backspaceDialNumber,
                                onClearNumber = viewModel::clearDialNumber,
                                onSelectNumber = viewModel::setDialNumber,
                                onCall = viewModel::placeCall,
                                onAddContact = viewModel::openAddContact,
                                onShowMessage = viewModel::showMessage
                            )
                            MainTab.RECENTS -> RecentsScreen(
                                calls = uiState.recentCalls,
                                missedOnly = uiState.missedOnlyFilter,
                                hasCallLogPermission = uiState.permissionStatus.hasCallLogPermission,
                                listState = recentsListState,
                                onToggleMissedFilter = viewModel::setMissedOnlyFilter,
                                onCall = viewModel::placeCall,
                                onOpenNumberInKeypad = viewModel::openNumberInKeypad,
                                onRequestPermission = {
                                    val missing = uiState.permissionStatus.missingRuntimePermissions
                                    if (missing.isNotEmpty()) {
                                        permissionLauncher.launch(missing.toTypedArray())
                                    } else {
                                        context.startActivity(
                                            PermissionsHelper.createAppDetailsIntent(context)
                                        )
                                    }
                                }
                            )
                            MainTab.CONTACTS -> ContactsScreen(
                                contacts = uiState.contacts,
                                searchQuery = uiState.contactSearchQuery,
                                hasContactsPermission = uiState.permissionStatus.hasContactsPermission,
                                listState = contactsListState,
                                onSearchQueryChange = viewModel::setContactSearchQuery,
                                onSelectContact = viewModel::selectContact,
                                onCall = viewModel::placeCall,
                                onRequestPermission = {
                                    val missing = uiState.permissionStatus.missingRuntimePermissions
                                    if (missing.isNotEmpty()) {
                                        permissionLauncher.launch(missing.toTypedArray())
                                    } else {
                                        context.startActivity(
                                            PermissionsHelper.createAppDetailsIntent(context)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSetupBanner(
    uiState: MainUiState,
    onOpenSetup: () -> Unit
) {
    val missingItems = buildList {
        if (!uiState.isDefaultDialer) add("Default phone")
        if (uiState.permissionStatus.missingRuntimePermissions.isNotEmpty()) add("Permissions")
        if (!uiState.permissionStatus.hasFullScreenIntentPermission) add("Full-screen calls")
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenSetup),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Finish OpenDial setup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = missingItems.joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenSetup,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text("Set up")
            }
        }
    }
}

@Composable
private fun SetupModalDialog(
    uiState: MainUiState,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestFullScreenIntent: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "OpenDial setup",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SetupActionItem(
                    label = "Default phone app",
                    done = uiState.isDefaultDialer,
                    buttonText = "Set as default phone app",
                    isPrimary = true,
                    onClick = onRequestDefaultDialer
                )
                SetupActionItem(
                    label = "Phone, contacts & call log permissions",
                    done = uiState.permissionStatus.missingRuntimePermissions.isEmpty(),
                    buttonText = "Grant permissions",
                    isPrimary = false,
                    onClick = onRequestPermissions
                )
                SetupActionItem(
                    label = "Full-screen incoming calls",
                    done = uiState.permissionStatus.hasFullScreenIntentPermission,
                    buttonText = "Allow full-screen calls",
                    isPrimary = false,
                    onClick = onRequestFullScreenIntent
                )
                TextButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Open Android app settings")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun SetupActionItem(
    label: String,
    done: Boolean,
    buttonText: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    if (done) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = OpenDialGreen,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    } else if (isPrimary) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Text(buttonText)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(buttonText)
        }
    }
}
