package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.vaniLedgerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vaniledger_local_store"
)

data class PersistedAppData(
    val isRegistrationComplete: Boolean = false,
    val profile: UserProfile = UserProfile(),
    val settings: AppSettings = AppSettings(),
    val transactions: List<LedgerTransaction> = emptyList(),
    val inventory: List<InventoryItem> = emptyList(),
    val customers: List<CustomerProfile> = emptyList()
)

/**
 * Stores device-local app preferences (theme, language, voice & alert settings) and
 * local offline preview data when the shopkeeper skips sign-in.
 */
class VaniLedgerRepository(private val context: Context) {

    private object Keys {
        val IS_REGISTERED = booleanPreferencesKey("is_registered")
        val PROFILE_JSON = stringPreferencesKey("profile_json")
        val SETTINGS_JSON = stringPreferencesKey("settings_json")
        val TRANSACTIONS_JSON = stringPreferencesKey("transactions_json")
        val INVENTORY_JSON = stringPreferencesKey("inventory_json")
        val CUSTOMERS_JSON = stringPreferencesKey("customers_json")
        val LEGACY_SAVED_PASSWORD = stringPreferencesKey("saved_password")
        val LEGACY_IS_SIGNED_IN = booleanPreferencesKey("is_signed_in")
    }

    val appDataFlow: Flow<PersistedAppData> = context.vaniLedgerDataStore.data.map { prefs ->
        val profile = parseProfile(prefs[Keys.PROFILE_JSON])
        val settings = parseSettings(prefs[Keys.SETTINGS_JSON])
        val transactions = parseTransactions(prefs[Keys.TRANSACTIONS_JSON])
        val inventory = parseInventory(prefs[Keys.INVENTORY_JSON])
        val customers = parseCustomers(prefs[Keys.CUSTOMERS_JSON])
        PersistedAppData(
            isRegistrationComplete = prefs[Keys.IS_REGISTERED] ?: false,
            profile = profile,
            settings = settings,
            transactions = transactions,
            inventory = inventory,
            customers = customers
        )
    }

