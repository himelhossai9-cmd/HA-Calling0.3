package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.components.LineSelectorSheet
import com.example.ui.components.SipAccountDialog
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.KeypadScreen
import com.example.ui.screens.RecentsScreen
import com.example.ui.screens.SipSettingsScreen
import com.example.ui.theme.HaCallingTheme

private object Routes {
    const val KEYPAD = "keypad"
    const val RECENTS = "recents"
    const val CONTACTS = "contacts"
    const val SIP_SETTINGS = "sip_settings"
}

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavDestinationItem(Routes.KEYPAD, "Keypad", Icons.Rounded.Dialpad, Icons.Outlined.Dialpad),
    NavDestinationItem(Routes.RECENTS, "Recents", Icons.Rounded.History, Icons.Outlined.History),
    NavDestinationItem(Routes.CONTACTS, "Contacts", Icons.Rounded.Contacts, Icons.Outlined.Contacts),
    NavDestinationItem(Routes.SIP_SETTINGS, "SIP & Setup", Icons.Rounded.Language, Icons.Outlined.Language)
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDialIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }

            val defaultDialerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.refreshSystemState()
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                viewModel.refreshSystemState()
            }

            val requestAllCallingPermissions = remember(permissionLauncher) {
                {
                    val perms = buildList {
                        add(Manifest.permission.CALL_PHONE)
                        add(Manifest.permission.READ_PHONE_STATE)
                        add(Manifest.permission.READ_CONTACTS)
                        add(Manifest.permission.READ_CALL_LOG)
                        add(Manifest.permission.WRITE_CALL_LOG)
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            add(Manifest.permission.READ_PHONE_NUMBERS)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    permissionLauncher.launch(perms)
                }
            }

            val requestDefaultDialer = remember(defaultDialerLauncher) {
                {
                    val roleIntent = viewModel.createDefaultDialerIntent()
                    if (roleIntent != null) {
                        defaultDialerLauncher.launch(roleIntent)
                    } else {
                        viewModel.showBanner("Open Android Settings → Default Apps → Phone to select HA Calling0.3")
                    }
                }
            }

            LaunchedEffect(Unit) {
                requestAllCallingPermissions()
            }

            LaunchedEffect(state.bannerMessage) {
                val msg = state.bannerMessage ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                viewModel.clearBanner()
            }

            HaCallingTheme(themeMode = state.settings.themeMode) {
                MainShell(
                    state = state,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onRequestDefaultDialer = requestDefaultDialer,
                    onRequestPermissions = requestAllCallingPermissions
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("tel", ignoreCase = true)) {
            val number = data.schemeSpecificPart.orEmpty()
            if (number.isNotBlank()) {
                viewModel.setDialInput(number)
            }
        }
    }
}

@Composable
private fun MainShell(
    state: com.example.ui.MainUiState,
    snackbarHostState: SnackbarHostState,
    viewModel: MainViewModel,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("nav_${item.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_${item.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.KEYPAD
                    ) {
                        composable(Routes.KEYPAD) {
                            KeypadScreen(
                                state = state,
                                onAppendChar = viewModel::appendDialChar,
                                onSetInput = viewModel::setDialInput,
                                onBackspace = viewModel::backspaceDialInput,
                                onClearInput = viewModel::clearDialInput,
                                onCallClick = { number, name ->
                                    viewModel.requestCallWithLinePicker(number, name)
                                },
                                onRequestDefaultDialer = onRequestDefaultDialer,
                                onNavigateToSipTab = { navigateTo(Routes.SIP_SETTINGS) }
                            )
                        }
                        composable(Routes.RECENTS) {
                            RecentsScreen(
                                state = state,
                                onFilterSelected = viewModel::setRecentsFilter,
                                onCallItem = { item ->
                                    viewModel.openLinePickerExplicit(
                                        target = item.numberOrUri,
                                        displayName = item.displayName
                                    )
                                },
                                onRequestPermissions = onRequestPermissions
                            )
                        }
                        composable(Routes.CONTACTS) {
                            ContactsScreen(
                                state = state,
                                onQueryChange = viewModel::updateContactQuery,
                                onCallContact = { contact ->
                                    viewModel.openLinePickerExplicit(
                                        target = contact.phoneNumber,
                                        displayName = contact.name
                                    )
                                },
                                onRequestPermissions = onRequestPermissions
                            )
                        }
                        composable(Routes.SIP_SETTINGS) {
                            SipSettingsScreen(
                                state = state,
                                onRequestDefaultDialer = onRequestDefaultDialer,
                                onRequestPermissions = onRequestPermissions,
                                onAddSipAccount = { viewModel.openAddSipAccountDialog() },
                                onEditSipAccount = { viewModel.openAddSipAccountDialog(it) },
                                onActivateSipAccount = viewModel::activateAndRegisterAccount,
                                onDeleteSipAccount = viewModel::deleteSipAccount,
                                onReconnectSip = viewModel::reconnectActiveSip,
                                onDisconnectSip = viewModel::disconnectSip,
                                onThemeModeChange = viewModel::setThemeMode,
                                onPreferredLineChange = viewModel::setPreferredLine,
                                onDialpadTonesChange = viewModel::setDialpadTones,
                                onDialpadHapticsChange = viewModel::setDialpadHaptics
                            )
                        }
                    }
                }
            }
        }
    }

    // 3-Way Call Line Selector Sheet (SIM 1, SIM 2, SIP Calling)
    state.pendingCallRequest?.let { pending ->
        LineSelectorSheet(
            request = pending,
            simSlots = state.simSlots,
            activeSipAccount = state.activeSipAccount,
            sipStatus = state.sipStatus,
            onSelectLine = { lineType ->
                viewModel.placeCallViaLine(pending, lineType)
            },
            onDismiss = viewModel::dismissLinePicker
        )
    }

    // SIP Account Login / Edit Sheet
    if (state.showSipAccountDialog) {
        SipAccountDialog(
            existing = state.editingSipAccount,
            onSave = viewModel::saveAndRegisterSipAccount,
            onDismiss = viewModel::dismissSipAccountDialog
        )
    }
}
