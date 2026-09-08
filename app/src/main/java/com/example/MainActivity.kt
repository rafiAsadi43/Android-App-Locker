package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.BiometricHelper
import com.example.ui.screens.AppListScreen
import com.example.ui.screens.MasterLockScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppListViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: AppListViewModel by viewModels()
    private val biometricHelper by lazy { BiometricHelper(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var currentTab by remember { mutableStateOf(MainTab.APPS) }
                var forceShowOnboarding by remember { mutableStateOf(false) }

                val needsOnboarding = !state.isPinSet ||
                        (!state.hasUsageStatsPermission || !state.hasOverlayPermission)

                if (needsOnboarding || forceShowOnboarding) {
                    OnboardingScreen(
                        hasUsageStatsPermission = state.hasUsageStatsPermission,
                        hasOverlayPermission = state.hasOverlayPermission,
                        hasNotificationPermission = state.hasNotificationPermission,
                        isDeviceAdminActive = state.isDeviceAdminActive,
                        isPinSet = state.isPinSet,
                        onSavePin = { pin, onComplete ->
                            viewModel.setPin(pin) { success ->
                                if (success) {
                                    viewModel.setAppAuthenticated(true)
                                }
                                onComplete(success)
                            }
                        },
                        onComplete = {
                            viewModel.setAppAuthenticated(true)
                            forceShowOnboarding = false
                        }
                    )
                } else if (!state.isAppAuthenticated) {
                    // Ask master password EVERY TIME the app itself is accessed
                    MasterLockScreen(
                        onUnlockSuccess = {
                            viewModel.setAppAuthenticated(true)
                        },
                        onVerifyPin = { pin ->
                            viewModel.verifyPin(pin)
                        },
                        isBiometricEnabled = state.isBiometricEnabled,
                        isBiometricHardwareAvailable = state.isBiometricHardwareAvailable,
                        onRequestBiometric = { onSuccess ->
                            biometricHelper.showBiometricPrompt(
                                activity = this@MainActivity,
                                title = "App Locker Master Access",
                                subtitle = "Verify biometric identity to open App Locker",
                                negativeButtonText = "Use PIN",
                                onSuccess = onSuccess,
                                onError = { _, _ -> },
                                onFailed = { }
                            )
                        },
                        onExitApp = {
                            finish()
                        }
                    )
                } else {
                    MainContentScreen(
                        state = state,
                        currentTab = currentTab,
                        onTabSelected = { currentTab = it },
                        onSearchChange = { viewModel.setSearchQuery(it) },
                        onFilterChange = { viewModel.setFilterType(it) },
                        onToggleLock = { pkg, locked -> viewModel.toggleAppLock(pkg, locked) },
                        onLockAll = { viewModel.lockAllApps() },
                        onUnlockAll = { viewModel.unlockAllApps() },
                        onToggleService = { viewModel.setServiceEnabled(it) },
                        onRefresh = { viewModel.loadInstalledApplications() },
                        onNavigateToPermissions = { forceShowOnboarding = true },
                        onToggleBiometric = { viewModel.setBiometricEnabled(it) },
                        onToggleStartAtBoot = { viewModel.setStartAtBoot(it) },
                        onRelockTimeoutChange = { viewModel.setRelockTimeout(it) },
                        onVerifyCurrentPin = { viewModel.verifyPin(it) },
                        onChangePin = { pin, onComplete -> viewModel.setPin(pin, onComplete) },
                        onLockNow = { viewModel.lockAppSession() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    override fun onStop() {
        super.onStop()
        // Lock the master session when user leaves the app so it demands authentication every time accessed
        viewModel.lockAppSession()
    }
}

enum class MainTab {
    APPS,
    SECURITY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainContentScreen(
    state: com.example.ui.viewmodel.AppListUiState,
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (com.example.model.FilterType) -> Unit,
    onToggleLock: (String, Boolean) -> Unit,
    onLockAll: () -> Unit,
    onUnlockAll: () -> Unit,
    onToggleService: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleStartAtBoot: (Boolean) -> Unit,
    onRelockTimeoutChange: (Int) -> Unit,
    onVerifyCurrentPin: suspend (String) -> Boolean,
    onChangePin: (String, (Boolean) -> Unit) -> Unit,
    onLockNow: () -> Unit
) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("main_scaffold"),
        containerColor = Color(0xFF0B0F19),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (currentTab == MainTab.APPS) "App Locker" else "Security Settings",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = Color.White
                    )
                },
                actions = {
                    IconButton(
                        onClick = onLockNow,
                        modifier = Modifier.testTag("lock_app_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Lock App Now",
                            tint = Color(0xFF94A3B8)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B0F19)
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF131C31),
                tonalElevation = 8.dp,
                modifier = Modifier.testTag("main_bottom_nav")
            ) {
                NavigationBarItem(
                    selected = currentTab == MainTab.APPS,
                    onClick = { onTabSelected(MainTab.APPS) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = "Apps",
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("Apps", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF38BDF8),
                        selectedTextColor = Color(0xFF38BDF8),
                        unselectedIconColor = Color(0xFF64748B),
                        unselectedTextColor = Color(0xFF64748B),
                        indicatorColor = Color(0xFF0284C7).copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.testTag("nav_item_apps")
                )

                NavigationBarItem(
                    selected = currentTab == MainTab.SECURITY,
                    onClick = { onTabSelected(MainTab.SECURITY) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Security",
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("Security", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF38BDF8),
                        selectedTextColor = Color(0xFF38BDF8),
                        unselectedIconColor = Color(0xFF64748B),
                        unselectedTextColor = Color(0xFF64748B),
                        indicatorColor = Color(0xFF0284C7).copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.testTag("nav_item_security")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.APPS -> {
                    AppListScreen(
                        state = state,
                        onSearchChange = onSearchChange,
                        onFilterChange = onFilterChange,
                        onToggleLock = onToggleLock,
                        onLockAll = onLockAll,
                        onUnlockAll = onUnlockAll,
                        onToggleService = onToggleService,
                        onRefresh = onRefresh,
                        onNavigateToPermissions = onNavigateToPermissions
                    )
                }
                MainTab.SECURITY -> {
                    SecuritySettingsScreen(
                        state = state,
                        onToggleBiometric = onToggleBiometric,
                        onToggleService = onToggleService,
                        onToggleStartAtBoot = onToggleStartAtBoot,
                        onRelockTimeoutChange = onRelockTimeoutChange,
                        onVerifyCurrentPin = onVerifyCurrentPin,
                        onChangePin = onChangePin
                    )
                }
            }
        }
    }
}

// Retained for tests and previews
@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}
