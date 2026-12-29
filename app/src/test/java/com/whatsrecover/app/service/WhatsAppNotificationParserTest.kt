package com.whatsrecover.app.service

import com.whatsrecover.app.data.RecoveredMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppNotificationParserTest {

    @Test
    fun parsesDirectMessageFromMessagingStyle() {
        val events = WhatsAppNotificationParser.parseRawNotification(
            packageName = RecoveredMessage.PACKAGE_WHATSAPP,
            title = "Karthik",
            text = "Bro call me urgent",
            bigText = null,
            conversationTitle = null,
            isGroupConversation = false,
            isGroupSummary = false,
            postTime = 1700000000000L,
            messagingStyleEntries = listOf(
                RawMessageEntry("Karthik", "Bro call me urgent", 1700000001000L)
            )
        )

        assertEquals(1, events.size)
        val msg = events[0] as ParsedNotificationEvent.IncomingMessage
        assertEquals("Karthik", msg.chatTitle)
        assertEquals("Karthik", msg.senderName)
        assertEquals("Bro call me urgent", msg.messageText)
        assertEquals(false, msg.isGroup)
    }

    @Test
    fun parsesGroupMessageWithConversationTitle() {
        val events = WhatsAppNotificationParser.parseRawNotification(
            packageName = RecoveredMessage.PACKAGE_WHATSAPP,
            title = "College Friends (2 messages)",
            text = "Arun: Where are you?",
            bigText = null,
            conversationTitle = "College Friends (2 messages)",
            isGroupConversation = true,
            isGroupSummary = false,
            postTime = 1700000005000L,
            messagingStyleEntries = listOf(
                RawMessageEntry("Arun", "Where are you?", 1700000004000L)
            )
        )

        assertEquals(1, events.size)
        val msg = events[0] as ParsedNotificationEvent.IncomingMessage
        assertEquals("College Friends", msg.chatTitle)
        assertEquals("Arun", msg.senderName)
        assertEquals("Where are you?", msg.messageText)
        assertTrue(msg.isGroup)
    }

    @Test
    fun detectsDeletedMessageEvent() {
        val events = WhatsAppNotificationParser.parseRawNotification(
            packageName = RecoveredMessage.PACKAGE_WHATSAPP,
            title = "Karthik",
            text = "This message was deleted",
            bigText = null,
            conversationTitle = null,
            isGroupConversation = false,
            isGroupSummary = false,
            postTime = 1700000010000L,
            messagingStyleEntries = listOf(
                RawMessageEntry("Karthik", "This message was deleted", 1700000010000L)
            )
        )

        assertEquals(1, events.size)
        val deleted = events[0] as ParsedNotificationEvent.MessageDeleted
        assertEquals("Karthik", deleted.chatTitle)
        assertEquals("Karthik", deleted.senderHint)
    }

    @Test
    fun ignoresGroupSummaryAndSystemNoise() {
        val summaryEvents = WhatsAppNotificationParser.parseRawNotification(
            packageName = RecoveredMessage.PACKAGE_WHATSAPP,
            title = "WhatsApp",
            text = "3 new messages from 2 chats",
            bigText = null,
            conversationTitle = null,
            isGroupConversation = false,
            isGroupSummary = true,
            postTime = 1700000020000L,
            messagingStyleEntries = emptyList()
        )
        assertTrue(summaryEvents.isEmpty())

        val noiseEvents = WhatsAppNotificationParser.parseRawNotification(
            packageName = RecoveredMessage.PACKAGE_WHATSAPP,
            title = "Priya",
            text = "Checking for new messages",
            bigText = null,
            conversationTitle = null,
            isGroupConversation = false,
            isGroupSummary = false,
            postTime = 1700000020000L,
            messagingStyleEntries = emptyList()
        )
        assertTrue(noiseEvents.isEmpty())
    }
}
