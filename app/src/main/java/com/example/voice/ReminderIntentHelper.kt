package com.example.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.Formatters
import com.example.data.ReminderChannel
import com.example.data.UserProfile
import java.net.URLEncoder
import java.util.Locale

object ReminderIntentHelper {

    private fun urlEncode(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    fun buildReminderMessage(
        customerName: String,
        amount: Double,
        itemsNote: String,
        profile: UserProfile,
        includePaymentLink: Boolean
    ): String {
        val storeLabel = profile.storeName.ifBlank { "My Kirana Store" }
        val formattedAmount = Formatters.formatRupees(amount)
        val amountNumeric = if (amount % 1.0 == 0.0) {
            amount.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", amount)
        }

        // Strict rule: ONLY include a UPI payment link when the shopkeeper has actually saved a valid UPI ID!
        val upiHandle = profile.upiId.trim()
        val shouldIncludeUpiLink = includePaymentLink && profile.hasValidUpiId
        val paymentLink = if (shouldIncludeUpiLink) {
            val encodedStore = urlEncode(storeLabel)
            "upi://pay?pa=${urlEncode(upiHandle)}&pn=$encodedStore&am=$amountNumeric&cu=INR&tn=${urlEncode("Khata Payment")}"
        } else {
            null
        }

        return buildString {
            append("Namaste $customerName ji,\n")
            append("A gentle payment reminder from *$storeLabel*.\n\n")
            append("• Due Amount: $formattedAmount\n")
            if (itemsNote.isNotBlank()) {
                append("• Details: $itemsNote\n")
            }
            if (paymentLink != null) {
                append("\nPay quickly via UPI ($upiHandle):\n$paymentLink\n")
            }
            append("\nThank you for shopping with us!\n— $storeLabel")
        }
    }

    fun launchReminderIntent(
        context: Context,
        channel: ReminderChannel,
        customerPhone: String,
        message: String
    ): Boolean {
        val cleanedPhone = customerPhone.filter { it.isDigit() }
        return when (channel) {
            ReminderChannel.WHATSAPP -> launchWhatsAppOrShare(context, cleanedPhone, message)
            ReminderChannel.SMS -> launchSmsOrShare(context, cleanedPhone, message)
        }
    }

    private fun launchWhatsAppOrShare(context: Context, phoneDigits: String, message: String): Boolean {
        if (phoneDigits.length >= 10) {
            val e164 = if (phoneDigits.length == 10) "91$phoneDigits" else phoneDigits
            val waIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/$e164?text=${Uri.encode(message)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (waIntent.resolveActivity(context.packageManager) != null) {
                runCatching { context.startActivity(waIntent); return true }
            }
        }

        val waShare = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            `package` = "com.whatsapp"
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (waShare.resolveActivity(context.packageManager) != null) {
            runCatching { context.startActivity(waShare); return true }
        }

        return launchGenericShare(context, message)
    }

    private fun launchSmsOrShare(context: Context, phoneDigits: String, message: String): Boolean {
        val smsUri = if (phoneDigits.isNotBlank()) Uri.parse("smsto:$phoneDigits") else Uri.parse("smsto:")
        val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (smsIntent.resolveActivity(context.packageManager) != null) {
            runCatching { context.startActivity(smsIntent); return true }
        }
        return launchGenericShare(context, message)
    }

    private fun launchGenericShare(context: Context, message: String): Boolean {
        return runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            val chooser = Intent.createChooser(shareIntent, "Send Payment Reminder").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
