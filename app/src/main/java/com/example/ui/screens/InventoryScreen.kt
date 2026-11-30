package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.rememberDatePickerState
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
import com.example.data.ExpiryStatus
import com.example.data.Formatters
import com.example.data.InventoryCategories
import com.example.data.InventoryFilter
import com.example.data.InventoryItem
import com.example.data.InventoryUnits
import com.example.ui.theme.LocalLedgerColors
import java.util.UUID

@Composable
fun InventoryScreen(
    allInventory: List<InventoryItem>,
    filteredInventory: List<InventoryItem>,
    expiringItems: List<InventoryItem>,
    lowStockCount: Int,
    alertWindowDays: Int,
    selectedFilter: InventoryFilter,
    selectedCategory: String,
    searchQuery: String,
    onFilterChange: (InventoryFilter) -> Unit,
    onCategoryChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSaveItem: (InventoryItem) -> Unit,
    onAdjustQuantity: (itemId: String, delta: Double) -> Unit,
    onDeleteItem: (itemId: String) -> Unit,
    onSendExpiryNotification: () -> Unit
) {
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<InventoryItem?>(null) }
    val ledgerColors = LocalLedgerColors.current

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
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            // Header & Summary Metrics
            item(key = "inventory_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Inventory (Stock)",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Auto-updates whenever customers buy items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (expiringItems.isNotEmpty()) {
                            IconButton(
                                onClick = onSendExpiryNotification,
                                modifier = Modifier.testTag("inventory_notify_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = "Send expiry alert notification",
                                    tint = ledgerColors.udhaarText
                                )
                            }
                        }
                    }

                    // 3 Summary Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StockSummaryPill(
                            label = "Total Items",
                            value = allInventory.size.toString(),
                            accent = MaterialTheme.colorScheme.secondary,
                            bg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            selected = selectedFilter == InventoryFilter.ALL,
                            onClick = { onFilterChange(InventoryFilter.ALL) },
                            modifier = Modifier.weight(1f)
                        )
                        StockSummaryPill(
                            label = "Expiring",
                            value = expiringItems.size.toString(),
                            accent = ledgerColors.udhaarText,
                            bg = ledgerColors.udhaarContainer,
                            selected = selectedFilter == InventoryFilter.EXPIRING,
                            onClick = { onFilterChange(InventoryFilter.EXPIRING) },
                            modifier = Modifier.weight(1f)
                        )
                        StockSummaryPill(
                            label = "Low Stock",
                            value = lowStockCount.toString(),
                            accent = ledgerColors.goldAccent,
                            bg = ledgerColors.goldSoft,
                            selected = selectedFilter == InventoryFilter.LOW_STOCK,
                            onClick = { onFilterChange(InventoryFilter.LOW_STOCK) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Prominent In-App Expiry Alert Banner
                    AnimatedVisibility(visible = expiringItems.isNotEmpty()) {
                        ExpiryAlertBannerCard(
                            expiringItems = expiringItems,
                            alertWindowDays = alertWindowDays,
                            onViewExpiring = { onFilterChange(InventoryFilter.EXPIRING) },
                            onSendNotification = onSendExpiryNotification
                        )
                    }
                }
            }

            // Search & Category Filters
            item(key = "inventory_search_filters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search atta, doodh, oil, category…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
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
                            .testTag("inventory_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (listOf("All") + InventoryCategories).forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { onCategoryChange(cat) },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            }

            if (filteredInventory.isEmpty()) {
                item(key = "empty_inventory") {
                    EmptyInventoryCard(
                        hasItemsInStore = allInventory.isNotEmpty(),
                        onAddClick = {
                            editingItem = null
                            showAddSheet = true
                        }
                    )
                }
            } else {
                items(items = filteredInventory, key = { it.id }) { item ->
                    InventoryItemCard(
                        item = item,
                        alertWindowDays = alertWindowDays,
                        onDecrease = { onAdjustQuantity(item.id, -1.0) },
                        onIncrease = { onAdjustQuantity(item.id, 1.0) },
                        onEdit = {
                            editingItem = item
                            showAddSheet = true
                        },
                        onDelete = { pendingDeleteItem = item },
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Add Item FAB
        ExtendedFloatingActionButton(
            onClick = {
                editingItem = null
                showAddSheet = true
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = "Add inventory item") },
            text = { Text("Add Stock", fontWeight = FontWeight.Bold) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
                .testTag("add_inventory_fab")
        )
    }

    if (showAddSheet) {
        AddEditInventorySheet(
            initialItem = editingItem,
            onSave = { saved ->
                onSaveItem(saved)
                showAddSheet = false
                editingItem = null
            },
            onDismiss = {
                showAddSheet = false
                editingItem = null
            }
        )
    }

    if (pendingDeleteItem != null) {
        val target = pendingDeleteItem!!
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Remove Stock Item?") },
            text = { Text("Delete ${target.name} (${Formatters.formatQuantity(target.quantity, target.unit)}) from your shop inventory?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(target.id)
                        pendingDeleteItem = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StockSummaryPill(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) BorderStroke(1.8.dp, accent) else null,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ExpiryAlertBannerCard(
    expiringItems: List<InventoryItem>,
    alertWindowDays: Int,
    onViewExpiring: () -> Unit,
    onSendNotification: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val expiredCount = expiringItems.count { it.expiryStatus(alertWindowDays) == ExpiryStatus.EXPIRED }
    val soonCount = expiringItems.size - expiredCount

    val headline = when {
        expiredCount > 0 && soonCount > 0 -> "$expiredCount expired • $soonCount expiring soon"
        expiredCount > 0 -> "$expiredCount ${if (expiredCount == 1) "item has" else "items have"} expired!"
        else -> "$soonCount ${if (soonCount == 1) "item is" else "items are"} expiring within $alertWindowDays days"
    }

    val previewNames = expiringItems.take(3).joinToString(", ") { item ->
        val days = item.daysUntilExpiry() ?: 0
        val tag = when {
            days < 0 -> "expired"
            days == 0 -> "today"
            else -> "${days}d left"
        }
        "${item.name} ($tag)"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ledgerColors.udhaarContainer),
        border = BorderStroke(1.2.dp, ledgerColors.udhaarText.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onViewExpiring)
            .testTag("expiry_alert_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = ledgerColors.udhaarText.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "Expiry warning",
                            tint = ledgerColors.udhaarText,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ledgerColors.udhaarText
                    )
                    Text(
                        text = previewNames,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onSendNotification != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onSendNotification,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = ledgerColors.udhaarText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Send Phone Alert",
                            color = ledgerColors.udhaarText,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryItemCard(
    item: InventoryItem,
    alertWindowDays: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val expiryStatus = item.expiryStatus(alertWindowDays)
    val daysLeft = item.daysUntilExpiry()

    val (expiryBadgeText, expiryBadgeColor, expiryBadgeBg) = when (expiryStatus) {
        ExpiryStatus.EXPIRED -> Triple(
            "Expired ${-(daysLeft ?: 0)}d ago",
            ledgerColors.udhaarText,
            ledgerColors.udhaarContainer
        )
        ExpiryStatus.EXPIRING_SOON -> Triple(
            if (daysLeft == 0) "Expires Today!" else "Expires in ${daysLeft}d",
            ledgerColors.udhaarText,
            ledgerColors.udhaarContainer
        )
        ExpiryStatus.SAFE -> Triple(
            "Exp: ${Formatters.formatShortDate(item.expiryDateMillis!!)}",
            ledgerColors.jamaText,
            ledgerColors.jamaContainer
        )
        ExpiryStatus.NONE -> Triple(
            "No expiry set",
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            width = if (expiryStatus == ExpiryStatus.EXPIRED || expiryStatus == ExpiryStatus.EXPIRING_SOON) 1.4.dp else 1.dp,
            color = if (expiryStatus == ExpiryStatus.EXPIRED || expiryStatus == ExpiryStatus.EXPIRING_SOON) {
                ledgerColors.udhaarText.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("inventory_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (item.isLowStock) {
                            Surface(
                                color = ledgerColors.goldSoft,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Low Stock",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ledgerColors.goldAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(item.category)
                            if (item.unitPrice > 0) {
                                append(" • ${Formatters.formatRupees(item.unitPrice)}/${item.unit}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Quick Quantity Stepper
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDecrease)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(18.dp))
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = Formatters.formatQuantity(item.quantity, item.unit),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onIncrease)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase quantity", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Bottom Row: Expiry Date Badge + Edit/Delete Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = expiryBadgeBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = expiryBadgeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = expiryBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = expiryBadgeColor
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("inventory_edit_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit item",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("inventory_delete_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete item",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyInventoryCard(
    hasItemsInStore: Boolean,
    onAddClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Text(
                text = if (hasItemsInStore) "No matching stock items" else "Add Your Shop Inventory",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hasItemsInStore) {
                    "Try clearing your search or switching filters above."
                } else {
                    "Add items like Atta, Doodh, Cheeni, or Oil with quantities and expiry dates. When a customer buys them in Khata, stock decreases automatically!"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hasItemsInStore) {
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add First Item", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddEditInventorySheet(
    initialItem: InventoryItem?,
    onSave: (InventoryItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(initialItem) { mutableStateOf(initialItem?.name.orEmpty()) }
    var aliases by remember(initialItem) { mutableStateOf(initialItem?.aliases.orEmpty()) }
    var category by remember(initialItem) { mutableStateOf(initialItem?.category ?: InventoryCategories.first()) }
    var quantityText by remember(initialItem) {
        mutableStateOf(
            initialItem?.quantity?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            }.orEmpty()
        )
    }
    var unit by remember(initialItem) { mutableStateOf(initialItem?.unit ?: "kg") }
    var priceText by remember(initialItem) {
        mutableStateOf(
            initialItem?.unitPrice?.takeIf { it > 0 }?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            }.orEmpty()
        )
    }
    var lowThresholdText by remember(initialItem) {
        mutableStateOf(
            (initialItem?.lowStockThreshold ?: 5.0).let {
                if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
            }
        )
    }
    var expiryMillis by remember(initialItem) { mutableStateOf(initialItem?.expiryDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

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
                Text(
                    text = if (initialItem != null) "Edit Stock Item" else "Add Inventory Item",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Item Name *") },
                placeholder = { Text("e.g., Atta, Doodh, Cheeni, Mustard Oil") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inv_name_input")
            )

            OutlinedTextField(
                value = aliases,
                onValueChange = { aliases = it },
                label = { Text("Voice Keywords / Hindi Name (Optional)") },
                placeholder = { Text("e.g., aata, wheat flour, आटा") },
                supportingText = { Text("Helps auto-deduct stock when you speak customer entries") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InventoryCategories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { input ->
                        quantityText = input.filter { it.isDigit() || it == '.' }
                        error = null
                    },
                    label = { Text("Quantity *") },
                    placeholder = { Text("e.g., 25") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inv_quantity_input")
                )

                OutlinedTextField(
                    value = priceText,
                    onValueChange = { input -> priceText = input.filter { it.isDigit() || it == '.' } },
                    label = { Text("Price / $unit (₹)") },
                    placeholder = { Text("Optional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Text("Unit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InventoryUnits.forEach { u ->
                    FilterChip(
                        selected = unit == u,
                        onClick = { unit = u },
                        label = { Text(u) }
                    )
                }
            }

            // Expiry Date Picker Row
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = expiryMillis?.let { Formatters.formatShortDate(it) }.orEmpty(),
                    onValueChange = {},
                    label = { Text("Expiry Date (For Alert Notification)") },
                    placeholder = { Text("Tap to pick expiry date") },
                    leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (expiryMillis != null) {
                                IconButton(onClick = { expiryMillis = null }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear expiry date")
                                }
                            }
                            TextButton(onClick = { showDatePicker = true }) {
                                Text("Pick")
                            }
                        }
                    },
                    readOnly = true,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inv_expiry_input")
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { showDatePicker = true }
                )
            }

            OutlinedTextField(
                value = lowThresholdText,
                onValueChange = { input -> lowThresholdText = input.filter { it.isDigit() || it == '.' } },
                label = { Text("Low Stock Warning Below ($unit)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (error != null) {
                Text(
                    text = error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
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
                    onClick = {
                        val qty = quantityText.toDoubleOrNull()
                        when {
                            name.trim().isBlank() -> error = "Please enter the item name."
                            qty == null || qty < 0.0 -> error = "Please enter a valid stock quantity."
                            else -> {
                                onSave(
                                    InventoryItem(
                                        id = initialItem?.id ?: UUID.randomUUID().toString(),
                                        name = name.trim(),
                                        aliases = aliases.trim(),
                                        category = category,
                                        quantity = qty,
                                        unit = unit,
                                        unitPrice = priceText.toDoubleOrNull() ?: 0.0,
                                        lowStockThreshold = lowThresholdText.toDoubleOrNull() ?: 5.0,
                                        expiryDateMillis = expiryMillis
                                    )
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .height(52.dp)
                        .testTag("inv_save_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (initialItem != null) "Update Stock" else "Save Item", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = expiryMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        expiryMillis = pickerState.selectedDateMillis
                        showDatePicker = false
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
