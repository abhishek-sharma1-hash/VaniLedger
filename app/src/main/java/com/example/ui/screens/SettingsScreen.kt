package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Whatsapp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.data.ProfileImageHelper
import com.example.data.ReminderChannel
import com.example.data.ThemeMode
import com.example.data.UserProfile
import com.example.data.VoiceLanguage
import com.example.voice.VoiceLedgerParser

@Composable
fun SettingsScreen(
    profile: UserProfile,
    settings: AppSettings,
    isSignedIn: Boolean,
    isAuthLoading: Boolean,
    onPickProfilePhoto: () -> Unit,
    onEditProfileClick: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onVoiceLanguageChange: (VoiceLanguage) -> Unit,
    onTtsToggle: (Boolean) -> Unit,
    onHandsFreeToggle: (Boolean) -> Unit,
    onExpiryNotificationsToggle: (Boolean) -> Unit,
    onSendExpiryAlertNow: () -> Unit,
    onTestVoiceClick: () -> Unit,
    onReminderChannelChange: (ReminderChannel) -> Unit,
    onIncludePaymentLinkToggle: (Boolean) -> Unit,
    onClearAllTransactions: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (password: String) -> Unit
) {
    var showProfileDetailsDialog by remember { mutableStateOf(false) }
    var showVoiceGuideDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val avatarBitmap = remember(profile.profilePhotoBase64) {
        ProfileImageHelper.decodeBase64ToImageBitmap(profile.profilePhotoBase64)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "settings_title") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 16.dp)
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Manage your profile, shop details, theme & voice preferences",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. User Profile Card with Photo Picker, Profile Preview & Edit Details
            item(key = "user_profile_card") {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_profile_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Profile Photo Avatar with Camera Edit Badge
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clickable(onClick = onPickProfilePhoto)
                                    .testTag("settings_profile_photo_picker")
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(68.dp)
                                ) {
                                    if (avatarBitmap != null) {
                                        Image(
                                            bitmap = avatarBitmap,
                                            contentDescription = "Profile photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = profile.initials,
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape,
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .size(26.dp)
                                        .align(Alignment.BottomEnd)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.CameraAlt,
                                            contentDescription = "Change profile photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.fullName.ifBlank { "Shopkeeper" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (profile.username.isNotBlank()) {
                                    Text(
                                        text = "@${profile.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = profile.email.ifBlank { "No email added" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tap photo to change picture",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.clickable(onClick = onPickProfilePhoto)
                                )
                            }
                        }

                        HorizontalDivider()

                        // Key User & Store Details Preview
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DetailLine(Icons.Filled.Phone, "Phone", if (profile.phoneNumber.isNotBlank()) "+91 ${profile.phoneNumber}" else "Not set")
                            DetailLine(Icons.Filled.CalendarMonth, "Date of Birth", profile.dateOfBirth.ifBlank { "Not set" })
                            DetailLine(Icons.Filled.Storefront, "Store", "${profile.storeName.ifBlank { "My Kirana Store" }} (${profile.storeCategory})")
                            if (profile.storeAddress.isNotBlank() || profile.storeCity.isNotBlank()) {
                                DetailLine(
                                    Icons.Filled.LocationOn,
                                    "Address",
                                    listOf(profile.storeAddress, profile.storeCity).filter { it.isNotBlank() }.joinToString(", ")
                                )
                            }
                            DetailLine(
                                Icons.Filled.AccountBalanceWallet,
                                "UPI ID",
                                if (profile.hasValidUpiId) profile.upiId else "Not added (UPI payment links disabled)"
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showProfileDetailsDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_view_profile_button")
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("My Profile")
                            }
                            Button(
                                onClick = onEditProfileClick,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_edit_profile_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Details")
                            }
                        }
                    }
                }
            }

            // 2. Appearance Section (Light Mode / Dark Mode / System)
            item(key = "appearance_section") {
                SettingsSectionCard(title = "Appearance & Theme") {
                    Text(
                        text = "Choose how the app looks on your phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ThemeOptionTile(
                            label = "Light",
                            icon = Icons.Filled.LightMode,
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_mode_light")
                        )
                        ThemeOptionTile(
                            label = "Dark",
                            icon = Icons.Filled.DarkMode,
                            selected = settings.themeMode == ThemeMode.DARK,
                            onClick = { onThemeModeChange(ThemeMode.DARK) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_mode_dark")
                        )
                        ThemeOptionTile(
                            label = "System",
                            icon = Icons.Filled.BrightnessAuto,
                            selected = settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_mode_system")
                        )
                    }
                }
            }

            // 3. Voice & Audio Section (Hinglish, Hindi, English)
            item(key = "voice_audio_section") {
                SettingsSectionCard(title = "Voice & Audio Feedback") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Voice Recognition Language",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = settings.voiceLanguage.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.voiceLanguage == lang,
                                onClick = { onVoiceLanguageChange(lang) },
                                label = { Text(lang.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voice_lang_${lang.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    SettingsSwitchRow(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "Hands-Free Voice Save",
                        subtitle = "After checking parsed details, say “Save” or “Haan” to save without pressing a button",
                        checked = settings.handsFreeVoiceSave,
                        onCheckedChange = onHandsFreeToggle,
                        testTag = "settings_hands_free_switch"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingsSwitchRow(
                        icon = Icons.Filled.VolumeUp,
                        title = "Spoken Confirmation",
                        subtitle = "Speak confirmation aloud after saving each khata entry",
                        checked = settings.ttsConfirmationEnabled,
                        onCheckedChange = onTtsToggle,
                        testTag = "tts_confirmation_switch"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onTestVoiceClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("test_voice_button")
                    ) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Spoken Audio Confirmation")
                    }
                }
            }

            // 3.5 Stock Expiry Alerts Section
            item(key = "expiry_alerts_section") {
                SettingsSectionCard(title = "Inventory & Expiry Alerts") {
                    SettingsSwitchRow(
                        icon = Icons.Filled.CalendarMonth,
                        title = "Expiry Date Notifications",
                        subtitle = "Alert in-app and in phone notifications when items expire within ${settings.expiryAlertDays} days",
                        checked = settings.expiryNotificationsEnabled,
                        onCheckedChange = onExpiryNotificationsToggle,
                        testTag = "expiry_notifications_switch"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onSendExpiryAlertNow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("settings_test_expiry_alert_button")
                    ) {
                        Text("Check & Send Expiry Notification Now")
                    }
                }
            }

            // 4. Reminders & Messaging Section (UPI link strictly gated on valid UPI ID)
            item(key = "reminders_section") {
                SettingsSectionCard(title = "Customer Reminders") {
                    Text(
                        text = "Preferred Reminder App",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = settings.reminderChannel == ReminderChannel.WHATSAPP,
                            onClick = { onReminderChannelChange(ReminderChannel.WHATSAPP) },
                            leadingIcon = { Icon(Icons.Filled.Whatsapp, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("WhatsApp") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = settings.reminderChannel == ReminderChannel.SMS,
                            onClick = { onReminderChannelChange(ReminderChannel.SMS) },
                            leadingIcon = { Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("SMS") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    SettingsSwitchRow(
                        icon = Icons.Filled.Link,
                        title = "Include UPI Payment Link",
                        subtitle = if (profile.hasValidUpiId) {
                            "Attach UPI link (${profile.upiId}) in WhatsApp / SMS reminders"
                        } else {
                            "Add your UPI ID in Edit Details first to enable UPI payment links"
                        },
                        checked = settings.includePaymentLink && profile.hasValidUpiId,
                        enabled = profile.hasValidUpiId,
                        onCheckedChange = onIncludePaymentLinkToggle,
                        testTag = "include_payment_link_switch"
                    )
                }
            }

            // 5. Help, Data, Log Out & Delete Account Actions
            item(key = "account_section") {
                SettingsSectionCard(title = "Help & Account") {
                    SettingsClickableRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = "Voice Commands Guide",
                        subtitle = "See Hinglish, Hindi & English phrases you can speak",
                        onClick = { showVoiceGuideDialog = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsClickableRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = "Clear Ledger Entries",
                        subtitle = "Remove all recorded transactions from your khata",
                        iconTint = MaterialTheme.colorScheme.error,
                        onClick = { showClearConfirmDialog = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsClickableRow(
                        icon = Icons.Filled.DeleteForever,
                        title = "Delete Account",
                        subtitle = if (isSignedIn) {
                            "Permanently delete your account and all khata, customer & inventory data"
                        } else {
                            "Clear all local profile, khata & inventory data from this phone"
                        },
                        iconTint = MaterialTheme.colorScheme.error,
                        testTag = "settings_delete_account_row",
                        onClick = { showDeleteAccountDialog = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Button(
                        onClick = {
                            if (isSignedIn) {
                                showSignOutDialog = true
                            } else {
                                onSignOut()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSignedIn) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
                            contentColor = if (isSignedIn) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(
                            imageVector = if (isSignedIn) Icons.AutoMirrored.Filled.Logout else Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSignedIn) "Log Out" else "Sign In / Create Account",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item(key = "version_footer") {
                Text(
                    text = "VaniLedger • Version 1.1",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                )
            }
        }
    }

    // Full Profile Details Modal
    if (showProfileDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDetailsDialog = false },
            title = { Text("User & Store Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailLine(Icons.Filled.Person, "Full Name", profile.fullName.ifBlank { "—" })
                    DetailLine(Icons.Filled.Person, "Username", if (profile.username.isNotBlank()) "@${profile.username}" else "—")
                    DetailLine(Icons.Filled.Email, "Email", profile.email.ifBlank { "—" })
                    DetailLine(Icons.Filled.Phone, "Phone", if (profile.phoneNumber.isNotBlank()) "+91 ${profile.phoneNumber}" else "—")
                    DetailLine(Icons.Filled.CalendarMonth, "Date of Birth", profile.dateOfBirth.ifBlank { "—" })
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DetailLine(Icons.Filled.Storefront, "Store Name", profile.storeName.ifBlank { "—" })
                    DetailLine(Icons.Filled.Storefront, "Category", profile.storeCategory.ifBlank { "—" })
                    DetailLine(Icons.Filled.LocationOn, "Address", listOf(profile.storeAddress, profile.storeCity).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" })
                    DetailLine(Icons.Filled.AccountBalanceWallet, "UPI ID", profile.upiId.ifBlank { "Not added" })
                    if (profile.gstin.isNotBlank()) DetailLine(Icons.Filled.Storefront, "GSTIN", profile.gstin)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showProfileDetailsDialog = false
                        onEditProfileClick()
                    }
                ) {
                    Text("Edit Profile")
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDetailsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Voice Guide Dialog
    if (showVoiceGuideDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceGuideDialog = false },
            title = { Text("Voice Entry Examples") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Speak naturally — only Customer Name, Product + Quantity, and Amount are captured (extra filler words are ignored):",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    VoiceLedgerParser.sampleVoicePhrases.forEach { sample ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "“$sample”",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoiceGuideDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }

    // Clear Ledger Confirmation
    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear All Entries?") },
            text = { Text("This will remove all transactions from your current khata list. Your profile and store details will stay saved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAllTransactions()
                    }
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Sign Out Confirmation
    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Log Out?") },
            text = { Text("You will be returned to the login screen.") },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    }
                ) {
                    Text("Log Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Account Confirmation Dialog (with Password re-authentication when signed in)
    if (showDeleteAccountDialog) {
        var password by remember { mutableStateOf("") }
        var showPassword by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isAuthLoading) showDeleteAccountDialog = false },
            title = {
                Text(
                    text = "Delete Account Permanently?",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isSignedIn) {
                            "This will permanently delete your account, profile, customer list, inventory, and all khata entries. This action cannot be undone."
                        } else {
                            "This will permanently clear all local profile, customer, inventory, and khata records on this phone."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isSignedIn) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorText = null
                            },
                            label = { Text("Confirm Your Password *") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle password visibility"
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_account_password_input")
                        )
                    }
                    if (errorText != null) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isAuthLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    onClick = {
                        if (isSignedIn && password.isBlank()) {
                            errorText = "Please enter your password to confirm account deletion."
                        } else {
                            showDeleteAccountDialog = false
                            onDeleteAccount(password)
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    if (isAuthLoading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Delete Forever", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isAuthLoading,
                    onClick = { showDeleteAccountDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ThemeOptionTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailLine(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsClickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val baseModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 8.dp)

    Row(
        modifier = if (testTag != null) baseModifier.testTag(testTag) else baseModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (iconTint == MaterialTheme.colorScheme.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
