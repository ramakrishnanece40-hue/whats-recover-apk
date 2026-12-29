package com.whatsrecover.app.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.whatsrecover.app.R
import com.whatsrecover.app.data.RecoveredMessage
import com.whatsrecover.app.service.WhatsRecoverNotificationService
import com.whatsrecover.app.ui.ChatDetailActivity

object NotificationHelper {

    private const val CHANNEL_ID_DELETED = "deleted_message_alerts"

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val cn = ComponentName(context, WhatsRecoverNotificationService::class.java)
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?: return false
        return flat.split(":").any {
            ComponentName.unflattenFromString(it) == cn
        }
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun ensureAlertChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID_DELETED)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID_DELETED,
                    context.getString(R.string.channel_deleted_alerts_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.channel_deleted_alerts_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showDeletedAlert(context: Context, recovered: RecoveredMessage) {
        if (!AppPrefs.isAlertOnDeleteEnabled(context)) return
        if (!hasPostNotificationPermission(context)) return

        ensureAlertChannel(context)

        val openIntent = Intent(context, ChatDetailActivity::class.java).apply {
            putExtra(ChatDetailActivity.EXTRA_PACKAGE_NAME, recovered.packageName)
            putExtra(ChatDetailActivity.EXTRA_CHAT_TITLE, recovered.chatTitle)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            recovered.id.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = context.getString(R.string.alert_deleted_title, recovered.chatTitle)
        val preview = if (recovered.isGroup && recovered.senderName != recovered.chatTitle) {
            "${recovered.senderName}: ${recovered.messageText}"
        } else {
            recovered.messageText
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_DELETED)
            .setSmallIcon(R.drawable.ic_recover_alert)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(
                (recovered.id % Int.MAX_VALUE).toInt().coerceAtLeast(100),
                notification
            )
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }
}
