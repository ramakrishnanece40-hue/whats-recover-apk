package com.whatsrecover.app.data

data class RecoveredMessage(
    val id: Long = 0L,
    val packageName: String,
    val chatTitle: String,
    val senderName: String,
    val messageText: String,
    val isGroup: Boolean,
    val isDeleted: Boolean,
    val msgTimestamp: Long,
    val capturedAt: Long,
    val deletedAt: Long? = null,
    val dedupKey: String
) {
    val appLabel: String
        get() = if (packageName == PACKAGE_WA_BUSINESS) "WA Business" else "WhatsApp"

    companion object {
        const val PACKAGE_WHATSAPP = "com.whatsapp"
        const val PACKAGE_WA_BUSINESS = "com.whatsapp.w4b"
    }
}

data class ChatSummary(
    val packageName: String,
    val chatTitle: String,
    val lastSenderName: String,
    val lastMessageText: String,
    val lastTimestamp: Long,
    val totalCount: Int,
    val deletedCount: Int,
    val isGroup: Boolean,
    val lastMessageDeleted: Boolean
) {
    val appLabel: String
        get() = if (packageName == RecoveredMessage.PACKAGE_WA_BUSINESS) "WA Business" else "WhatsApp"
}
