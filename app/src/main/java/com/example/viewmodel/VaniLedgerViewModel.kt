package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettings
import com.example.data.CustomerProfile
import com.example.data.CustomerSummary
import com.example.data.DailyLedgerSummary
import com.example.data.ExpiryStatus
import com.example.data.FirestoreSyncRepository
import com.example.data.Formatters
import com.example.data.InventoryFilter
import com.example.data.InventoryItem
import com.example.data.InventoryMatcher
import com.example.data.LedgerFilter
import com.example.data.LedgerTransaction
import com.example.data.OperationType
import com.example.data.ParsedLedgerEntry
import com.example.data.ProfileImageHelper
import com.example.data.ReminderChannel
import com.example.data.StockDeductionPreview
import com.example.data.ThemeMode
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.VaniLedgerRepository
import com.example.data.VoiceLanguage
import com.example.data.handleFirestoreError
import com.example.notifications.ExpiryNotificationHelper
import com.example.voice.ReminderIntentHelper
import com.example.voice.VoiceController
import com.example.voice.VoiceLedgerParser
import com.example.voice.VoiceRecognitionUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class VoiceConfirmStage {
    IDLE,
    LISTENING_ENTRY,
    READY_TO_VOICE_CONFIRM,
    LISTENING_CONFIRM
}