    suspend fun completeRegistration(profile: UserProfile) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.PROFILE_JSON] = encodeProfile(profile)
            prefs[Keys.IS_REGISTERED] = true
        }
    }

    suspend fun updateProfile(profile: UserProfile) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.PROFILE_JSON] = encodeProfile(profile)
        }
    }

    suspend fun updateSettings(settings: AppSettings) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.SETTINGS_JSON] = encodeSettings(settings)
        }
    }

    suspend fun editSettings(transform: (AppSettings) -> AppSettings) {
        context.vaniLedgerDataStore.edit { prefs ->
            val current = parseSettings(prefs[Keys.SETTINGS_JSON])
            prefs[Keys.SETTINGS_JSON] = encodeSettings(transform(current))
        }
    }

    suspend fun saveTransactions(transactions: List<LedgerTransaction>) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.TRANSACTIONS_JSON] = encodeTransactions(transactions)
        }
    }

    suspend fun editTransactions(transform: (List<LedgerTransaction>) -> List<LedgerTransaction>) {
        context.vaniLedgerDataStore.edit { prefs ->
            val current = parseTransactions(prefs[Keys.TRANSACTIONS_JSON])
            prefs[Keys.TRANSACTIONS_JSON] = encodeTransactions(transform(current))
        }
    }

    suspend fun saveInventory(items: List<InventoryItem>) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.INVENTORY_JSON] = encodeInventory(items)
        }
    }

    suspend fun editInventory(transform: (List<InventoryItem>) -> List<InventoryItem>) {
        context.vaniLedgerDataStore.edit { prefs ->
            val current = parseInventory(prefs[Keys.INVENTORY_JSON])
            prefs[Keys.INVENTORY_JSON] = encodeInventory(transform(current))
        }
    }

    suspend fun saveCustomers(customers: List<CustomerProfile>) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.CUSTOMERS_JSON] = encodeCustomers(customers)
        }
    }

    suspend fun editCustomers(transform: (List<CustomerProfile>) -> List<CustomerProfile>) {
        context.vaniLedgerDataStore.edit { prefs ->
            val current = parseCustomers(prefs[Keys.CUSTOMERS_JSON])
            prefs[Keys.CUSTOMERS_JSON] = encodeCustomers(transform(current))
        }
    }

    suspend fun editAllLedgerData(transform: (PersistedAppData) -> PersistedAppData) {
        context.vaniLedgerDataStore.edit { prefs ->
            val current = PersistedAppData(
                isRegistrationComplete = prefs[Keys.IS_REGISTERED] ?: false,
                profile = parseProfile(prefs[Keys.PROFILE_JSON]),
                settings = parseSettings(prefs[Keys.SETTINGS_JSON]),
                transactions = parseTransactions(prefs[Keys.TRANSACTIONS_JSON]),
                inventory = parseInventory(prefs[Keys.INVENTORY_JSON]),
                customers = parseCustomers(prefs[Keys.CUSTOMERS_JSON])
            )
            val next = transform(current)
            prefs[Keys.TRANSACTIONS_JSON] = encodeTransactions(next.transactions)
            prefs[Keys.INVENTORY_JSON] = encodeInventory(next.inventory)
            prefs[Keys.CUSTOMERS_JSON] = encodeCustomers(next.customers)
        }
    }

    suspend fun saveTransactionsAndInventory(
        transactions: List<LedgerTransaction>,
        inventory: List<InventoryItem>
    ) {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs[Keys.TRANSACTIONS_JSON] = encodeTransactions(transactions)
            prefs[Keys.INVENTORY_JSON] = encodeInventory(inventory)
        }
    }

    suspend fun clearLegacyAuthCache() {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs.remove(Keys.LEGACY_SAVED_PASSWORD)
            prefs.remove(Keys.LEGACY_IS_SIGNED_IN)
        }
    }

    suspend fun clearAllLocalUserData() {
        context.vaniLedgerDataStore.edit { prefs ->
            prefs.remove(Keys.IS_REGISTERED)
            prefs.remove(Keys.PROFILE_JSON)
            prefs.remove(Keys.TRANSACTIONS_JSON)
            prefs.remove(Keys.INVENTORY_JSON)
            prefs.remove(Keys.CUSTOMERS_JSON)
            prefs.remove(Keys.LEGACY_SAVED_PASSWORD)
            prefs.remove(Keys.LEGACY_IS_SIGNED_IN)
        }
    }

    private fun encodeProfile(p: UserProfile): String {
        return JSONObject().apply {
            put("fullName", p.fullName)
            put("username", p.username)
            put("email", p.email)
            put("phoneNumber", p.phoneNumber)
            put("dateOfBirth", p.dateOfBirth)
            put("authProvider", p.authProvider)
            put("storeName", p.storeName)
            put("storeCategory", p.storeCategory)
            put("storeAddress", p.storeAddress)
            put("storeCity", p.storeCity)
            put("upiId", p.upiId)
            put("gstin", p.gstin)
            put("profilePhotoBase64", p.profilePhotoBase64)
        }.toString()
    }

    private fun parseProfile(raw: String?): UserProfile {
        if (raw.isNullOrBlank()) return UserProfile()
        return runCatching {
            val obj = JSONObject(raw)
            UserProfile(
                fullName = obj.optString("fullName"),
                username = obj.optString("username"),
                email = obj.optString("email"),
                phoneNumber = obj.optString("phoneNumber"),
                dateOfBirth = obj.optString("dateOfBirth"),
                authProvider = obj.optString("authProvider", "Email"),
                storeName = obj.optString("storeName"),
                storeCategory = obj.optString("storeCategory", "Kirana & Grocery"),
                storeAddress = obj.optString("storeAddress"),
                storeCity = obj.optString("storeCity"),
                upiId = obj.optString("upiId"),
                gstin = obj.optString("gstin"),
                profilePhotoBase64 = obj.optString("profilePhotoBase64")
            )
        }.getOrDefault(UserProfile())
    }

    private fun encodeSettings(s: AppSettings): String {
        return JSONObject().apply {
            put("themeMode", s.themeMode.name)
            put("voiceLanguage", s.voiceLanguage.name)
            put("ttsConfirmationEnabled", s.ttsConfirmationEnabled)
            put("handsFreeVoiceSave", s.handsFreeVoiceSave)
            put("expiryAlertDays", s.expiryAlertDays)
            put("expiryNotificationsEnabled", s.expiryNotificationsEnabled)
            put("reminderChannel", s.reminderChannel.name)
            put("includePaymentLink", s.includePaymentLink)
        }.toString()
    }

    private fun parseSettings(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings()
        return runCatching {
            val obj = JSONObject(raw)
            AppSettings(
                themeMode = runCatching { ThemeMode.valueOf(obj.optString("themeMode")) }
                    .getOrDefault(ThemeMode.SYSTEM),
                voiceLanguage = runCatching { VoiceLanguage.valueOf(obj.optString("voiceLanguage")) }
                    .getOrDefault(VoiceLanguage.HINGLISH),
                ttsConfirmationEnabled = obj.optBoolean("ttsConfirmationEnabled", true),
                handsFreeVoiceSave = obj.optBoolean("handsFreeVoiceSave", true),
                expiryAlertDays = obj.optInt("expiryAlertDays", 7),
                expiryNotificationsEnabled = obj.optBoolean("expiryNotificationsEnabled", true),
                reminderChannel = runCatching { ReminderChannel.valueOf(obj.optString("reminderChannel")) }
                    .getOrDefault(ReminderChannel.WHATSAPP),
                includePaymentLink = obj.optBoolean("includePaymentLink", true)
            )
        }.getOrDefault(AppSettings())
    }

    private fun encodeTransactions(list: List<LedgerTransaction>): String {
        val arr = JSONArray()
        list.forEach { tx ->
            arr.put(
                JSONObject().apply {
                    put("id", tx.id)
                    put("customerName", tx.customerName)
                    put("customerPhone", tx.customerPhone)
                    put("amount", tx.amount)
                    put("type", tx.type.name)
                    put("itemsNote", tx.itemsNote)
                    put("timestampMillis", tx.timestampMillis)
                    put("reminderSent", tx.reminderSent)
                }
            )
        }
        return arr.toString()
    }

    private fun parseTransactions(raw: String?): List<LedgerTransaction> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        LedgerTransaction(
                            id = obj.optString("id"),
                            customerName = obj.optString("customerName"),
                            customerPhone = obj.optString("customerPhone"),
                            amount = obj.optDouble("amount", 0.0),
                            type = runCatching { TransactionType.valueOf(obj.optString("type")) }
                                .getOrDefault(TransactionType.CREDIT),
                            itemsNote = obj.optString("itemsNote"),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            reminderSent = obj.optBoolean("reminderSent", false)
                        )
                    )
                }
            }.sortedByDescending { it.timestampMillis }
        }.getOrDefault(emptyList())
    }

    private fun encodeInventory(list: List<InventoryItem>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("aliases", item.aliases)
                    put("category", item.category)
                    put("quantity", item.quantity)
                    put("unit", item.unit)
                    put("unitPrice", item.unitPrice)
                    put("lowStockThreshold", item.lowStockThreshold)
                    if (item.expiryDateMillis != null) {
                        put("expiryDateMillis", item.expiryDateMillis)
                    } else {
                        put("expiryDateMillis", JSONObject.NULL)
                    }
                    put("updatedAtMillis", item.updatedAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun parseInventory(raw: String?): List<InventoryItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val expiry = if (obj.isNull("expiryDateMillis")) null else obj.optLong("expiryDateMillis")
                    add(
                        InventoryItem(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            aliases = obj.optString("aliases"),
                            category = obj.optString("category", "Grains & Flour"),
                            quantity = obj.optDouble("quantity", 0.0),
                            unit = obj.optString("unit", "kg"),
                            unitPrice = obj.optDouble("unitPrice", 0.0),
                            lowStockThreshold = obj.optDouble("lowStockThreshold", 5.0),
                            expiryDateMillis = expiry,
                            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomers(list: List<CustomerProfile>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("phone", c.phone)
                    put("address", c.address)
                    put("notes", c.notes)
                    put("updatedAtMillis", c.updatedAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun parseCustomers(raw: String?): List<CustomerProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        CustomerProfile(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            phone = obj.optString("phone"),
                            address = obj.optString("address"),
                            notes = obj.optString("notes"),
                            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
