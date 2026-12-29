package com.whatsrecover.app.service

import android.app.Notification
import android.app.Person
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import com.whatsrecover.app.data.RecoveredMessage
import java.security.MessageDigest

data class RawMessageEntry(
    val sender: String?,
    val text: String?,
    val timestamp: Long
)

sealed class ParsedNotificationEvent {
    data class IncomingMessage(
        val packageName: String,
        val chatTitle: String,
        val senderName: String,
        val messageText: String,
        val isGroup: Boolean,
        val msgTimestamp: Long,
        val dedupKey: String
    ) : ParsedNotificationEvent()

    data class MessageDeleted(
        val packageName: String,
        val chatTitle: String,
        val senderHint: String?,
        val deletedAt: Long
    ) : ParsedNotificationEvent()
}

object WhatsAppNotificationParser {

    val SUPPORTED_PACKAGES = setOf(
        RecoveredMessage.PACKAGE_WHATSAPP,
        RecoveredMessage.PACKAGE_WA_BUSINESS
    )

    private val MESSAGE_COUNT_SUFFIX_REGEX = Regex("""\s*\(\d+\s+messages?\)$""", RegexOption.IGNORE_CASE)
    private val SUMMARY_TEXT_REGEX = Regex("""^\d+\s+new\s+messages?(\s+from\s+\d+\s+chats?)?$""", RegexOption.IGNORE_CASE)

    private val IGNORED_TITLES = setOf(
        "whatsapp",
        "whatsapp business",
        "whatsapp web",
        "backup in progress",
        "checking for new messages"
    )

    private val IGNORED_TEXT_SUBSTRINGS = listOf(
        "checking for new messages",
        "whatsapp web is currently active",
        "backing up messages",
        "restoring media",
        "finished backup",
        "tap for more info",
        "messages from "
    )

    private val DELETE_MARKERS = listOf(
        "this message was deleted",
        "you deleted this message",
        "message was deleted"
    )

    fun extractFromNotification(
        packageName: String,
        notification: Notification,
        postTime: Long
    ): List<ParsedNotificationEvent> {
        if (packageName !in SUPPORTED_PACKAGES) return emptyList()
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val extras = notification.extras ?: return emptyList()

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val isGroupExtra = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)

        val rawEntries = extractMessagingStyleEntries(extras, postTime)