data class SuccessFeedbackBanner(
    val title: String,
    val subtitle: String,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class VaniLedgerUiState(
    val isLoaded: Boolean = false,
    val isSignedIn: Boolean = false,
    val isRegistrationComplete: Boolean = false,
    val isAuthLoading: Boolean = false,
    val profile: UserProfile = UserProfile(),
    val settings: AppSettings = AppSettings(),
    val allTransactions: List<LedgerTransaction> = emptyList(),
    val filteredTransactions: List<LedgerTransaction> = emptyList(),
    val dailySummary: DailyLedgerSummary = DailyLedgerSummary(),
    val customerSummaries: List<CustomerSummary> = emptyList(),
    val selectedFilter: LedgerFilter = LedgerFilter.ALL,
    val searchQuery: String = "",
    val allInventory: List<InventoryItem> = emptyList(),
    val filteredInventory: List<InventoryItem> = emptyList(),
    val expiringInventoryItems: List<InventoryItem> = emptyList(),
    val lowStockInventoryCount: Int = 0,
    val selectedInventoryFilter: InventoryFilter = InventoryFilter.ALL,
    val selectedInventoryCategory: String = "All",
    val inventorySearchQuery: String = "",
    val draftStockDeductions: List<StockDeductionPreview> = emptyList(),
    val voiceState: VoiceRecognitionUiState = VoiceRecognitionUiState(),
    val voiceConfirmStage: VoiceConfirmStage = VoiceConfirmStage.IDLE,
    val activeDraft: ParsedLedgerEntry? = null,
    val showVoiceCaptureSheet: Boolean = false,
    val reminderTarget: LedgerTransaction? = null,
    val successBanner: SuccessFeedbackBanner? = null,
    val authError: String? = null
)

class VaniLedgerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val localRepository = VaniLedgerRepository(appContext)
    private val cloudRepository = FirestoreSyncRepository()
    private val voiceController = VoiceController(appContext)

    private val _authSlice = MutableStateFlow(
        AuthSlice(
            isAuthResolved = true,
            firebaseUid = cloudRepository.currentUser()?.uid,
            firebaseEmail = cloudRepository.currentUser()?.email.orEmpty()
        )
    )
    private val _themeModeOverride = MutableStateFlow<ThemeMode?>(null)
    private val _handsFreeOverride = MutableStateFlow<Boolean?>(null)

    private val _selectedFilter = MutableStateFlow(LedgerFilter.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedInventoryFilter = MutableStateFlow(InventoryFilter.ALL)
    private val _selectedInventoryCategory = MutableStateFlow("All")
    private val _inventorySearchQuery = MutableStateFlow("")
    private val _activeDraft = MutableStateFlow<ParsedLedgerEntry?>(null)
    private val _showVoiceCaptureSheet = MutableStateFlow(false)
    private val _voiceConfirmStage = MutableStateFlow(VoiceConfirmStage.IDLE)
    private val _reminderTarget = MutableStateFlow<LedgerTransaction?>(null)
    private val _successBanner = MutableStateFlow<SuccessFeedbackBanner?>(null)
    private val _authError = MutableStateFlow<String?>(null)
    private val _isAuthLoading = MutableStateFlow(false)

    // Local-first sync guards so stale or errored cloud snapshots NEVER overwrite local saves or deletes
    private val unsyncedTxIds = mutableSetOf<String>()
    private val deletedTxIds = mutableSetOf<String>()
    private val unsyncedInvIds = mutableSetOf<String>()
    private val deletedInvIds = mutableSetOf<String>()
    private val unsyncedCustIds = mutableSetOf<String>()
    private val deletedCustIds = mutableSetOf<String>()

    private var voiceConfirmDelayJob: Job? = null
    private var cloudListenersJob: Job? = null
    private var hasNotifiedSessionExpiry = false

    private val ledgerInteractionFlow = combine(
        _selectedFilter,
        _searchQuery,
        _activeDraft,
        _showVoiceCaptureSheet,
        _reminderTarget
    ) { filter, query, draft, showSheet, reminder ->
        LedgerInteractionSlice(filter, query, draft, showSheet, reminder)
    }

    private val inventoryInteractionFlow = combine(
        _selectedInventoryFilter,
        _selectedInventoryCategory,
        _inventorySearchQuery,
        _voiceConfirmStage
    ) { invFilter, invCategory, invQuery, voiceStage ->
        InventoryInteractionSlice(invFilter, invCategory, invQuery, voiceStage)
    }

    private val feedbackFlow = combine(
        _successBanner,
        _authError,
        _isAuthLoading,
        voiceController.state
    ) { banner, authErr, authLoading, voice ->
        FeedbackSlice(banner, authErr, authLoading, voice)
    }

    private val authAndOverridesFlow = combine(
        _authSlice,
        _themeModeOverride,
        _handsFreeOverride
    ) { auth, themeOverride, handsFreeOverride ->
        AuthAndOverridesSlice(auth, themeOverride, handsFreeOverride)
    }

    val uiState: StateFlow<VaniLedgerUiState> = combine(
        localRepository.appDataFlow,
        authAndOverridesFlow,
        ledgerInteractionFlow,
        inventoryInteractionFlow,
        feedbackFlow
    ) { persisted, authOverrides, ledgerSlice, invSlice, feedback ->
        val auth = authOverrides.auth
        val isSignedIn = auth.firebaseUid != null

        val effectiveSettings = persisted.settings.copy(
            themeMode = authOverrides.themeModeOverride ?: persisted.settings.themeMode,
            handsFreeVoiceSave = authOverrides.handsFreeOverride ?: persisted.settings.handsFreeVoiceSave
        )

        val activeProfile = if (isSignedIn && persisted.profile.email.isBlank() && auth.firebaseEmail.isNotBlank()) {
            persisted.profile.copy(email = auth.firebaseEmail)
        } else {
            persisted.profile
        }

        val isRegistrationComplete = persisted.isRegistrationComplete || activeProfile.isRegistrationComplete

        val txs = persisted.transactions.sortedByDescending { it.timestampMillis }
        val summary = computeSummary(txs)
        val customers = computeCustomerSummaries(txs, persisted.customers)
        val filteredTxs = filterTransactions(txs, ledgerSlice.filter, ledgerSlice.query)

        val alertDays = effectiveSettings.expiryAlertDays
        val inventory = persisted.inventory.sortedBy { item ->
            item.daysUntilExpiry() ?: Int.MAX_VALUE
        }
        val expiring = inventory.filter {
            val status = it.expiryStatus(alertDays)
            status == ExpiryStatus.EXPIRED || status == ExpiryStatus.EXPIRING_SOON
        }
        val lowStockCount = inventory.count { it.isLowStock }
        val filteredInv = filterInventory(
            items = inventory,
            filter = invSlice.filter,
            category = invSlice.category,
            query = invSlice.query,
            alertDays = alertDays
        )

        val draftDeductions = ledgerSlice.activeDraft?.let { draft ->
            if (draft.itemsNote.isNotBlank()) {
                InventoryMatcher.computeDeductions(draft.itemsNote, inventory)
            } else {
                emptyList()
            }
        } ?: emptyList()

        VaniLedgerUiState(
            isLoaded = auth.isAuthResolved,
            isSignedIn = isSignedIn,
            isRegistrationComplete = isRegistrationComplete,
            isAuthLoading = feedback.isAuthLoading,
            profile = activeProfile,
            settings = effectiveSettings,
            allTransactions = txs,
            filteredTransactions = filteredTxs,
            dailySummary = summary,
            customerSummaries = customers,
            selectedFilter = ledgerSlice.filter,
            searchQuery = ledgerSlice.query,
            allInventory = inventory,
            filteredInventory = filteredInv,
            expiringInventoryItems = expiring,
            lowStockInventoryCount = lowStockCount,
            selectedInventoryFilter = invSlice.filter,
            selectedInventoryCategory = invSlice.category,
            inventorySearchQuery = invSlice.query,
            draftStockDeductions = draftDeductions,
            voiceState = feedback.voiceState,
            voiceConfirmStage = invSlice.voiceConfirmStage,
            activeDraft = ledgerSlice.activeDraft,
            showVoiceCaptureSheet = ledgerSlice.showVoiceCaptureSheet,
            reminderTarget = ledgerSlice.reminderTarget,
            successBanner = feedback.successBanner,
            authError = feedback.authError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VaniLedgerUiState(
            isLoaded = true,
            isSignedIn = cloudRepository.currentUser() != null
        )
    )

    init {
        ExpiryNotificationHelper.ensureChannel(appContext)
        viewModelScope.launch {
            localRepository.clearLegacyAuthCache()
        }
        startCloudSyncObserver()
        viewModelScope.launch {
            uiState.collect { state ->
                if (state.isLoaded &&
                    !hasNotifiedSessionExpiry &&
                    state.settings.expiryNotificationsEnabled &&
                    state.expiringInventoryItems.isNotEmpty()
                ) {
                    hasNotifiedSessionExpiry = true
                    ExpiryNotificationHelper.postExpiryAlertNotification(
                        context = appContext,
                        expiringItems = state.expiringInventoryItems,
                        alertWindowDays = state.settings.expiryAlertDays
                    )
                }
            }
        }
    }

    /**
     * Background cloud-to-local sync.
     * Merges verified remote snapshots into local DataStore while strictly preserving
     * any locally-added/edited items or local deletes so the UI never blanks out or reverts.
     */
    private fun startCloudSyncObserver() {
        viewModelScope.launch {
            cloudRepository.authStateFlow()
                .onStart { emit(cloudRepository.currentUser()) }
                .collectLatest { user ->
                    cloudListenersJob?.cancel()
                    if (user == null) {
                        _authSlice.value = AuthSlice(isAuthResolved = true)
                        return@collectLatest
                    }

                    val uid = user.uid
                    val email = user.email.orEmpty()
                    _authSlice.value = AuthSlice(
                        isAuthResolved = true,
                        firebaseUid = uid,
                        firebaseEmail = email
                    )

                    cloudListenersJob = viewModelScope.launch {
                        // 1. Profile sync
                        launch {
                            cloudRepository.observeUserProfile(uid)
                                .catch { e ->
                                    if (e is CancellationException) throw e
                                    handleFirestoreError(e, OperationType.GET, "users/$uid")
                                }
                                .collect { remoteProfile ->
                                    if (remoteProfile != null) {
                                        if (remoteProfile.isRegistrationComplete) {
                                            localRepository.completeRegistration(remoteProfile)
                                        } else {
                                            localRepository.updateProfile(remoteProfile)
                                        }
                                    }
                                }
                        }

                        // 2. Transactions sync (merge cloud + local unsynced, respect local deletes)
                        launch {
                            cloudRepository.observeTransactions(uid)
                                .catch { e ->
                                    if (e is CancellationException) throw e
                                    handleFirestoreError(e, OperationType.LIST, "users/$uid/transactions")
                                }
                                .collect { remoteTxs ->
                                    localRepository.editTransactions { localTxs ->
                                        val remoteIds = remoteTxs.map { it.id }.toSet()
                                        unsyncedTxIds.removeAll(remoteIds)
                                        val filteredRemote = remoteTxs.filterNot { it.id in deletedTxIds }
                                        val localOnly = localTxs.filter { it.id in unsyncedTxIds && it.id !in remoteIds }
                                        (localOnly + filteredRemote)
                                            .distinctBy { it.id }
                                            .sortedByDescending { it.timestampMillis }
                                    }
                                }
                        }

                        // 3. Inventory sync (merge cloud + local unsynced, respect local deletes)
                        launch {
                            cloudRepository.observeInventory(uid)
                                .catch { e ->
                                    if (e is CancellationException) throw e
                                    handleFirestoreError(e, OperationType.LIST, "users/$uid/inventory")
                                }
                                .collect { remoteInv ->
                                    localRepository.editInventory { localInv ->
                                        val localById = localInv.associateBy { it.id }
                                        val filteredRemote = remoteInv.filterNot { it.id in deletedInvIds }
                                        val mergedById = linkedMapOf<String, InventoryItem>()
                                        filteredRemote.forEach { remoteItem ->
                                            val localItem = localById[remoteItem.id]
                                            if (localItem != null && remoteItem.id in unsyncedInvIds &&
                                                localItem.updatedAtMillis >= remoteItem.updatedAtMillis
                                            ) {
                                                mergedById[remoteItem.id] = localItem
                                            } else {
                                                mergedById[remoteItem.id] = remoteItem
                                            }
                                        }
                                        localInv.forEach { localItem ->
                                            if (localItem.id in unsyncedInvIds && localItem.id !in mergedById) {
                                                mergedById[localItem.id] = localItem
                                            }
                                        }
                                        mergedById.values.toList()
                                    }
                                }
                        }

                        // 4. Customers sync (merge cloud + local unsynced, respect local deletes)
                        launch {
                            cloudRepository.observeCustomers(uid)
                                .catch { e ->
                                    if (e is CancellationException) throw e
                                    handleFirestoreError(e, OperationType.LIST, "users/$uid/customers")
                                }
                                .collect { remoteCusts ->
                                    localRepository.editCustomers { localCusts ->
                                        val localById = localCusts.associateBy { it.id }
                                        val filteredRemote = remoteCusts.filterNot { it.id in deletedCustIds }
                                        val mergedById = linkedMapOf<String, CustomerProfile>()
                                        filteredRemote.forEach { remoteCust ->
                                            val localCust = localById[remoteCust.id]
                                            if (localCust != null && remoteCust.id in unsyncedCustIds &&
                                                localCust.updatedAtMillis >= remoteCust.updatedAtMillis
                                            ) {
                                                mergedById[remoteCust.id] = localCust
                                            } else {
                                                mergedById[remoteCust.id] = remoteCust
                                            }
                                        }
                                        localCusts.forEach { localCust ->
                                            if (localCust.id in unsyncedCustIds && localCust.id !in mergedById) {
                                                mergedById[localCust.id] = localCust
                                            }
                                        }
                                        mergedById.values.toList()
                                    }
                                }
                        }
                    }
                }
        }
    }

    // --- Auth, Profile Photo & Account Deletion ---

    fun clearAuthError() {
        _authError.value = null
    }

    fun signUpWithEmail(email: String, password: String, onSuccess: () -> Unit) {
        if (_isAuthLoading.value) return
        _authError.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            val result = cloudRepository.signUpWithEmail(email, password)
            _isAuthLoading.value = false
            result.onSuccess {
                onSuccess()
            }.onFailure { err ->
                _authError.value = err.message ?: "Unable to create account. Please try again."
            }
        }
    }

    fun loginWithEmail(
        email: String,
        password: String,
        onGoToHome: () -> Unit,
        onGoToOnboarding: () -> Unit
    ) {
        if (_isAuthLoading.value) return
        _authError.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            val authResult = cloudRepository.signInWithEmail(email, password)
            authResult.onSuccess { user ->
                val profileResult = cloudRepository.hasCompletedProfile(user.uid)
                _isAuthLoading.value = false
                val isRegistered = profileResult.getOrDefault(false) || uiState.value.isRegistrationComplete
                if (isRegistered) onGoToHome() else onGoToOnboarding()
            }.onFailure { err ->
                _isAuthLoading.value = false
                _authError.value = err.message ?: "Unable to sign in. Please check your credentials."
            }
        }
    }

    fun sendPasswordReset(email: String, onSuccess: () -> Unit) {
        if (_isAuthLoading.value) return
        _authError.value = null
        _isAuthLoading.value = true
        viewModelScope.launch {
            val result = cloudRepository.sendPasswordResetEmail(email)
            _isAuthLoading.value = false
            result.onSuccess {
                _successBanner.value = SuccessFeedbackBanner(
                    title = "Reset Link Sent",
                    subtitle = "Check $email for instructions to reset your password."
                )
                onSuccess()
            }.onFailure { err ->
                _authError.value = err.message ?: "Could not send password reset email."
            }
        }
    }

    fun completeRegistration(profile: UserProfile, onComplete: () -> Unit) {
        viewModelScope.launch {
            val preservedPhoto = profile.profilePhotoBase64.ifBlank { uiState.value.profile.profilePhotoBase64 }
            val mergedProfile = profile.copy(profilePhotoBase64 = preservedPhoto)
            localRepository.completeRegistration(mergedProfile)

            val uid = cloudRepository.currentUser()?.uid
            if (uid != null) {
                cloudRepository.saveUserProfile(uid, mergedProfile)
            }

            _successBanner.value = SuccessFeedbackBanner(
                title = "Welcome, ${mergedProfile.fullName}!",
                subtitle = "${mergedProfile.storeName} is ready for voice khata & inventory."
            )
            onComplete()
        }
    }

    fun updateProfile(profile: UserProfile) {
        viewModelScope.launch {
            val preservedPhoto = profile.profilePhotoBase64.ifBlank { uiState.value.profile.profilePhotoBase64 }
            val mergedProfile = profile.copy(profilePhotoBase64 = preservedPhoto)
            localRepository.updateProfile(mergedProfile)

            val uid = cloudRepository.currentUser()?.uid
            if (uid != null) {
                cloudRepository.saveUserProfile(uid, mergedProfile)
            }

            _successBanner.value = SuccessFeedbackBanner(
                title = "Profile Updated",
                subtitle = "Your personal and store details have been saved."
            )
        }
    }

    fun updateProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            val base64 = withContext(Dispatchers.IO) {
                ProfileImageHelper.encodeUriToBase64(appContext, uri)
            }
            if (base64.isNullOrBlank()) {
                _successBanner.value = SuccessFeedbackBanner(
                    title = "Photo Too Large",
                    subtitle = "Please select another photo for your profile.",
                    isError = true
                )
                return@launch
            }

            val currentProfile = uiState.value.profile
            val updatedProfile = currentProfile.copy(profilePhotoBase64 = base64)
            localRepository.updateProfile(updatedProfile)

            val uid = cloudRepository.currentUser()?.uid
            if (uid != null) {
                cloudRepository.updateProfilePhoto(uid, base64, updatedProfile)
            }
            _successBanner.value = SuccessFeedbackBanner(
                title = "Profile Photo Updated",
                subtitle = "Your new profile picture has been saved."
            )
        }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                stopAllVoiceCapture()
                hasNotifiedSessionExpiry = false
                cloudListenersJob?.cancel()
                unsyncedTxIds.clear()
                deletedTxIds.clear()
                unsyncedInvIds.clear()
                deletedInvIds.clear()
                unsyncedCustIds.clear()
                deletedCustIds.clear()
                cloudRepository.signOut()
                localRepository.clearLegacyAuthCache()
            }
            onSignedOut()
        }
    }

    fun deleteAccount(password: String, onDeleted: () -> Unit) {
        if (_isAuthLoading.value) return
        _isAuthLoading.value = true
        viewModelScope.launch {
            stopAllVoiceCapture()
            hasNotifiedSessionExpiry = false
            val uid = cloudRepository.currentUser()?.uid
            if (uid != null) {
                val result = cloudRepository.deleteAccountAndAllData(password)
                _isAuthLoading.value = false
                result.onSuccess {
                    localRepository.clearAllLocalUserData()
                    _successBanner.value = SuccessFeedbackBanner(
                        title = "Account Deleted",
                        subtitle = "Your account and all store records have been permanently deleted."
                    )
                    onDeleted()
                }.onFailure { err ->
                    _successBanner.value = SuccessFeedbackBanner(
                        title = "Could Not Delete Account",
                        subtitle = err.message ?: "Please verify your password and try again.",
                        isError = true
                    )
                }
            } else {
                localRepository.clearAllLocalUserData()
                _isAuthLoading.value = false
                _successBanner.value = SuccessFeedbackBanner(
                    title = "Local Data Deleted",
                    subtitle = "All local profile, khata, and inventory records have been cleared."
                )
                onDeleted()
            }
        }
    }

    // --- Settings (Instant UI + Atomic DataStore Persistence) ---

    fun setThemeMode(mode: ThemeMode) {
        _themeModeOverride.value = mode
        viewModelScope.launch {
            localRepository.editSettings { it.copy(themeMode = mode) }
            _themeModeOverride.value = null
        }
    }

    fun setVoiceLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            localRepository.editSettings { it.copy(voiceLanguage = language) }
        }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localRepository.editSettings { it.copy(ttsConfirmationEnabled = enabled) }
        }
    }

    fun setHandsFreeVoiceSave(enabled: Boolean) {
        _handsFreeOverride.value = enabled
        viewModelScope.launch {
            localRepository.editSettings { it.copy(handsFreeVoiceSave = enabled) }
            _handsFreeOverride.value = null
        }
        if (!enabled) {
            pauseVoiceConfirmListening()
        }
    }

    fun setExpiryNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localRepository.editSettings { it.copy(expiryNotificationsEnabled = enabled) }
        }
    }

    fun setReminderChannel(channel: ReminderChannel) {
        viewModelScope.launch {
            localRepository.editSettings { it.copy(reminderChannel = channel) }
        }
    }

    fun setIncludePaymentLink(include: Boolean) {
        viewModelScope.launch {
            localRepository.editSettings { it.copy(includePaymentLink = include) }
        }
    }

    fun testVoiceFeedback() {
        val lang = uiState.value.settings.voiceLanguage
        val sampleText = VoiceLedgerParser.buildConfirmationSpeech(
            customerName = "Ramesh",
            amount = 180.0,
            type = TransactionType.CREDIT,
            language = lang
        )
        voiceController.speak(sampleText, lang)
    }

    // --- Search & Filters ---

    fun setFilter(filter: LedgerFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setInventoryFilter(filter: InventoryFilter) {
        _selectedInventoryFilter.value = filter
    }

    fun setInventoryCategory(category: String) {
        _selectedInventoryCategory.value = category
    }

    fun setInventorySearchQuery(query: String) {
        _inventorySearchQuery.value = query
    }

    // --- Customer Profiles, Quick Paid (Jama) & Customer Delete ---

    fun saveCustomerProfile(originalName: String?, customer: CustomerProfile) {
        val cleanName = customer.name.trim()
        if (cleanName.isBlank()) return

        val updatedCustomer = customer.copy(
            name = cleanName,
            phone = customer.phone.trim(),
            address = customer.address.trim(),
            notes = customer.notes.trim(),
            updatedAtMillis = System.currentTimeMillis()
        )
        val currentState = uiState.value
        val isExistingProfile = currentState.customerSummaries.any { it.profileId == updatedCustomer.id }
        val uid = cloudRepository.currentUser()?.uid

        unsyncedCustIds.add(updatedCustomer.id)
        deletedCustIds.remove(updatedCustomer.id)

        viewModelScope.launch {
            val renamedTxIds = mutableListOf<LedgerTransaction>()
            localRepository.editAllLedgerData { data ->
                val matchKey = (originalName ?: cleanName).trim().lowercase()
                val existingIdx = data.customers.indexOfFirst {
                    it.id == updatedCustomer.id || it.name.trim().lowercase() == matchKey
                }
                val resolvedCustomer = if (existingIdx >= 0) {
                    updatedCustomer.copy(id = data.customers[existingIdx].id)
                } else {
                    updatedCustomer
                }
                val nextCustomers = if (existingIdx >= 0) {
                    data.customers.toMutableList().apply { set(existingIdx, resolvedCustomer) }
                } else {
                    listOf(resolvedCustomer) + data.customers
                }

                val nextTxs = if (!originalName.isNullOrBlank()) {
                    data.transactions.map { tx ->
                        if (tx.customerName.trim().equals(originalName.trim(), ignoreCase = true)) {
                            renamedTxIds.add(tx)
                            tx.copy(
                                customerName = cleanName,
                                customerPhone = resolvedCustomer.phone.ifBlank { tx.customerPhone }
                            )
                        } else {
                            tx
                        }
                    }
                } else {
                    data.transactions
                }

                data.copy(customers = nextCustomers, transactions = nextTxs)
            }

            _successBanner.value = SuccessFeedbackBanner(
                title = "Customer Profile Saved",
                subtitle = "$cleanName's profile details have been updated."
            )

            if (uid != null) {
                val saveRes = cloudRepository.saveCustomerProfile(uid, updatedCustomer, isExisting = isExistingProfile)
                if (saveRes.isSuccess) {
                    unsyncedCustIds.remove(updatedCustomer.id)
                }
                if (!originalName.isNullOrBlank() && renamedTxIds.isNotEmpty()) {
                    cloudRepository.updateCustomerNameAcrossTransactions(
                        userId = uid,
                        oldName = originalName,
                        newName = cleanName,
                        newPhone = updatedCustomer.phone,
                        transactions = renamedTxIds
                    )
                }
            }
        }
    }

    fun deleteCustomer(customer: CustomerSummary) {
        val targetNameKey = customer.name.trim().lowercase()
        val matchingTxIds = uiState.value.allTransactions
            .filter { it.customerName.trim().lowercase() == targetNameKey }
            .map { it.id }

        customer.profileId?.let { id ->
            deletedCustIds.add(id)
            unsyncedCustIds.remove(id)
        }
        deletedTxIds.addAll(matchingTxIds)
        unsyncedTxIds.removeAll(matchingTxIds.toSet())

        val uid = cloudRepository.currentUser()?.uid
        viewModelScope.launch {
            var resolvedProfileId = customer.profileId
            localRepository.editAllLedgerData { data ->
                val matchingProfiles = data.customers.filter {
                    (customer.profileId != null && it.id == customer.profileId) ||
                        it.name.trim().lowercase() == targetNameKey
                }
                matchingProfiles.forEach { p ->
                    deletedCustIds.add(p.id)
                    unsyncedCustIds.remove(p.id)
                    if (resolvedProfileId == null) resolvedProfileId = p.id
                }
                val nextCustomers = data.customers.filterNot {
                    (customer.profileId != null && it.id == customer.profileId) ||
                        it.name.trim().lowercase() == targetNameKey
                }
                val nextTxs = data.transactions.filterNot {
                    it.customerName.trim().lowercase() == targetNameKey
                }
                data.copy(customers = nextCustomers, transactions = nextTxs)
            }

            _successBanner.value = SuccessFeedbackBanner(
                title = "Customer Deleted",
                subtitle = "${customer.name} and their khata records have been removed."
            )

            if (uid != null) {
                cloudRepository.deleteCustomerAndTransactions(
                    userId = uid,
                    customerId = resolvedProfileId,
                    transactionIds = matchingTxIds
                )
            }
        }
    }

    fun recordQuickCustomerPayment(
        customer: CustomerSummary,
        amount: Double,
        note: String
    ) {
        if (amount <= 0.0) return
        val finalNote = note.trim().ifBlank { "Payment received (Jama)" }
        confirmAndSaveTransaction(
            customerName = customer.name,
            customerPhone = customer.phone,
            amount = amount,
            type = TransactionType.PAID,
            itemsNote = finalNote
        )
    }

    // --- Inventory CRUD & Live Updates ---

    fun saveInventoryItem(item: InventoryItem) {
        val existing = uiState.value.allInventory
        val isUpdate = existing.any { it.id == item.id }
        val updatedItem = item.copy(updatedAtMillis = System.currentTimeMillis())

        unsyncedInvIds.add(updatedItem.id)
        deletedInvIds.remove(updatedItem.id)

        val uid = cloudRepository.currentUser()?.uid
        viewModelScope.launch {
            var latestList: List<InventoryItem> = emptyList()
            localRepository.editInventory { currentList ->
                val next = if (currentList.any { it.id == updatedItem.id }) {
                    currentList.map { if (it.id == updatedItem.id) updatedItem else it }
                } else {
                    listOf(updatedItem) + currentList
                }
                latestList = next
                next
            }

            val settings = uiState.value.settings
            val alertDays = settings.expiryAlertDays
            val status = updatedItem.expiryStatus(alertDays)
            val expiringList = latestList.filter {
                val s = it.expiryStatus(alertDays)
                s == ExpiryStatus.EXPIRED || s == ExpiryStatus.EXPIRING_SOON
            }

            if (settings.expiryNotificationsEnabled && (status == ExpiryStatus.EXPIRED || status == ExpiryStatus.EXPIRING_SOON)) {
                ExpiryNotificationHelper.postExpiryAlertNotification(
                    context = appContext,
                    expiringItems = expiringList,
                    alertWindowDays = alertDays
                )
                val days = updatedItem.daysUntilExpiry() ?: 0
                val expiryNote = when {
                    days < 0 -> "${updatedItem.name} is already expired!"
                    days == 0 -> "${updatedItem.name} expires today!"
                    else -> "${updatedItem.name} expires in $days ${if (days == 1) "day" else "days"}!"
                }
                _successBanner.value = SuccessFeedbackBanner(
                    title = "Expiry Alert Triggered",
                    subtitle = "$expiryNote Saved in inventory & notification sent."
                )
            } else {
                _successBanner.value = SuccessFeedbackBanner(
                    title = if (isUpdate) "Stock Updated Live" else "Item Added to Inventory",
                    subtitle = "${updatedItem.name} — ${Formatters.formatQuantity(updatedItem.quantity, updatedItem.unit)}"
                )
            }

            if (uid != null) {
                val res = cloudRepository.saveInventoryItem(uid, updatedItem, isExisting = isUpdate)
                if (res.isSuccess) {
                    unsyncedInvIds.remove(updatedItem.id)
                }
            }
        }
    }

    fun adjustInventoryQuantity(itemId: String, delta: Double) {
        val target = uiState.value.allInventory.firstOrNull { it.id == itemId } ?: return
        val nextQty = (target.quantity + delta).coerceAtLeast(0.0)
        val now = System.currentTimeMillis()

        unsyncedInvIds.add(itemId)
        val uid = cloudRepository.currentUser()?.uid

        viewModelScope.launch {
            localRepository.editInventory { currentList ->
                currentList.map { item ->
                    if (item.id == itemId) {
                        item.copy(quantity = nextQty, updatedAtMillis = now)
                    } else {
                        item
                    }
                }
            }

            if (uid != null) {
                val res = cloudRepository.updateInventoryQuantity(uid, itemId, nextQty)
                if (res.isSuccess) {
                    unsyncedInvIds.remove(itemId)
                }
            }
        }
    }

    fun deleteInventoryItem(itemId: String) {
        val targetName = uiState.value.allInventory.firstOrNull { it.id == itemId }?.name ?: "Item"
        deletedInvIds.add(itemId)
        unsyncedInvIds.remove(itemId)

        val uid = cloudRepository.currentUser()?.uid
        viewModelScope.launch {
            localRepository.editInventory { currentList ->
                currentList.filterNot { it.id == itemId }
            }

            _successBanner.value = SuccessFeedbackBanner(
                title = "Stock Item Deleted",
                subtitle = "$targetName has been removed from your inventory."
            )

            if (uid != null) {
                cloudRepository.deleteInventoryItem(uid, itemId)
            }
        }
    }

    fun sendExpiryNotificationNow(): Boolean {
        val state = uiState.value
        val expiring = state.expiringInventoryItems
        if (expiring.isEmpty()) {
            _successBanner.value = SuccessFeedbackBanner(
                title = "All Stock is Fresh",
                subtitle = "No items are expired or expiring within ${state.settings.expiryAlertDays} days."
            )
            return false
        }
        val posted = ExpiryNotificationHelper.postExpiryAlertNotification(
            context = appContext,
            expiringItems = expiring,
            alertWindowDays = state.settings.expiryAlertDays
        )
        _successBanner.value = SuccessFeedbackBanner(
            title = if (posted) "Expiry Notification Sent" else "In-App Expiry Alert Active",
            subtitle = "${expiring.size} ${if (expiring.size == 1) "item needs" else "items need"} attention in Inventory."
        )
        return posted
    }

    // --- Smart Auto-Stop Voice Capture -> Auto Hands-Free Confirmation ---

    fun openVoiceCaptureAndStartListening() {
        _showVoiceCaptureSheet.value = true
        _activeDraft.value = null
        startListeningForEntry()
    }

    fun openVoiceSheetWithoutMic() {
        stopAllVoiceCapture()
        _showVoiceCaptureSheet.value = true
        _activeDraft.value = null
        voiceController.clearError()
    }

    fun startListeningForEntry() {
        voiceConfirmDelayJob?.cancel()
        _voiceConfirmStage.value = VoiceConfirmStage.LISTENING_ENTRY
        val language = uiState.value.settings.voiceLanguage
        voiceController.startContinuousListening(
            language = language,
            onLiveUpdate = { liveTranscript ->
                val parsed = VoiceLedgerParser.parse(liveTranscript, uiState.value.allInventory)
                _activeDraft.value = parsed
                // Automatically turn off voice recognition & enable Hands-Free Mode
                // as soon as all 4 required details (Customer Name, Item, Quantity, Amount) are captured!
                if (parsed.isCompleteForAutoHandsFree &&
                    _voiceConfirmStage.value == VoiceConfirmStage.LISTENING_ENTRY
                ) {
                    triggerAutoStopAndEnableHandsFree(parsed)
                }
            },
            onSessionComplete = { finalTranscript ->
                val parsed = VoiceLedgerParser.parse(finalTranscript, uiState.value.allInventory)
                _activeDraft.value = parsed
                if (parsed.isCompleteForAutoHandsFree) {
                    triggerAutoStopAndEnableHandsFree(parsed)
                } else {
                    scheduleHandsFreeConfirmIfValid(parsed)
                }
            }
        )
    }

    /**
     * Automatically turns off entry voice recognition, enables Hands-Free Voice Save mode,
     * and smoothly transitions into Hands-Free Confirmation so the shopkeeper can say "Save" / "Haan".
     */
    private fun triggerAutoStopAndEnableHandsFree(parsed: ParsedLedgerEntry) {
        voiceConfirmDelayJob?.cancel()
        voiceController.stopListening()
        _activeDraft.value = parsed

        // Automatically enable Hands-Free mode
        setHandsFreeVoiceSave(true)

        _voiceConfirmStage.value = VoiceConfirmStage.READY_TO_VOICE_CONFIRM
        voiceConfirmDelayJob = viewModelScope.launch {
            delay(900)
            if (_showVoiceCaptureSheet.value &&
                _voiceConfirmStage.value == VoiceConfirmStage.READY_TO_VOICE_CONFIRM
            ) {
                startListeningForVoiceConfirmation()
            }
        }
    }

    fun stopListening() {
        voiceConfirmDelayJob?.cancel()
        if (_voiceConfirmStage.value == VoiceConfirmStage.LISTENING_ENTRY) {
            voiceController.finishContinuousSession()
            if (_voiceConfirmStage.value == VoiceConfirmStage.LISTENING_ENTRY) {
                _voiceConfirmStage.value = if (_activeDraft.value != null) {
                    VoiceConfirmStage.READY_TO_VOICE_CONFIRM
                } else {
                    VoiceConfirmStage.IDLE
                }
            }
        } else {
            voiceController.stopListening()
            _voiceConfirmStage.value = if (_activeDraft.value != null) {
                VoiceConfirmStage.READY_TO_VOICE_CONFIRM
            } else {
                VoiceConfirmStage.IDLE
            }
        }
    }

    fun pauseVoiceConfirmListening() {
        voiceConfirmDelayJob?.cancel()
        if (_voiceConfirmStage.value == VoiceConfirmStage.LISTENING_CONFIRM ||
            _voiceConfirmStage.value == VoiceConfirmStage.READY_TO_VOICE_CONFIRM
        ) {
            voiceController.stopListening()
            _voiceConfirmStage.value = VoiceConfirmStage.IDLE
        }
    }

    fun startListeningForVoiceConfirmation() {
        val draft = _activeDraft.value ?: return
        val amount = draft.amountText.toDoubleOrNull()
        if (draft.customerName.isBlank() || amount == null || amount <= 0.0) {
            _voiceConfirmStage.value = VoiceConfirmStage.IDLE
            return
        }

        voiceConfirmDelayJob?.cancel()
        _voiceConfirmStage.value = VoiceConfirmStage.LISTENING_CONFIRM
        val language = uiState.value.settings.voiceLanguage
        voiceController.startListening(language) { spokenCommand ->
            handleVoiceConfirmResponse(spokenCommand)
        }
    }

    fun handleVoiceConfirmResponse(spokenCommand: String) {
        val draft = _activeDraft.value ?: return
        when (VoiceLedgerParser.parseConfirmationCommand(spokenCommand)) {
            VoiceLedgerParser.VoiceConfirmCommand.CONFIRM_SAVE -> {
                val amount = draft.amountText.toDoubleOrNull() ?: return
                if (draft.customerName.isNotBlank() && amount > 0.0) {
                    confirmAndSaveTransaction(
                        customerName = draft.customerName,
                        customerPhone = draft.customerPhone,
                        amount = amount,
                        type = draft.type,
                        itemsNote = draft.itemsNote
                    )
                }
            }
            VoiceLedgerParser.VoiceConfirmCommand.RETRY -> {
                _activeDraft.value = null
                startListeningForEntry()
            }
            VoiceLedgerParser.VoiceConfirmCommand.CANCEL -> {
                dismissVoiceSheet()
            }
            VoiceLedgerParser.VoiceConfirmCommand.UNKNOWN -> {
                val reparsed = VoiceLedgerParser.parse(spokenCommand, uiState.value.allInventory)
                if (reparsed.customerName.isNotBlank() && reparsed.amountText.isNotBlank()) {
                    _activeDraft.value = reparsed
                    if (reparsed.isCompleteForAutoHandsFree) {
                        triggerAutoStopAndEnableHandsFree(reparsed)
                    } else {
                        scheduleHandsFreeConfirmIfValid(reparsed)
                    }
                } else {
                    _voiceConfirmStage.value = VoiceConfirmStage.READY_TO_VOICE_CONFIRM
                }
            }
        }
    }

    private fun scheduleHandsFreeConfirmIfValid(parsed: ParsedLedgerEntry) {
        val amount = parsed.amountText.toDoubleOrNull()
        val isValid = parsed.customerName.isNotBlank() && amount != null && amount > 0.0
        if (!isValid || !uiState.value.settings.handsFreeVoiceSave) {
            _voiceConfirmStage.value = VoiceConfirmStage.IDLE
            return
        }

        _voiceConfirmStage.value = VoiceConfirmStage.READY_TO_VOICE_CONFIRM
        voiceConfirmDelayJob?.cancel()
        voiceConfirmDelayJob = viewModelScope.launch {
            delay(900)
            if (_showVoiceCaptureSheet.value &&
                _voiceConfirmStage.value == VoiceConfirmStage.READY_TO_VOICE_CONFIRM &&
                uiState.value.settings.handsFreeVoiceSave
            ) {
                startListeningForVoiceConfirmation()
            }
        }
    }

    fun parseTypedOrSamplePhrase(phrase: String) {
        voiceConfirmDelayJob?.cancel()
        voiceController.stopListening()
        voiceController.clearError()
        val parsed = VoiceLedgerParser.parse(phrase, uiState.value.allInventory)
        _activeDraft.value = parsed
        _showVoiceCaptureSheet.value = true
        if (parsed.isCompleteForAutoHandsFree) {
            triggerAutoStopAndEnableHandsFree(parsed)
        } else {
            scheduleHandsFreeConfirmIfValid(parsed)
        }
    }

    fun openManualEntry(prefillCustomerName: String = "", prefillPhone: String = "") {
        stopAllVoiceCapture()
        _showVoiceCaptureSheet.value = true
        _activeDraft.value = ParsedLedgerEntry(
            rawTranscript = "",
            customerName = prefillCustomerName,
            customerPhone = prefillPhone,
            amountText = "",
            type = TransactionType.CREDIT,
            itemsNote = "",
            hasExplicitQuantity = false
        )
    }

    fun updateDraft(updated: ParsedLedgerEntry) {
        val enriched = updated.copy(
            hasExplicitQuantity = updated.hasExplicitQuantity ||
                ParsedLedgerEntry.containsExplicitQuantityToken(updated.itemsNote)
        )
        val wasListeningForEntry = _voiceConfirmStage.value == VoiceConfirmStage.LISTENING_ENTRY
        if (wasListeningForEntry && enriched.isCompleteForAutoHandsFree) {
            triggerAutoStopAndEnableHandsFree(enriched)
        } else {
            pauseVoiceConfirmListening()
            _activeDraft.value = enriched
        }
    }

    fun dismissVoiceSheet() {
        stopAllVoiceCapture()
        _showVoiceCaptureSheet.value = false
        _activeDraft.value = null
    }

    private fun stopAllVoiceCapture() {
        voiceConfirmDelayJob?.cancel()
        voiceController.stopListening()
        _voiceConfirmStage.value = VoiceConfirmStage.IDLE
    }

    // --- Ledger Transaction Save, Delete & Clear (Instant Local + Background Cloud Sync) ---

    fun confirmAndSaveTransaction(
        customerName: String,
        customerPhone: String,
        amount: Double,
        type: TransactionType,
        itemsNote: String
    ) {
        val cleanName = customerName.trim()
        if (cleanName.isBlank() || amount <= 0.0) return

        stopAllVoiceCapture()

        val finalNote = itemsNote.trim().ifBlank {
            if (type == TransactionType.PAID) "Payment received" else "General store items"
        }

        val currentState = uiState.value
        val existingCustomerPhone = currentState.customerSummaries
            .firstOrNull { it.name.trim().equals(cleanName, ignoreCase = true) }
            ?.phone.orEmpty()
        val resolvedPhone = customerPhone.trim().ifBlank { existingCustomerPhone }

        val newTx = LedgerTransaction(
            customerName = cleanName,
            customerPhone = resolvedPhone,
            amount = amount,
            type = type,
            itemsNote = finalNote,
            timestampMillis = System.currentTimeMillis()
        )

        unsyncedTxIds.add(newTx.id)
        deletedTxIds.remove(newTx.id)

        val uid = cloudRepository.currentUser()?.uid
        viewModelScope.launch {
            var appliedDeductions: List<StockDeductionPreview> = emptyList()
            localRepository.editAllLedgerData { data ->
                val deductions = InventoryMatcher.computeDeductions(finalNote, data.inventory)
                appliedDeductions = deductions
                deductions.forEach { d -> unsyncedInvIds.add(d.itemId) }
                val updatedTransactions = listOf(newTx) + data.transactions
                val updatedInventory = InventoryMatcher.applyDeductions(data.inventory, deductions)
                data.copy(
                    transactions = updatedTransactions,
                    inventory = updatedInventory
                )
            }

            val settings = uiState.value.settings
            val spokenText = VoiceLedgerParser.buildConfirmationSpeech(
                customerName = cleanName,
                amount = amount,
                type = type,
                language = settings.voiceLanguage
            )

            if (settings.ttsConfirmationEnabled) {
                voiceController.speak(spokenText, settings.voiceLanguage)
            }

            val stockUpdateSummary = if (appliedDeductions.isNotEmpty()) {
                val summaryText = appliedDeductions.joinToString(", ") {
                    "${it.itemName} -${Formatters.formatQuantity(it.deductAmount, it.unit)}"
                }
                "\nLive stock updated: $summaryText"
            } else {
                ""
            }

            _showVoiceCaptureSheet.value = false
            _activeDraft.value = null
            _successBanner.value = SuccessFeedbackBanner(
                title = if (type == TransactionType.CREDIT) {
                    "${Formatters.formatRupees(amount)} Credit Saved"
                } else {
                    "${Formatters.formatRupees(amount)} Payment Recorded"
                },
                subtitle = spokenText + stockUpdateSummary
            )

            if (uid != null) {
                val res = cloudRepository.addTransactionAndDeductStock(uid, newTx, appliedDeductions)
                if (res.isSuccess) {
                    unsyncedTxIds.remove(newTx.id)
                    appliedDeductions.forEach { d -> unsyncedInvIds.remove(d.itemId) }
                }
            }
        }
    }

    fun deleteTransaction(id: String) {
        val target = uiState.value.allTransactions.firstOrNull { it.id == id }
        deletedTxIds.add(id)
        unsyncedTxIds.remove(id)

        val uid = cloudRepository.currentUser()?.uid
        viewModelScope.launch {
            localRepository.editTransactions { list ->
                list.filterNot { it.id == id }
            }

            _successBanner.value = SuccessFeedbackBanner(
                title = "Entry Deleted",
                subtitle = if (target != null) {
                    "Removed ${Formatters.formatRupees(target.amount)} (${target.customerName}) from Khata."
                } else {
                    "Transaction removed from Khata."
                }
            )

            if (uid != null) {
                cloudRepository.deleteTransaction(uid, id)
            }
        }
    }

    fun clearAllTransactions() {
        val uid = cloudRepository.currentUser()?.uid
        val txIds = uiState.value.allTransactions.map { it.id }
        deletedTxIds.addAll(txIds)
        unsyncedTxIds.clear()

        viewModelScope.launch {
            localRepository.saveTransactions(emptyList())
            _successBanner.value = SuccessFeedbackBanner(
                title = "Ledger Cleared",
                subtitle = "All transactions have been removed from your ledger."
            )
            if (uid != null && txIds.isNotEmpty()) {
                cloudRepository.clearAllTransactions(uid, txIds)
            }
        }
    }

    // --- Payment Reminders ---

    fun openReminderSheet(transaction: LedgerTransaction) {
        _reminderTarget.value = transaction
    }

    fun openReminderForCustomer(customer: CustomerSummary) {
        val syntheticTx = LedgerTransaction(
            customerName = customer.name,
            customerPhone = customer.phone,
            amount = customer.netBalance.coerceAtLeast(0.0),
            type = TransactionType.CREDIT,
            itemsNote = "Total outstanding khata balance"
        )
        _reminderTarget.value = syntheticTx
    }

    fun dismissReminderSheet() {
        _reminderTarget.value = null
    }

    fun sendPaymentReminder(
        context: Context,
        transaction: LedgerTransaction,
        phoneOverride: String,
        channel: ReminderChannel
    ) {
        val currentState = uiState.value
        val finalPhone = phoneOverride.ifBlank { transaction.customerPhone }
        val message = ReminderIntentHelper.buildReminderMessage(
            customerName = transaction.customerName,
            amount = transaction.amount,
            itemsNote = transaction.itemsNote,
            profile = currentState.profile,
            includePaymentLink = currentState.settings.includePaymentLink && currentState.profile.hasValidUpiId
        )

        ReminderIntentHelper.launchReminderIntent(
            context = context,
            channel = channel,
            customerPhone = finalPhone,
            message = message
        )

        val existsInLedger = currentState.allTransactions.any { it.id == transaction.id }
        if (existsInLedger) {
            val uid = cloudRepository.currentUser()?.uid
            viewModelScope.launch {
                localRepository.editTransactions { list ->
                    list.map { tx ->
                        if (tx.id == transaction.id) {
                            tx.copy(reminderSent = true, customerPhone = finalPhone)
                        } else {
                            tx
                        }
                    }
                }
                if (uid != null) {
                    cloudRepository.markReminderSent(uid, transaction.id, finalPhone)
                }
            }
        }

        _reminderTarget.value = null
        _successBanner.value = SuccessFeedbackBanner(
            title = "Reminder Sent via ${channel.label}",
            subtitle = "Payment reminder for ${Formatters.formatRupees(transaction.amount)} prepared for ${transaction.customerName}."
        )
    }

    fun dismissSuccessBanner() {
        _successBanner.value = null
    }

    // --- Computations ---

    private fun computeSummary(transactions: List<LedgerTransaction>): DailyLedgerSummary {
        var creditToday = 0.0
        var paidToday = 0.0
        var totalCredit = 0.0
        var totalPaid = 0.0

        transactions.forEach { tx ->
            val today = Formatters.isToday(tx.timestampMillis)
            if (tx.type == TransactionType.CREDIT) {
                totalCredit += tx.amount
                if (today) creditToday += tx.amount
            } else {
                totalPaid += tx.amount
                if (today) paidToday += tx.amount
            }
        }

        return DailyLedgerSummary(
            creditGivenToday = creditToday,
            receivedToday = paidToday,
            totalOutstandingBalance = (totalCredit - totalPaid).coerceAtLeast(0.0),
            totalCreditAllTime = totalCredit,
            totalPaidAllTime = totalPaid
        )
    }

    private fun computeCustomerSummaries(
        transactions: List<LedgerTransaction>,
        savedProfiles: List<CustomerProfile>
    ): List<CustomerSummary> {
        val txGroups = transactions.groupBy { it.customerName.trim().lowercase() }
        val profileByKey = savedProfiles.associateBy { it.name.trim().lowercase() }
        val allKeys = (txGroups.keys + profileByKey.keys).filter { it.isNotBlank() }.toSet()

        return allKeys.map { key ->
            val group = txGroups[key].orEmpty()
            val saved = profileByKey[key]
            val latestTx = group.maxByOrNull { it.timestampMillis }
            val credit = group.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
            val paid = group.filter { it.type == TransactionType.PAID }.sumOf { it.amount }
            val txPhone = group.firstOrNull { it.customerPhone.isNotBlank() }?.customerPhone.orEmpty()

            CustomerSummary(
                profileId = saved?.id,
                name = saved?.name?.ifBlank { null } ?: latestTx?.customerName ?: key,
                phone = saved?.phone?.ifBlank { null } ?: txPhone,
                address = saved?.address.orEmpty(),
                notes = saved?.notes.orEmpty(),
                totalCredit = credit,
                totalPaid = paid,
                netBalance = credit - paid,
                transactionCount = group.size,
                lastActivityMillis = latestTx?.timestampMillis ?: saved?.updatedAtMillis ?: System.currentTimeMillis()
            )
        }.sortedWith(
            compareByDescending<CustomerSummary> { it.netBalance }
                .thenByDescending { it.lastActivityMillis }
        )
    }

    private fun filterTransactions(
        transactions: List<LedgerTransaction>,
        filter: LedgerFilter,
        query: String
    ): List<LedgerTransaction> {
        val q = query.trim().lowercase()
        return transactions.filter { tx ->
            val matchesFilter = when (filter) {
                LedgerFilter.ALL -> true
                LedgerFilter.CREDIT -> tx.type == TransactionType.CREDIT
                LedgerFilter.PAID -> tx.type == TransactionType.PAID
            }
            val matchesQuery = q.isBlank() ||
                tx.customerName.lowercase().contains(q) ||
                tx.itemsNote.lowercase().contains(q) ||
                tx.amount.toInt().toString().contains(q)
            matchesFilter && matchesQuery
        }
    }

    private fun filterInventory(
        items: List<InventoryItem>,
        filter: InventoryFilter,
        category: String,
        query: String,
        alertDays: Int
    ): List<InventoryItem> {
        val q = query.trim().lowercase()
        return items.filter { item ->
            val matchesFilter = when (filter) {
                InventoryFilter.ALL -> true
                InventoryFilter.EXPIRING -> {
                    val status = item.expiryStatus(alertDays)
                    status == ExpiryStatus.EXPIRED || status == ExpiryStatus.EXPIRING_SOON
                }
                InventoryFilter.LOW_STOCK -> item.isLowStock
            }
            val matchesCategory = category == "All" || item.category == category
            val matchesQuery = q.isBlank() ||
                item.name.lowercase().contains(q) ||
                item.aliases.lowercase().contains(q) ||
                item.category.lowercase().contains(q)
            matchesFilter && matchesCategory && matchesQuery
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceConfirmDelayJob?.cancel()
        cloudListenersJob?.cancel()
        voiceController.release()
    }

    private data class AuthSlice(
        val isAuthResolved: Boolean = false,
        val firebaseUid: String? = null,
        val firebaseEmail: String = ""
    )

    private data class AuthAndOverridesSlice(
        val auth: AuthSlice,
        val themeModeOverride: ThemeMode?,
        val handsFreeOverride: Boolean?
    )

    private data class LedgerInteractionSlice(
        val filter: LedgerFilter,
        val query: String,
        val activeDraft: ParsedLedgerEntry?,
        val showVoiceCaptureSheet: Boolean,
        val reminderTarget: LedgerTransaction?
    )

    private data class InventoryInteractionSlice(
        val filter: InventoryFilter,
        val category: String,
        val query: String,
        val voiceConfirmStage: VoiceConfirmStage
    )

    private data class FeedbackSlice(
        val successBanner: SuccessFeedbackBanner?,
        val authError: String?,
        val isAuthLoading: Boolean,
        val voiceState: VoiceRecognitionUiState
    )
}
