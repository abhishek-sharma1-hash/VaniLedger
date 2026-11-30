package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.ExpiryStatus
import com.example.data.InventoryFilter
import com.example.data.InventoryItem
import com.example.notifications.ExpiryNotificationHelper
import com.example.ui.components.PaymentReminderSheet
import com.example.ui.components.SuccessCheckmarkBanner
import com.example.ui.components.VoiceCaptureAndConfirmSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.HomeLedgerScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.OnboardingRegistrationScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.VaniLedgerTheme
import com.example.viewmodel.VaniLedgerUiState
import com.example.viewmodel.VaniLedgerViewModel

private const val ROUTE_SPLASH = "splash"
private const val ROUTE_AUTH = "auth"
private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_MAIN = "main"
private const val ROUTE_EDIT_PROFILE = "edit_profile"

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Khata", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_tab_home"),
    INVENTORY("Inventory", Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_tab_inventory"),
    CUSTOMERS("Customers", Icons.Filled.People, Icons.Outlined.People, "nav_tab_customers"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: VaniLedgerViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            VaniLedgerTheme(themeMode = uiState.settings.themeMode) {
                VaniLedgerAppRoot(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun VaniLedgerAppRoot(
    uiState: VaniLedgerUiState,
    viewModel: VaniLedgerViewModel
) {
    val navController = rememberNavController()
    val context = LocalContext.current

    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.openVoiceCaptureAndStartListening()
        } else {
            viewModel.openVoiceSheetWithoutMic()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingNotificationAction?.invoke()
        pendingNotificationAction = null
    }

    // Zero-permission Android Photo Picker for Profile Picture
    val profilePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateProfilePhoto(uri)
        }
    }

    val launchProfilePhotoPicker: () -> Unit = {
        profilePhotoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val runWithNotificationPermission: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ExpiryNotificationHelper.hasNotificationPermission(context)
        ) {
            pendingNotificationAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    val requestVoiceCapture: () -> Unit = {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasAudioPermission) {
            viewModel.openVoiceCaptureAndStartListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_SPLASH
        ) {
            composable(ROUTE_SPLASH) {
                SplashScreen(
                    isLoaded = uiState.isLoaded,
                    isReturningUser = uiState.isSignedIn && uiState.isRegistrationComplete,
                    onContinue = {
                        val nextRoute = when {
                            uiState.isSignedIn && uiState.isRegistrationComplete -> ROUTE_MAIN
                            uiState.isSignedIn -> ROUTE_ONBOARDING
                            else -> ROUTE_AUTH
                        }
                        navController.navigate(nextRoute) {
                            popUpTo(ROUTE_SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(ROUTE_AUTH) {
                AuthScreen(
                    authError = uiState.authError,
                    isLoading = uiState.isAuthLoading,
                    onClearError = viewModel::clearAuthError,
                    onLoginWithEmail = { email, password ->
                        viewModel.loginWithEmail(
                            email = email,
                            password = password,
                            onGoToHome = {
                                navController.navigate(ROUTE_MAIN) {
                                    popUpTo(ROUTE_AUTH) { inclusive = true }
                                }
                            },
                            onGoToOnboarding = {
                                navController.navigate(ROUTE_ONBOARDING) {
                                    popUpTo(ROUTE_AUTH) { inclusive = true }
                                }
                            }
                        )
                    },
                    onSignUpWithEmail = { email, password ->
                        viewModel.signUpWithEmail(email, password) {
                            navController.navigate(ROUTE_ONBOARDING) {
                                popUpTo(ROUTE_AUTH) { inclusive = true }
                            }
                        }
                    },
                    onForgotPassword = { email ->
                        viewModel.sendPasswordReset(email) {}
                    },
                    onSkip = {
                        viewModel.clearAuthError()
                        navController.navigate(ROUTE_MAIN) {
                            popUpTo(ROUTE_AUTH) { inclusive = true }
                        }
                    }
                )
            }

            composable(ROUTE_ONBOARDING) {
                OnboardingRegistrationScreen(
                    initialProfile = uiState.profile,
                    isEditMode = false,
                    onBack = {
                        navController.navigate(ROUTE_AUTH) {
                            popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                        }
                    },
                    onCompleteRegistration = { completedProfile ->
                        viewModel.completeRegistration(completedProfile) {
                            navController.navigate(ROUTE_MAIN) {
                                popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(ROUTE_MAIN) {
                MainAppShell(
                    uiState = uiState,
                    viewModel = viewModel,
                    onTapToSpeak = requestVoiceCapture,
                    onPickProfilePhoto = launchProfilePhotoPicker,
                    onSaveInventoryItem = { item: InventoryItem ->
                        val status = item.expiryStatus(uiState.settings.expiryAlertDays)
                        if (status == ExpiryStatus.EXPIRED || status == ExpiryStatus.EXPIRING_SOON) {
                            runWithNotificationPermission { viewModel.saveInventoryItem(item) }
                        } else {
                            viewModel.saveInventoryItem(item)
                        }
                    },
                    onSendExpiryAlertNow = {
                        runWithNotificationPermission { viewModel.sendExpiryNotificationNow() }
                    },
                    onNavigateEditProfile = {
                        navController.navigate(ROUTE_EDIT_PROFILE)
                    },
                    onSignOut = {
                        viewModel.signOut {
                            navController.navigate(ROUTE_AUTH) {
                                popUpTo(ROUTE_MAIN) { inclusive = true }
                            }
                        }
                    },
                    onDeleteAccount = { password ->
                        viewModel.deleteAccount(password) {
                            navController.navigate(ROUTE_AUTH) {
                                popUpTo(ROUTE_MAIN) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(ROUTE_EDIT_PROFILE) {
                OnboardingRegistrationScreen(
                    initialProfile = uiState.profile,
                    isEditMode = true,
                    onBack = { navController.popBackStack() },
                    onCompleteRegistration = { updatedProfile ->
                        viewModel.updateProfile(updatedProfile)
                        navController.popBackStack()
                    }
                )
            }
        }

        // Voice Capture & Hands-Free Confirm Transaction Sheet
        if (uiState.showVoiceCaptureSheet) {
            VoiceCaptureAndConfirmSheet(
                voiceState = uiState.voiceState,
                voiceConfirmStage = uiState.voiceConfirmStage,
                selectedLanguage = uiState.settings.voiceLanguage,
                handsFreeEnabled = uiState.settings.handsFreeVoiceSave,
                draft = uiState.activeDraft,
                inventoryItems = uiState.allInventory,
                stockDeductions = uiState.draftStockDeductions,
                onLanguageChange = viewModel::setVoiceLanguage,
                onToggleHandsFree = viewModel::setHandsFreeVoiceSave,
                onStartListeningEntry = {
                    val hasAudioPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasAudioPermission) {
                        viewModel.startListeningForEntry()
                    } else {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onStartListeningConfirm = {
                    val hasAudioPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasAudioPermission) {
                        viewModel.startListeningForVoiceConfirmation()
                    } else {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onStopListening = viewModel::stopListening,
                onVoiceConfirmCommand = viewModel::handleVoiceConfirmResponse,
                onParsePhrase = viewModel::parseTypedOrSamplePhrase,
                onUpdateDraft = viewModel::updateDraft,
                onConfirmSave = viewModel::confirmAndSaveTransaction,
                onDismiss = viewModel::dismissVoiceSheet
            )
        }

        // WhatsApp / SMS Payment Reminder Sheet
        val reminderTx = uiState.reminderTarget
        if (reminderTx != null) {
            PaymentReminderSheet(
                transaction = reminderTx,
                profile = uiState.profile,
                defaultChannel = uiState.settings.reminderChannel,
                includePaymentLink = uiState.settings.includePaymentLink,
                onSendReminder = { phone, channel ->
                    viewModel.sendPaymentReminder(
                        context = context,
                        transaction = reminderTx,
                        phoneOverride = phone,
                        channel = channel
                    )
                },
                onDismiss = viewModel::dismissReminderSheet
            )
        }

        // Green Checkmark Success / Error Confirmation Banner
        SuccessCheckmarkBanner(
            banner = uiState.successBanner,
            onDismiss = viewModel::dismissSuccessBanner,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        )
    }
}

@Composable
private fun MainAppShell(
    uiState: VaniLedgerUiState,
    viewModel: VaniLedgerViewModel,
    onTapToSpeak: () -> Unit,
    onPickProfilePhoto: () -> Unit,
    onSaveInventoryItem: (InventoryItem) -> Unit,
    onSendExpiryAlertNow: () -> Unit,
    onNavigateEditProfile: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (password: String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    val expiringCount = uiState.expiringInventoryItems.size

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        if (useNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.statusBarsPadding()
                ) {
                    MainTab.entries.forEach { tab ->
                        val isSelected = selectedTab == tab
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = { selectedTab = tab },
                            icon = {
                                TabIconWithExpiryBadge(
                                    tab = tab,
                                    isSelected = isSelected,
                                    expiringCount = expiringCount
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    MainTabContent(
                        selectedTab = selectedTab,
                        uiState = uiState,
                        viewModel = viewModel,
                        onTapToSpeak = onTapToSpeak,
                        onPickProfilePhoto = onPickProfilePhoto,
                        onSaveInventoryItem = onSaveInventoryItem,
                        onSendExpiryAlertNow = onSendExpiryAlertNow,
                        onNavigateSettings = { selectedTab = MainTab.SETTINGS },
                        onNavigateExpiringInventory = {
                            viewModel.setInventoryFilter(InventoryFilter.EXPIRING)
                            selectedTab = MainTab.INVENTORY
                        },
                        onNavigateEditProfile = onNavigateEditProfile,
                        onSignOut = onSignOut,
                        onDeleteAccount = onDeleteAccount
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = 4.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    TabIconWithExpiryBadge(
                                        tab = tab,
                                        isSelected = isSelected,
                                        expiringCount = expiringCount
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    MainTabContent(
                        selectedTab = selectedTab,
                        uiState = uiState,
                        viewModel = viewModel,
                        onTapToSpeak = onTapToSpeak,
                        onPickProfilePhoto = onPickProfilePhoto,
                        onSaveInventoryItem = onSaveInventoryItem,
                        onSendExpiryAlertNow = onSendExpiryAlertNow,
                        onNavigateSettings = { selectedTab = MainTab.SETTINGS },
                        onNavigateExpiringInventory = {
                            viewModel.setInventoryFilter(InventoryFilter.EXPIRING)
                            selectedTab = MainTab.INVENTORY
                        },
                        onNavigateEditProfile = onNavigateEditProfile,
                        onSignOut = onSignOut,
                        onDeleteAccount = onDeleteAccount
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIconWithExpiryBadge(
    tab: MainTab,
    isSelected: Boolean,
    expiringCount: Int
) {
    val icon = if (isSelected) tab.selectedIcon else tab.unselectedIcon
    if (tab == MainTab.INVENTORY && expiringCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (expiringCount > 9) "9+" else expiringCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}

@Composable
private fun MainTabContent(
    selectedTab: MainTab,
    uiState: VaniLedgerUiState,
    viewModel: VaniLedgerViewModel,
    onTapToSpeak: () -> Unit,
    onPickProfilePhoto: () -> Unit,
    onSaveInventoryItem: (InventoryItem) -> Unit,
    onSendExpiryAlertNow: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateExpiringInventory: () -> Unit,
    onNavigateEditProfile: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (password: String) -> Unit
) {
    when (selectedTab) {
        MainTab.HOME -> {
            HomeLedgerScreen(
                profile = uiState.profile,
                summary = uiState.dailySummary,
                transactions = uiState.filteredTransactions,
                expiringItems = uiState.expiringInventoryItems,
                alertWindowDays = uiState.settings.expiryAlertDays,
                selectedFilter = uiState.selectedFilter,
                searchQuery = uiState.searchQuery,
                isListening = uiState.voiceState.isListening,
                onTapToSpeak = onTapToSpeak,
                onManualEntry = { viewModel.openManualEntry() },
                onQuickSamplePhrase = viewModel::parseTypedOrSamplePhrase,
                onFilterChange = viewModel::setFilter,
                onSearchChange = viewModel::setSearchQuery,
                onSendReminderClick = viewModel::openReminderSheet,
                onDeleteTransaction = viewModel::deleteTransaction,
                onProfileClick = onNavigateSettings,
                onViewExpiringInventory = onNavigateExpiringInventory
            )
        }
        MainTab.INVENTORY -> {
            InventoryScreen(
                allInventory = uiState.allInventory,
                filteredInventory = uiState.filteredInventory,
                expiringItems = uiState.expiringInventoryItems,
                lowStockCount = uiState.lowStockInventoryCount,
                alertWindowDays = uiState.settings.expiryAlertDays,
                selectedFilter = uiState.selectedInventoryFilter,
                selectedCategory = uiState.selectedInventoryCategory,
                searchQuery = uiState.inventorySearchQuery,
                onFilterChange = viewModel::setInventoryFilter,
                onCategoryChange = viewModel::setInventoryCategory,
                onSearchChange = viewModel::setInventorySearchQuery,
                onSaveItem = onSaveInventoryItem,
                onAdjustQuantity = viewModel::adjustInventoryQuantity,
                onDeleteItem = viewModel::deleteInventoryItem,
                onSendExpiryNotification = onSendExpiryAlertNow
            )
        }
        MainTab.CUSTOMERS -> {
            CustomersScreen(
                customers = uiState.customerSummaries,
                allTransactions = uiState.allTransactions,
                onSaveCustomerProfile = viewModel::saveCustomerProfile,
                onDeleteCustomer = viewModel::deleteCustomer,
                onRecordQuickPayment = viewModel::recordQuickCustomerPayment,
                onAddEntryForCustomer = { name, phone ->
                    viewModel.openManualEntry(prefillCustomerName = name, prefillPhone = phone)
                },
                onRemindCustomer = viewModel::openReminderForCustomer
            )
        }
        MainTab.SETTINGS -> {
            SettingsScreen(
                profile = uiState.profile,
                settings = uiState.settings,
                isSignedIn = uiState.isSignedIn,
                isAuthLoading = uiState.isAuthLoading,
                onPickProfilePhoto = onPickProfilePhoto,
                onEditProfileClick = onNavigateEditProfile,
                onThemeModeChange = viewModel::setThemeMode,
                onVoiceLanguageChange = viewModel::setVoiceLanguage,
                onTtsToggle = viewModel::setTtsEnabled,
                onHandsFreeToggle = viewModel::setHandsFreeVoiceSave,
                onExpiryNotificationsToggle = viewModel::setExpiryNotificationsEnabled,
                onSendExpiryAlertNow = onSendExpiryAlertNow,
                onTestVoiceClick = viewModel::testVoiceFeedback,
                onReminderChannelChange = viewModel::setReminderChannel,
                onIncludePaymentLinkToggle = viewModel::setIncludePaymentLink,
                onClearAllTransactions = viewModel::clearAllTransactions,
                onSignOut = onSignOut,
                onDeleteAccount = onDeleteAccount
            )
        }
    }
}
