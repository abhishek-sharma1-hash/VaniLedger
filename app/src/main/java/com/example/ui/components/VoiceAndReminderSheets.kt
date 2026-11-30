package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Whatsapp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.InventoryItem
import com.example.data.LedgerTransaction
import com.example.data.ParsedLedgerEntry
import com.example.data.ReminderChannel
import com.example.data.StockDeductionPreview
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.VoiceLanguage
import com.example.ui.theme.LocalLedgerColors
import com.example.viewmodel.SuccessFeedbackBanner
import com.example.viewmodel.VoiceConfirmStage
import com.example.voice.ReminderIntentHelper
import com.example.voice.VoiceLedgerParser
import com.example.voice.VoiceRecognitionUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCaptureAndConfirmSheet(
    voiceState: VoiceRecognitionUiState,
    voiceConfirmStage: VoiceConfirmStage,
    selectedLanguage: VoiceLanguage,
    handsFreeEnabled: Boolean,
    draft: ParsedLedgerEntry?,
    inventoryItems: List<InventoryItem>,
    stockDeductions: List<StockDeductionPreview>,
    onLanguageChange: (VoiceLanguage) -> Unit,
    onToggleHandsFree: (Boolean) -> Unit,
    onStartListeningEntry: () -> Unit,
    onStartListeningConfirm: () -> Unit,
    onStopListening: () -> Unit,
    onVoiceConfirmCommand: (String) -> Unit,
    onParsePhrase: (String) -> Unit,
    onUpdateDraft: (ParsedLedgerEntry) -> Unit,
    onConfirmSave: (name: String, phone: String, amount: Double, type: TransactionType, items: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ledgerColors = LocalLedgerColors.current

    var phraseInput by remember(draft?.rawTranscript) {
        mutableStateOf(draft?.rawTranscript.orEmpty())
    }
    var customerName by remember(draft) { mutableStateOf(draft?.customerName.orEmpty()) }
    var customerPhone by remember(draft) { mutableStateOf(draft?.customerPhone.orEmpty()) }
    var amountText by remember(draft) { mutableStateOf(draft?.amountText.orEmpty()) }
    var itemsNote by remember(draft) { mutableStateOf(draft?.itemsNote.orEmpty()) }
    var txType by remember(draft) { mutableStateOf(draft?.type ?: TransactionType.CREDIT) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val syncManualEdit: (
        nextName: String,
        nextPhone: String,
        nextAmount: String,
        nextType: TransactionType,
        nextItems: String
    ) -> Unit = { n, p, a, t, i ->
        onUpdateDraft(
            ParsedLedgerEntry(
                rawTranscript = phraseInput,
                customerName = n,
                customerPhone = p,
                amountText = a,
                type = t,
                itemsNote = i,
                hasExplicitQuantity = ParsedLedgerEntry.containsExplicitQuantityToken(i)
            )
        )
    }

    val liveDraftCheck = remember(customerName, amountText, itemsNote, draft?.hasExplicitQuantity) {
        ParsedLedgerEntry(
            customerName = customerName,
            amountText = amountText,
            itemsNote = itemsNote,
            hasExplicitQuantity = draft?.hasExplicitQuantity == true ||
                ParsedLedgerEntry.containsExplicitQuantityToken(itemsNote)
        )
    }

    val pulseTransition = rememberInfiniteTransition(label = "sheet_mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val isConfirmListening = voiceConfirmStage == VoiceConfirmStage.LISTENING_CONFIRM
    val isEntryListening = voiceState.isListening && !isConfirmListening
    val isReadyToConfirmByVoice = voiceConfirmStage == VoiceConfirmStage.READY_TO_VOICE_CONFIRM || isConfirmListening
    val hasValidDraft = customerName.trim().isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isConfirmListening -> "Hands-Free: Say “Save” or “Haan”"
                            isEntryListening -> "Listening…"
                            else -> "Voice & Smart Entry"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Auto-stops & enables Hands-Free once Name, Item, Qty & Amount are captured",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close voice entry")
                }
            }

            // Quick Tri-Language Selector (Hinglish | Hindi | English)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = selectedLanguage == lang,
                        onClick = { onLanguageChange(lang) },
                        label = {
                            Text(
                                text = lang.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedLanguage == lang) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_lang_${lang.name.lowercase()}")
                    )
                }
            }

            // Hands-Free Voice Save Toggle Strip
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Hands-Free Voice Save",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Check fields & say “Save” or “Haan” — no button press needed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = handsFreeEnabled,
                        onCheckedChange = onToggleHandsFree,
                        modifier = Modifier.testTag("hands_free_voice_save_switch")
                    )
                }
            }

            // Live Hands-Free Voice Confirmation Card (appears right after parsing a valid entry)
            AnimatedVisibility(visible = hasValidDraft && handsFreeEnabled && !isEntryListening) {
                Surface(
                    color = if (isConfirmListening) ledgerColors.jamaContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = if (isConfirmListening) ledgerColors.jamaText else MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hands_free_confirm_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
                                if (isConfirmListening) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(ledgerColors.jamaText.copy(alpha = 0.25f))
                                    )
                                }
                                Surface(
                                    color = if (isConfirmListening) ledgerColors.jamaButtonBg else MaterialTheme.colorScheme.primary,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (isConfirmListening) onStopListening() else onStartListeningConfirm()
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isConfirmListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                                            contentDescription = "Voice confirmation mic",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isConfirmListening) {
                                        "Listening… Boliye “Save” / “Haan” / “Theek hai”"
                                    } else if (isReadyToConfirmByVoice) {
                                        "Check details below — Ready for voice save!"
                                    } else {
                                        "Tap mic to confirm by voice"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isConfirmListening) ledgerColors.jamaText else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Say “Save” or “Haan” to save • “Dobara” to re-speak • “Cancel” to close",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SuggestionChip(
                                onClick = { onVoiceConfirmCommand("Haan save karo") },
                                icon = {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = ledgerColors.jamaText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("“Haan / Save”", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.testTag("voice_cmd_save_chip")
                            )
                            SuggestionChip(
                                onClick = { onVoiceConfirmCommand("Dobara") },
                                label = { Text("“Dobara”") },
                                modifier = Modifier.testTag("voice_cmd_retry_chip")
                            )
                            SuggestionChip(
                                onClick = { onVoiceConfirmCommand("Cancel") },
                                label = { Text("“Cancel”") },
                                modifier = Modifier.testTag("voice_cmd_cancel_chip")
                            )
                        }
                    }
                }
            }

            // Smart Auto-Stop Mic Control Panel (NO timer — auto-stops when all 4 details are captured)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Live 4-Detail Capture Checklist (Customer Name, Item, Quantity, Amount)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_required_fields_checklist"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RequiredFieldBadge(
                            label = "Name",
                            captured = liveDraftCheck.hasValidName,
                            modifier = Modifier.weight(1f)
                        )
                        RequiredFieldBadge(
                            label = "Item",
                            captured = liveDraftCheck.hasValidItem,
                            modifier = Modifier.weight(1f)
                        )
                        RequiredFieldBadge(
                            label = "Qty",
                            captured = liveDraftCheck.hasValidQuantity,
                            modifier = Modifier.weight(1f)
                        )
                        RequiredFieldBadge(
                            label = "Amount",
                            captured = liveDraftCheck.hasValidAmount,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(86.dp)) {
                        if (isEntryListening) {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(ledgerColors.udhaarButtonBg.copy(alpha = 0.24f))
                            )
                        }
                        Surface(
                            color = if (isEntryListening) ledgerColors.udhaarButtonBg else MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (voiceState.isListening) onStopListening() else onStartListeningEntry()
                                }
                                .testTag("sheet_mic_toggle_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isEntryListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = if (isEntryListening) "Stop listening" else "Start listening",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    val liveTranscript = voiceState.partialTranscript.ifBlank { draft?.rawTranscript.orEmpty() }
                    if (liveTranscript.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "“$liveTranscript”",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Text(
                            text = if (isEntryListening) {
                                "Speak Customer Name, Item, Quantity & Amount (auto-stops when complete)"
                            } else {
                                "Tap mic to speak or pick a quick phrase below"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!voiceState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = voiceState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // Quick Voice Phrase Parser Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = phraseInput,
                            onValueChange = { phraseInput = it },
                            placeholder = { Text("Or type sentence to extract keywords…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_phrase_input")
                        )
                        Button(
                            onClick = {
                                if (phraseInput.isNotBlank()) {
                                    onParsePhrase(phraseInput)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("parse_phrase_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = "Auto parse", modifier = Modifier.size(18.dp))
                        }
                    }

                    // One-tap sample phrases
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceLedgerParser.sampleVoicePhrases.forEachIndexed { idx, sample ->
                            SuggestionChip(
                                onClick = {
                                    phraseInput = sample
                                    onParsePhrase(sample)
                                },
                                label = {
                                    Text(
                                        text = sample.take(34) + if (sample.length > 34) "…" else "",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("sample_phrase_chip_$idx")
                            )
                        }
                    }
                }
            }

            // Live Auto-Inventory Stock Deduction Preview (shown for BOTH Credit & Paid item sales)
            AnimatedVisibility(visible = stockDeductions.isNotEmpty()) {
                Surface(
                    color = ledgerColors.jamaContainer,
                    border = BorderStroke(1.dp, ledgerColors.jamaText.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_stock_deduction_preview")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = null,
                                tint = ledgerColors.jamaText,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Live Inventory Auto-Update",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ledgerColors.jamaText
                            )
                        }
                        stockDeductions.forEach { d ->
                            Text(
                                text = "• ${d.itemName}: -${Formatters.formatQuantity(d.deductAmount, d.unit)} (${Formatters.formatQuantity(d.previousQuantity, d.unit)} → ${Formatters.formatQuantity(d.remainingQuantity, d.unit)})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "Extracted Keywords (Edit if needed)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Credit (Udhaar) vs Paid (Jama) Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TypeToggleChip(
                    label = "Credit • Udhaar",
                    selected = txType == TransactionType.CREDIT,
                    activeColor = ledgerColors.udhaarText,
                    activeContainer = ledgerColors.udhaarContainer,
                    onClick = {
                        txType = TransactionType.CREDIT
                        syncManualEdit(customerName, customerPhone, amountText, TransactionType.CREDIT, itemsNote)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_type_credit")
                )
                TypeToggleChip(
                    label = "Paid • Jama",
                    selected = txType == TransactionType.PAID,
                    activeColor = ledgerColors.jamaText,
                    activeContainer = ledgerColors.jamaContainer,
                    onClick = {
                        txType = TransactionType.PAID
                        syncManualEdit(customerName, customerPhone, amountText, TransactionType.PAID, itemsNote)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_type_paid")
                )
            }

            // Editable Fallback Fields
            OutlinedTextField(
                value = customerName,
                onValueChange = {
                    customerName = it
                    validationError = null
                    syncManualEdit(it, customerPhone, amountText, txType, itemsNote)
                },
                label = { Text("Customer Name *") },
                placeholder = { Text("e.g., Ramesh") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("entry_customer_name_input")
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    amountText = filtered
                    validationError = null
                    syncManualEdit(customerName, customerPhone, filtered, txType, itemsNote)
                },
                label = { Text("Amount (₹) *") },
                placeholder = { Text("e.g., 180") },
                leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("entry_amount_input")
            )

            // Quick Inventory Item Picker Chips for instant live stock deduction
            if (inventoryItems.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Quick Add from Your Stock:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        inventoryItems.take(12).forEach { stockItem ->
                            SuggestionChip(
                                onClick = {
                                    val piece = "1 ${stockItem.unit} ${stockItem.name}"
                                    val nextNote = if (itemsNote.isBlank()) piece else "$itemsNote, $piece"
                                    itemsNote = nextNote
                                    syncManualEdit(customerName, customerPhone, amountText, txType, nextNote)
                                },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "${stockItem.name} (${Formatters.formatQuantity(stockItem.quantity, stockItem.unit)})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = itemsNote,
                onValueChange = {
                    itemsNote = it
                    syncManualEdit(customerName, customerPhone, amountText, txType, it)
                },
                label = { Text("Products / Items") },
                placeholder = { Text("e.g., 2 kg Atta, 1 packet Doodh") },
                leadingIcon = { Icon(Icons.Filled.ShoppingBag, contentDescription = null) },
                singleLine = false,
                maxLines = 2,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("entry_items_input")
            )

            OutlinedTextField(
                value = customerPhone,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() }.take(10)
                    customerPhone = filtered
                    syncManualEdit(customerName, filtered, amountText, txType, itemsNote)
                },
                label = { Text("Customer Phone (Optional)") },
                placeholder = { Text("10-digit number for WhatsApp / SMS") },
                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("entry_phone_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Manual Confirm & Save CTA (always high-contrast white text)
            Button(
                onClick = {
                    val parsedAmount = amountText.toDoubleOrNull()
                    when {
                        customerName.trim().isBlank() -> validationError = "Please enter the customer's name."
                        parsedAmount == null || parsedAmount <= 0.0 -> validationError = "Please enter a valid amount in ₹."
                        else -> onConfirmSave(customerName, customerPhone, parsedAmount, txType, itemsNote)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (txType == TransactionType.CREDIT) ledgerColors.udhaarButtonBg else ledgerColors.jamaButtonBg,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("confirm_save_entry_button")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (txType == TransactionType.CREDIT) "Confirm & Save Credit" else "Confirm & Save Payment",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun RequiredFieldBadge(
    label: String,
    captured: Boolean,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val bgColor = if (captured) ledgerColors.jamaContainer else MaterialTheme.colorScheme.surface
    val borderColor = if (captured) ledgerColors.jamaText.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
    val textColor = if (captured) ledgerColors.jamaText else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (captured) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "$label captured",
                    tint = textColor,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (captured) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TypeToggleChip(
    label: String,
    selected: Boolean,
    activeColor: Color,
    activeContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) activeContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) activeColor else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentReminderSheet(
    transaction: LedgerTransaction,
    profile: UserProfile,
    defaultChannel: ReminderChannel,
    includePaymentLink: Boolean,
    onSendReminder: (phone: String, channel: ReminderChannel) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ledgerColors = LocalLedgerColors.current
    var selectedChannel by remember(transaction) { mutableStateOf(defaultChannel) }
    var phone by remember(transaction) { mutableStateOf(transaction.customerPhone) }

    val effectiveIncludeLink = includePaymentLink && profile.hasValidUpiId

    val messagePreview = remember(transaction, profile, effectiveIncludeLink) {
        ReminderIntentHelper.buildReminderMessage(
            customerName = transaction.customerName,
            amount = transaction.amount,
            itemsNote = transaction.itemsNote,
            profile = profile,
            includePaymentLink = effectiveIncludeLink
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Send Payment Reminder",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${transaction.customerName} • ${Formatters.formatRupees(transaction.amount)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close reminder sheet")
                }
            }

            // Explicit notice when no UPI ID is configured
            if (!profile.hasValidUpiId) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("no_upi_link_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "No UPI ID added yet — no payment link will be sent. Add your UPI ID in Settings → Edit Details to enable UPI links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedChannel == ReminderChannel.WHATSAPP,
                    onClick = { selectedChannel = ReminderChannel.WHATSAPP },
                    leadingIcon = { Icon(Icons.Filled.Whatsapp, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("WhatsApp") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reminder_channel_whatsapp")
                )
                FilterChip(
                    selected = selectedChannel == ReminderChannel.SMS,
                    onClick = { selectedChannel = ReminderChannel.SMS },
                    leadingIcon = { Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("SMS") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reminder_channel_sms")
                )
            }

            OutlinedTextField(
                value = phone,
                onValueChange = { input -> phone = input.filter { it.isDigit() }.take(10) },
                label = { Text("Customer Mobile Number (Optional)") },
                placeholder = { Text("Enter 10-digit number or pick in app") },
                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_phone_input")
            )

            Text(
                text = "Pre-filled Message Preview",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = messagePreview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(14.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onSendReminder(phone, selectedChannel) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ledgerColors.jamaButtonBg,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.6f)
                        .height(52.dp)
                        .testTag("send_reminder_confirm_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Send ${selectedChannel.label}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun SuccessCheckmarkBanner(
    banner: SuccessFeedbackBanner?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(banner?.timestamp) {
        if (banner != null) {
            delay(4500)
            onDismiss()
        }
    }

    val ledgerColors = LocalLedgerColors.current

    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        if (banner != null) {
            val bgColor = if (banner.isError) ledgerColors.udhaarButtonBg else ledgerColors.jamaButtonBg
            Surface(
                color = bgColor,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable(onClick = onDismiss)
                    .testTag("success_checkmark_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.22f),
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (banner.isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                                contentDescription = if (banner.isError) "Error" else "Success",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = banner.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = banner.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss notification",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
