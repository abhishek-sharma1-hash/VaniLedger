package com.example.data

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class TransactionType(val label: String, val badgeText: String) {
    CREDIT(label = "Credit (Udhaar)", badgeText = "Credit • Udhaar"),
    PAID(label = "Paid (Jama)", badgeText = "Paid • Jama")
}

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

enum class VoiceLanguage(val label: String, val localeTag: String, val subtitle: String) {
    // Hinglish uses en-IN so Android outputs Roman script ("Ramesh 2 kg atta 180") instead of forcing Devanagari
    HINGLISH("Hinglish", "en-IN", "Roman Hindi + English"),
    HINDI("Hindi", "hi-IN", "हिन्दी (Devanagari)"),
    ENGLISH_IN("English", "en-IN", "Indian English")
}

enum class ReminderChannel(val label: String) {
    WHATSAPP("WhatsApp"),
    SMS("SMS")
}

enum class LedgerFilter(val label: String) {
    ALL("All"),
    CREDIT("Credit • Udhaar"),
    PAID("Paid • Jama")
}

enum class InventoryFilter(val label: String) {
    ALL("All Stock"),
    EXPIRING("Expiring Soon"),
    LOW_STOCK("Low Stock")
}

enum class ExpiryStatus {
    NONE,
    SAFE,
    EXPIRING_SOON,
    EXPIRED
}

data class InventoryItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val aliases: String = "",
    val category: String = "Grains & Flour",
    val quantity: Double,
    val unit: String = "kg",
    val unitPrice: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val expiryDateMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val isLowStock: Boolean
        get() = quantity <= lowStockThreshold

    fun daysUntilExpiry(nowMillis: Long = System.currentTimeMillis()): Int? {
        val expiry = expiryDateMillis ?: return null
        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfExpiry = Calendar.getInstance().apply {
            timeInMillis = expiry
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val diffMillis = startOfExpiry - startOfToday
        return TimeUnit.MILLISECONDS.toDays(diffMillis).toInt()
    }

    fun expiryStatus(alertWindowDays: Int = 7, nowMillis: Long = System.currentTimeMillis()): ExpiryStatus {
        val days = daysUntilExpiry(nowMillis) ?: return ExpiryStatus.NONE
        return when {
            days < 0 -> ExpiryStatus.EXPIRED
            days <= alertWindowDays -> ExpiryStatus.EXPIRING_SOON
            else -> ExpiryStatus.SAFE
        }
    }
}

data class StockDeductionPreview(
    val itemId: String,
    val itemName: String,
    val unit: String,
    val deductAmount: Double,
    val previousQuantity: Double,
    val remainingQuantity: Double
)

data class LedgerTransaction(
    val id: String = UUID.randomUUID().toString(),
    val customerName: String,
    val customerPhone: String = "",
    val amount: Double,
    val type: TransactionType,
    val itemsNote: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val reminderSent: Boolean = false
)

data class CustomerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val notes: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class UserProfile(
    val fullName: String = "",
    val username: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val dateOfBirth: String = "",
    val authProvider: String = "Email",
    val storeName: String = "",
    val storeCategory: String = "Kirana & Grocery",
    val storeAddress: String = "",
    val storeCity: String = "",
    val upiId: String = "",
    val gstin: String = "",
    val profilePhotoBase64: String = ""
) {
    val isRegistrationComplete: Boolean
        get() = fullName.isNotBlank() && phoneNumber.isNotBlank() && storeName.isNotBlank()

    val hasValidUpiId: Boolean
        get() = upiId.trim().let { it.isNotBlank() && it.contains("@") && it.length >= 5 }

    val initials: String
        get() {
            val parts = fullName.trim().split(" ").filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
                parts.size == 1 -> parts.first().take(2).uppercase()
                else -> "VL"
            }
        }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.HINGLISH,
    val ttsConfirmationEnabled: Boolean = true,
    val handsFreeVoiceSave: Boolean = true,
    val expiryAlertDays: Int = 7,
    val expiryNotificationsEnabled: Boolean = true,
    val reminderChannel: ReminderChannel = ReminderChannel.WHATSAPP,
    val includePaymentLink: Boolean = true
)

