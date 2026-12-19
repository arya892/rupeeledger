package com.personal.rupeeledger.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.personal.rupeeledger.MainActivity
import com.personal.rupeeledger.R
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.model.GiftCard
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Posts a local reminder notification when gift cards / vouchers are expiring soon
 * (only when the user has granted Android notification permissions).
 */
object ExpiryReminderHelper {
    private const val CHANNEL_ID = "rupeeledger_voucher_expiry"
    private const val NOTIFICATION_ID = 4096

    fun notifyExpiringSoon(context: Context, expiringCards: List<GiftCard>): Boolean {
        if (expiringCards.isEmpty()) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Voucher Expiry Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Reminds you when gift cards or vouchers are expiring soon"
        }
        manager.createNotificationChannel(channel)

        val today = LocalDate.now().toEpochDay()
        val first = expiringCards.first()
        val daysLeft = first.expiryEpochDay?.let { ChronoUnit.DAYS.between(LocalDate.ofEpochDay(today), LocalDate.ofEpochDay(it)) } ?: 0L
        val whenText = when {
            daysLeft <= 0L -> "today"
            daysLeft == 1L -> "tomorrow"
            else -> "in $daysLeft days"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (expiringCards.size == 1) {
            "${first.platform} voucher expiring $whenText"
        } else {
            "${expiringCards.size} vouchers expiring soon"
        }
        val body = "${first.voucherName}: ${CurrencyFormatter.formatInr(first.remainingValuePaise)} remaining."

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        return runCatching {
            manager.notify(NOTIFICATION_ID, notif)
            true
        }.getOrDefault(false)
    }
}
