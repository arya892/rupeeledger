package com.personal.rupeeledger.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.personal.rupeeledger.MainActivity
import com.personal.rupeeledger.R
import com.personal.rupeeledger.RupeeLedgerApp
import com.personal.rupeeledger.domain.calculator.CurrencyFormatter
import com.personal.rupeeledger.domain.parser.TransactionNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Local-only NotificationListenerService for detecting SBI, UPI, bank SMS, and supported reward alerts.
 * Never transmits notification contents anywhere and strictly ignores OTPs/PINs/unrelated apps.
 */
class FinanceNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return

        // Fast reject unsupported packages before inspecting any notification text.
        if (pkg == packageName) return
        if (TransactionNotificationParser.sourceGroupFor(pkg) == TransactionNotificationParser.SourceGroup.UNSUPPORTED) {
            return
        }

        val extras = posted.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val body = bigText.ifBlank { text }

        if (title.isBlank() && body.isBlank()) return

        val app = applicationContext as? RupeeLedgerApp ?: return
        val repository = app.repository

        scope.launch {
            val prefs = repository.prefsFlow.first()
            if (!prefs.autoDetectEnabled) return@launch

            val candidate = TransactionNotificationParser.parse(
                packageName = pkg,
                title = title,
                bodyText = body,
                timestamp = posted.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
                allowUpiApps = prefs.detectUpiApps,
                allowBankSms = prefs.detectBankSms,
                allowRewardApps = prefs.detectRewardApps
            ) ?: return@launch

            val accepted = repository.ingestDetectedNotification(candidate)
            if (accepted && !prefs.autoRecordHighConfidence) {
                postReviewNotification(
                    title = "Transaction detected (${candidate.appName})",
                    message = "${if (candidate.isCredit) "+" else "-"}${CurrencyFormatter.formatInr(candidate.amountPaise)} • ${candidate.senderOrMerchant}. Tap to review."
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun postReviewNotification(title: String, message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = getString(R.string.notification_channel_id)
        val channel = NotificationChannel(
            channelId,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.notification_channel_desc)
        }
        manager.createNotificationChannel(channel)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            manager.notify((System.currentTimeMillis() % 100000).toInt(), notification)
        }
    }

    companion object {
        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, FinanceNotificationListenerService::class.java)
            return enabledListeners.contains(component.flattenToString()) ||
                enabledListeners.contains(component.flattenToShortString())
        }

        fun openNotificationAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