data class DailyLedgerSummary(
    val creditGivenToday: Double = 0.0,
    val receivedToday: Double = 0.0,
    val totalOutstandingBalance: Double = 0.0,
    val totalCreditAllTime: Double = 0.0,
    val totalPaidAllTime: Double = 0.0
)

data class CustomerSummary(
    val profileId: String? = null,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val notes: String = "",
    val totalCredit: Double = 0.0,
    val totalPaid: Double = 0.0,
    val netBalance: Double = 0.0,
    val transactionCount: Int = 0,
    val lastActivityMillis: Long = System.currentTimeMillis()
)

data class ParsedLedgerEntry(
    val rawTranscript: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val amountText: String = "",
    val type: TransactionType = TransactionType.CREDIT,
    val itemsNote: String = "",
    val hasExplicitQuantity: Boolean = false
) {
    val hasValidName: Boolean
        get() = customerName.trim().isNotBlank()

    val hasValidAmount: Boolean
        get() = (amountText.trim().toDoubleOrNull() ?: 0.0) > 0.0

    val hasValidItem: Boolean
        get() {
            val clean = itemsNote.trim()
            return clean.isNotBlank() &&
                !clean.equals("General store items", ignoreCase = true) &&
                !clean.equals("Payment received", ignoreCase = true)
        }

    val hasValidQuantity: Boolean
        get() = hasExplicitQuantity || containsExplicitQuantityToken(itemsNote)

    val isCompleteForAutoHandsFree: Boolean
        get() = hasValidName && hasValidAmount && hasValidItem && hasValidQuantity

    companion object {
        private val quantityWordSet = setOf(
            "ek", "one", "do", "two", "teen", "three", "char", "chaar", "four",
            "paanch", "panch", "five", "chhe", "che", "six", "saat", "seven",
            "aath", "eight", "nau", "nine", "das", "ten", "aadha", "adha", "half",
            "dedh", "dhai", "pao", "paav",
            "एक", "दो", "तीन", "चार", "पांच", "पाँच", "छह", "सात", "आठ", "नौ", "दस",
            "आधा", "डेढ़", "ढाई", "पाव"
        )

        fun containsExplicitQuantityToken(text: String): Boolean {
            if (text.isBlank()) return false
            if (Regex("\\d+(?:\\.\\d+)?").containsMatchIn(text)) return true
            val words = text.lowercase(Locale.getDefault())
                .split(Regex("[\\s,.;:!?()\\-/]+"))
                .filter { it.isNotBlank() }
            return words.any { it in quantityWordSet }
        }
    }
}

object Formatters {
    private val indianLocale = Locale("en", "IN")

    fun formatRupees(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(indianLocale).apply {
            maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            minimumFractionDigits = 0
        }
        val absFormatted = formatter.format(kotlin.math.abs(amount))
        return if (amount < 0) "-₹$absFormatted" else "₹$absFormatted"
    }

    fun formatQuantity(quantity: Double, unit: String): String {
        val formattedNum = if (quantity % 1.0 == 0.0) {
            quantity.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", quantity).trimEnd('0').trimEnd('.')
        }
        return "$formattedNum $unit"
    }

    fun formatShortDate(millis: Long): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
    }

    fun formatTimestamp(timestampMillis: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestampMillis))
        val isSameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        if (isSameDay) return "Today, $timeStr"

        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val isYesterday = yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return "Yesterday, $timeStr"

        return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(timestampMillis))
    }

    fun isToday(timestampMillis: Long): Boolean {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        return now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    }
}

val StoreCategories = listOf(
    "Kirana & Grocery",
    "Dairy & Bakery",
    "Fruits & Vegetables",
    "Medical & Pharmacy",
    "Hardware & General",
    "Stationery & Books",
    "Electronics & Mobile",
    "Other Retail"
)

val InventoryCategories = listOf(
    "Grains & Flour",
    "Dairy & Milk",
    "Oil & Ghee",
    "Spices & Masala",
    "Pulses & Sugar",
    "Snacks & Drinks",
    "Household & Care",
    "Other"
)

val InventoryUnits = listOf(
    "kg",
    "packet",
    "litre",
    "piece",
    "gram",
    "bottle",
    "box",
    "dozen"
)
