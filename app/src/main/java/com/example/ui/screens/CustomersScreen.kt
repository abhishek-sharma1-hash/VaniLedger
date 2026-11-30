package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomerProfile
import com.example.data.CustomerSummary
import com.example.data.Formatters
import com.example.data.LedgerTransaction
import com.example.data.TransactionType
import com.example.ui.theme.LocalLedgerColors
import java.util.UUID

@Composable
fun CustomersScreen(
    customers: List<CustomerSummary>,
    allTransactions: List<LedgerTransaction>,
    onSaveCustomerProfile: (originalName: String?, CustomerProfile) -> Unit,
    onDeleteCustomer: (CustomerSummary) -> Unit,
    onRecordQuickPayment: (CustomerSummary, Double, String) -> Unit,
    onAddEntryForCustomer: (name: String, phone: String) -> Unit,
    onRemindCustomer: (CustomerSummary) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCustomerKey by remember { mutableStateOf<String?>(null) }
    var showAddCustomerSheet by remember { mutableStateOf(false) }
    var quickPayTarget by remember { mutableStateOf<CustomerSummary?>(null) }
    var pendingDeleteCustomer by remember { mutableStateOf<CustomerSummary?>(null) }

    val filteredCustomers = remember(customers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) customers else customers.filter {
            it.name.lowercase().contains(q) ||
                it.phone.contains(q) ||
                it.address.lowercase().contains(q)
        }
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
            contentPadding = PaddingValues(bottom = 112.dp)
        ) {
            item(key = "customers_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Customers (Grahak)",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (customers.isEmpty()) {
                            "Tap + Add Customer or add a ledger entry to track balances"
                        } else {
                            "${customers.size} customer profiles • Tap any card to view or edit profile"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (customers.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search customer name, phone, or address…") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customers_search_input")
                        )
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item(key = "empty_customers") {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.People,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (searchQuery.isNotBlank()) "No Matching Customer" else "No Customers Yet",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Try another name or phone number."
                                } else {
                                    "Add a customer profile directly or record a transaction in Khata to track customer balances."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(items = filteredCustomers, key = { it.profileId ?: it.name.lowercase() }) { customer ->
                    val isDue = customer.netBalance > 0.0
                    val statusColor = if (isDue) ledgerColors.udhaarText else ledgerColors.jamaText
                    val statusBg = if (isDue) ledgerColors.udhaarContainer else ledgerColors.jamaContainer

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { selectedCustomerKey = customer.profileId ?: customer.name.trim().lowercase() }
                            .testTag("customer_card_${customer.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = statusBg,
                                    shape = CircleShape,
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = customer.name.trim().take(2).uppercase(),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = customer.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "View and edit profile",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    if (customer.phone.isNotBlank()) {
                                        Text(
                                            text = "+91 ${customer.phone}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${customer.transactionCount} entries • Last: ${Formatters.formatTimestamp(customer.lastActivityMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatRupees(kotlin.math.abs(customer.netBalance)),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    )
                                    Text(
                                        text = when {
                                            customer.netBalance > 0 -> "Due (Udhaar)"
                                            customer.netBalance < 0 -> "Advance"
                                            else -> "Settled"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusColor
                                    )
                                }
                            }

                            // Primary Action Row: Paid (Jama) button on EVERY customer card + Add Entry + Remind
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { quickPayTarget = customer },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ledgerColors.jamaButtonBg,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("customer_paid_button_${customer.name.lowercase()}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Paid (Jama)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onAddEntryForCustomer(customer.name, customer.phone) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("customer_add_entry_button_${customer.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Add Entry",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }

                                if (isDue) {
                                    OutlinedButton(
                                        onClick = { onRemindCustomer(customer) },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .testTag("customer_remind_button_${customer.name.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send reminder",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { pendingDeleteCustomer = customer },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("customer_delete_button_${customer.name.lowercase()}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete customer ${customer.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Action Button to add a new customer profile directly
        ExtendedFloatingActionButton(
            onClick = { showAddCustomerSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
            text = { Text("Add Customer", fontWeight = FontWeight.Bold) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_customer_fab")
        )
    }

    // View & Edit Customer Profile Modal Sheet (always reads live customer summary)
    val activeProfileTarget = remember(customers, selectedCustomerKey) {
        val key = selectedCustomerKey ?: return@remember null
        customers.firstOrNull { (it.profileId ?: it.name.trim().lowercase()) == key }
    }
    if (activeProfileTarget != null) {
        val customerTxs = remember(allTransactions, activeProfileTarget.name) {
            allTransactions.filter {
                it.customerName.trim().equals(activeProfileTarget.name.trim(), ignoreCase = true)
            }
        }
        CustomerProfileSheet(
            customer = activeProfileTarget,
            transactions = customerTxs,
            onSaveProfile = { updated ->
                onSaveCustomerProfile(activeProfileTarget.name, updated)
                selectedCustomerKey = null
            },
            onDeleteCustomer = {
                selectedCustomerKey = null
                pendingDeleteCustomer = activeProfileTarget
            },
            onRecordPaid = {
                selectedCustomerKey = null
                quickPayTarget = activeProfileTarget
            },
            onAddEntry = {
                selectedCustomerKey = null
                onAddEntryForCustomer(activeProfileTarget.name, activeProfileTarget.phone)
            },
            onRemind = {
                selectedCustomerKey = null
                onRemindCustomer(activeProfileTarget)
            },
            onDismiss = { selectedCustomerKey = null }
        )
    }

    // Create New Customer Sheet
    if (showAddCustomerSheet) {
        CustomerProfileSheet(
            customer = null,
            transactions = emptyList(),
            onSaveProfile = { newCustomer ->
                onSaveCustomerProfile(null, newCustomer)
                showAddCustomerSheet = false
            },
            onDeleteCustomer = null,
            onRecordPaid = {},
            onAddEntry = {},
            onRemind = {},
            onDismiss = { showAddCustomerSheet = false }
        )
    }

    // Quick Paid (Jama) Dialog triggered from any customer card
    val payTarget = quickPayTarget
    if (payTarget != null) {
        QuickPaymentDialog(
            customer = payTarget,
            onConfirm = { amount, note ->
                onRecordQuickPayment(payTarget, amount, note)
                quickPayTarget = null
            },
            onDismiss = { quickPayTarget = null }
        )
    }

    // Delete Customer Confirmation Dialog
    val deleteTarget = pendingDeleteCustomer
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteCustomer = null },
            title = {
                Text(
                    text = "Delete Customer?",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Remove ${deleteTarget.name} and all ${deleteTarget.transactionCount} linked khata ${if (deleteTarget.transactionCount == 1) "entry" else "entries"}?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomer(deleteTarget)
                        pendingDeleteCustomer = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_customer_button")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCustomer = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerProfileSheet(
    customer: CustomerSummary?,
    transactions: List<LedgerTransaction>,
    onSaveProfile: (CustomerProfile) -> Unit,
    onDeleteCustomer: (() -> Unit)?,
    onRecordPaid: () -> Unit,
    onAddEntry: () -> Unit,
    onRemind: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ledgerColors = LocalLedgerColors.current
    val isNewCustomer = customer == null

    var name by remember(customer) { mutableStateOf(customer?.name.orEmpty()) }
    var phone by remember(customer) { mutableStateOf(customer?.phone.orEmpty()) }
    var address by remember(customer) { mutableStateOf(customer?.address.orEmpty()) }
    var notes by remember(customer) { mutableStateOf(customer?.notes.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isNewCustomer) "New Customer Profile" else "Customer Profile",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isNewCustomer) {
                            "Save customer contact details for quick khata & reminders"
                        } else {
                            "View balance, edit profile details, or record payment"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close customer profile")
                }
            }

            if (customer != null) {
                val isDue = customer.netBalance > 0.0
                val statusColor = if (isDue) ledgerColors.udhaarText else ledgerColors.jamaText
                val statusBg = if (isDue) ledgerColors.udhaarContainer else ledgerColors.jamaContainer

                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isDue) "Outstanding Due (Udhaar)" else if (customer.netBalance < 0) "Advance Balance" else "Account Settled",
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = Formatters.formatRupees(kotlin.math.abs(customer.netBalance)),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Total Udhaar: ${Formatters.formatRupees(customer.totalCredit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Total Jama: ${Formatters.formatRupees(customer.totalPaid)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Quick actions inside Customer Profile
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRecordPaid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ledgerColors.jamaButtonBg,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paid (Jama)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onAddEntry,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Entry", style = MaterialTheme.typography.labelMedium)
                    }
                    if (isDue) {
                        OutlinedButton(
                            onClick = onRemind,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reminder", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "Edit Details",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    validationError = null
                },
                label = { Text("Customer Name *") },
                placeholder = { Text("e.g., Ramesh Kumar") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_profile_name_input")
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { input -> phone = input.filter { it.isDigit() }.take(10) },
                label = { Text("Mobile Number") },
                placeholder = { Text("10-digit WhatsApp / SMS number") },
                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_profile_phone_input")
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address / Locality (Optional)") },
                placeholder = { Text("e.g., Gali No. 4, Gandhi Nagar") },
                leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_profile_address_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (Optional)") },
                placeholder = { Text("e.g., Monthly billing on 1st") },
                leadingIcon = { Icon(Icons.Filled.Notes, contentDescription = null) },
                maxLines = 2,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_profile_notes_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isBlank()) {
                        validationError = "Customer name is required."
                    } else {
                        onSaveProfile(
                            CustomerProfile(
                                id = customer?.profileId ?: UUID.randomUUID().toString(),
                                name = trimmedName,
                                phone = phone.trim(),
                                address = address.trim(),
                                notes = notes.trim()
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("customer_profile_save_button")
            ) {
                Text(
                    text = if (isNewCustomer) "Create Customer Profile" else "Save Profile Changes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!isNewCustomer && onDeleteCustomer != null) {
                OutlinedButton(
                    onClick = onDeleteCustomer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("customer_profile_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Delete Customer & Khata History",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (transactions.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Khata History (${transactions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                transactions.take(15).forEach { tx ->
                    val isCredit = tx.type == TransactionType.CREDIT
                    val color = if (isCredit) ledgerColors.udhaarText else ledgerColors.jamaText
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.itemsNote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatTimestamp(tx.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Formatters.formatRupees(tx.amount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = color
                                )
                                Text(
                                    text = if (isCredit) "Udhaar" else "Jama",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPaymentDialog(
    customer: CustomerSummary,
    onConfirm: (amount: Double, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val initialAmount = remember(customer) {
        if (customer.netBalance > 0.0) {
            if (customer.netBalance % 1.0 == 0.0) customer.netBalance.toInt().toString()
            else customer.netBalance.toString()
        } else {
            ""
        }
    }
    var amountText by remember(customer) { mutableStateOf(initialAmount) }
    var note by remember(customer) { mutableStateOf("Payment received (Jama)") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Mark Paid (Jama)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (customer.netBalance > 0.0) {
                        "Record payment from ${customer.name}. Current due: ${Formatters.formatRupees(customer.netBalance)}"
                    } else {
                        "Record a payment / advance received from ${customer.name}."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        amountText = input.filter { it.isDigit() || it == '.' }
                        error = null
                    },
                    label = { Text("Amount Paid (₹) *") },
                    leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_paid_amount_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Payment Note") },
                    placeholder = { Text("Cash / UPI payment received") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_paid_note_input")
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        error = "Please enter a valid payment amount."
                    } else {
                        onConfirm(amt, note)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ledgerColors.jamaButtonBg,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("quick_paid_confirm_button")
            ) {
                Text("Save Payment", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
