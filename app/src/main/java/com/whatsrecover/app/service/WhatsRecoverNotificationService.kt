package com.whatsrecover.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.whatsrecover.app.data.MessageDbHelper
import com.whatsrecover.app.data.RecoveredMessage
import com.whatsrecover.app.util.AppPrefs
import com.whatsrecover.app.util.NotificationHelper

class WhatsRecoverNotificationService : NotificationListenerService() {

    private lateinit var db: MessageDbHelper

    override fun onCreate() {
        super.onCreate()
        db = MessageDbHelper.getInstance(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg !in WhatsAppNotificationParser.SUPPORTED_PACKAGES) return
        if (pkg == RecoveredMessage.PACKAGE_WA_BUSINESS &&
            !AppPrefs.isCaptureBusinessEnabled(applicationContext)
        ) {
            return
        }

        val events = WhatsAppNotificationParser.extractFromNotification(
            packageName = pkg,
            notification = sbn.notification,
            postTime = sbn.postTime
        )
        if (events.isEmpty()) return

        val now = System.currentTimeMillis()
        for (event in events) {
            when (event) {
                is ParsedNotificationEvent.IncomingMessage -> {
                    db.insertMessage(
                        RecoveredMessage(
                            packageName = event.packageName,
                            chatTitle = event.chatTitle,
                            senderName = event.senderName,
                            messageText = event.messageText,
                            isGroup = event.isGroup,
                            isDeleted = false,
                            msgTimestamp = event.msgTimestamp,
                            capturedAt = now,
                            deletedAt = null,
                            dedupKey = event.dedupKey
                        )
                    )
                }

                is ParsedNotificationEvent.MessageDeleted -> {
                    val recovered = db.markLatestAsDeleted(
                        packageName = event.packageName,
                        chatTitle = event.chatTitle,
                        senderHint = event.senderHint,
                        deletedAt = event.deletedAt
                    )
                    if (recovered != null) {
                        NotificationHelper.showDeletedAlert(applicationContext, recovered)
                    }
                }
            }
        }
    }
}
