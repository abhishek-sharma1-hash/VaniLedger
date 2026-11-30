package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ExpiryStatus
import com.example.data.Formatters
import com.example.data.InventoryItem

object ExpiryNotificationHelper {

    private const val CHANNEL_ID = "vaniledger_expiry_alerts"
    private const val CHANNEL_NAME = "Stock Expiry Alerts"
    private const val CHANNEL_DESC = "Alerts when store inventory items are expired or nearing expiry"
    private const val NOTIFICATION_ID = 4102

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postExpiryAlertNotification(
        context: Context,
        expiringItems: List<InventoryItem>,
        alertWindowDays: Int
    ): Boolean {
        if (expiringItems.isEmpty()) return false
        if (!hasNotificationPermission(context)) return false

        ensureChannel(context)

        val expiredCount = expiringItems.count { it.expiryStatus(alertWindowDays) == ExpiryStatus.EXPIRED }
        val soonCount = expiringItems.size - expiredCount

        val title = when {
            expiredCount > 0 && soonCount > 0 ->
                "Stock Alert: $expiredCount expired, $soonCount expiring soon"
            expiredCount > 0 ->
                "Expired Stock Alert ($expiredCount ${if (expiredCount == 1) "item" else "items"})"
            else ->
                "Expiry Reminder: $soonCount ${if (soonCount == 1) "item" else "items"} expiring soon"
        }

        val firstItem = expiringItems.first()
        val firstDays = firstItem.daysUntilExpiry() ?: 0
        val summaryLine = when {
            firstDays < 0 -> "${firstItem.name} expired ${-firstDays}d ago"
            firstDays == 0 -> "${firstItem.name} expires today!"
            else -> "${firstItem.name} expires in $firstDays ${if (firstDays == 1) "day" else "days"}"
        }

        val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
        expiringItems.take(5).forEach { item ->
            val days = item.daysUntilExpiry() ?: 0
            val statusText = when {
                days < 0 -> "Expired ${-days}d ago"
                days == 0 -> "Expires today"
                else -> "In $days ${if (days == 1) "day" else "days"}"
            }
            inboxStyle.addLine("${item.name} (${Formatters.formatQuantity(item.quantity, item.unit)}) — $statusText")
        }
        if (expiringItems.size > 5) {
            inboxStyle.setSummaryText("+${expiringItems.size - 5} more items in Inventory")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}