        return parseRawNotification(
            packageName = packageName,
            title = title,
            text = text,
            bigText = bigText,
            conversationTitle = conversationTitle,
            isGroupConversation = isGroupExtra,
            isGroupSummary = isGroupSummary,
            postTime = postTime,
            messagingStyleEntries = rawEntries
        )
    }

    @Suppress("DEPRECATION")
    private fun extractMessagingStyleEntries(extras: Bundle, fallbackTime: Long): List<RawMessageEntry> {
        val parcelables: Array<out Parcelable>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        if (parcelables.isNullOrEmpty()) return emptyList()

        val entries = mutableListOf<RawMessageEntry>()
        for (item in parcelables) {
            val bundle = item as? Bundle ?: continue
            val msgText = bundle.getCharSequence("text")?.toString()?.trim()
            val time = bundle.getLong("time", fallbackTime).let { if (it <= 0L) fallbackTime else it }

            var sender: String? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    bundle.getParcelable("sender_person", Person::class.java)
                } else {
                    bundle.getParcelable("sender_person")
                }
                sender = person?.name?.toString()?.trim()
            }
            if (sender.isNullOrBlank()) {
                sender = bundle.getCharSequence("sender")?.toString()?.trim()
            }

            if (!msgText.isNullOrBlank()) {
                entries.add(RawMessageEntry(sender = sender, text = msgText, timestamp = time))
            }
        }
        return entries
    }

    fun parseRawNotification(
        packageName: String,
        title: String?,
        text: String?,
        bigText: String?,
        conversationTitle: String?,
        isGroupConversation: Boolean,
        isGroupSummary: Boolean,
        postTime: Long,
        messagingStyleEntries: List<RawMessageEntry>
    ): List<ParsedNotificationEvent> {
        if (packageName !in SUPPORTED_PACKAGES) return emptyList()
        if (isGroupSummary) return emptyList()

        val rawChatTitle = conversationTitle?.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        val normalizedChatTitle = cleanChatTitle(rawChatTitle)
        if (normalizedChatTitle.isBlank() || normalizedChatTitle.lowercase() in IGNORED_TITLES) {
            return emptyList()
        }

        val isGroup = isGroupConversation || !conversationTitle.isNullOrBlank()
        val events = mutableListOf<ParsedNotificationEvent>()

        if (messagingStyleEntries.isNotEmpty()) {
            for (entry in messagingStyleEntries) {
                val body = entry.text?.trim().orEmpty()
                if (isNoiseText(body)) continue

                val sender = entry.sender?.takeIf { it.isNotBlank() }
                    ?: title?.let { cleanChatTitle(it) }
                    ?: normalizedChatTitle

                if (isDeletedNotificationText(body)) {
                    events.add(
                        ParsedNotificationEvent.MessageDeleted(
                            packageName = packageName,
                            chatTitle = normalizedChatTitle,
                            senderHint = sender,
                            deletedAt = entry.timestamp
                        )
                    )
                } else {
                    events.add(
                        ParsedNotificationEvent.IncomingMessage(
                            packageName = packageName,
                            chatTitle = normalizedChatTitle,
                            senderName = sender,
                            messageText = body,
                            isGroup = isGroup,
                            msgTimestamp = entry.timestamp,
                            dedupKey = buildDedupKey(
                                packageName = packageName,
                                chatTitle = normalizedChatTitle,
                                senderName = sender,
                                messageText = body,
                                msgTimestamp = entry.timestamp
                            )
                        )
                    )
                }
            }
            return events
        }

        val fallbackBody = (bigText?.takeIf { it.isNotBlank() } ?: text?.takeIf { it.isNotBlank() })
            ?: return emptyList()

        if (isNoiseText(fallbackBody)) return emptyList()

        // Handle legacy group title format like "Group Name: Sender" or "Sender @ Group"
        var resolvedChat = normalizedChatTitle
        var resolvedSender = normalizedChatTitle
        var resolvedGroup = isGroup

        if (!isGroup && title != null) {
            val colonIdx = title.indexOf(": ")
            if (colonIdx > 0 && conversationTitle.isNullOrBlank()) {
                resolvedChat = cleanChatTitle(title.substring(0, colonIdx))
                resolvedSender = title.substring(colonIdx + 2).trim().ifBlank { resolvedChat }
                resolvedGroup = true
            }
        }

        if (isDeletedNotificationText(fallbackBody)) {
            events.add(
                ParsedNotificationEvent.MessageDeleted(
                    packageName = packageName,
                    chatTitle = resolvedChat,
                    senderHint = resolvedSender,
                    deletedAt = postTime
                )
            )
        } else {
            events.add(
                ParsedNotificationEvent.IncomingMessage(
                    packageName = packageName,
                    chatTitle = resolvedChat,
                    senderName = resolvedSender,
                    messageText = fallbackBody,
                    isGroup = resolvedGroup,
                    msgTimestamp = postTime,
                    dedupKey = buildDedupKey(
                        packageName = packageName,
                        chatTitle = resolvedChat,
                        senderName = resolvedSender,
                        messageText = fallbackBody,
                        msgTimestamp = postTime
                    )
                )
            )
        }
        return events
    }

    fun cleanChatTitle(rawTitle: String): String {
        return rawTitle.trim().replace(MESSAGE_COUNT_SUFFIX_REGEX, "").trim()
    }

    fun isDeletedNotificationText(text: String): Boolean {
        val normalized = text.trim().lowercase()
        return DELETE_MARKERS.any { marker -> normalized.contains(marker) }
    }

    fun isNoiseText(text: String): Boolean {
        val normalized = text.trim()
        if (normalized.isEmpty()) return true
        if (SUMMARY_TEXT_REGEX.matches(normalized)) return true
        val lower = normalized.lowercase()
        return IGNORED_TEXT_SUBSTRINGS.any { lower.contains(it) }
    }

    fun buildDedupKey(
        packageName: String,
        chatTitle: String,
        senderName: String,
        messageText: String,
        msgTimestamp: Long
    ): String {
        val raw = "$packageName|$chatTitle|$senderName|$messageText|$msgTimestamp"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
