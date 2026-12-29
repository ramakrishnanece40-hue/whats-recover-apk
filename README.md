# WhatsRecover — Deleted WhatsApp Message Reader (Android APK)

**WhatsRecover** is a lightweight, 100% offline Android app that captures incoming **WhatsApp** and **WhatsApp Business** notifications in real time and saves them locally on your phone—so even if someone sends a message and deletes it (*"This message was deleted"*) before you see it, you can still read what they sent.

---

## 📱 Download APK on Your Mobile

1. Open the **[Latest GitHub Release](https://github.com/ramakrishnanece40-hue/whats-recover-apk/releases/latest)** on your Android phone.
   - Direct APK download link: [`WhatsRecover.apk`](https://github.com/ramakrishnanece40-hue/whats-recover-apk/releases/latest/download/WhatsRecover.apk)
2. Download **`WhatsRecover.apk`**.
3. Tap the downloaded APK file to install it (enable **"Install unknown apps"** for your browser/file manager if Android prompts you).

---

## ⚙️ First-Time Setup on Android (Important)

Because this app reads incoming message notifications, you must grant **Notification Access** once after installing:

1. Open **WhatsRecover** and tap **Enable Access** on the top banner.
2. Find **WhatsRecover Message Listener** and turn it **ON**.
3. *(Optional)* Tap **Allow Alerts** so WhatsRecover sends you an instant local notification whenever someone deletes a message.
4. Open **Settings & Guide** tab → tap **Run Demo Recovery Test** to verify everything works immediately.

### Android 13 / 14 / 15 "Restricted Setting" Fix
On Android 13 and newer, sideloaded APKs installed outside the Play Store have Notification Access greyed out by default. To unlock it:
1. Open your phone **Settings → Apps → See all apps → WhatsRecover**.
2. Tap the **⋮ (three-dot menu)** in the top-right corner.
3. Tap **Allow restricted settings** (confirm with your PIN/fingerprint).
4. Go back to **Settings → Notifications → Notification access** and turn on **WhatsRecover**.

---

## ✨ Features

- **Deleted Message Detection**: Automatically preserves incoming messages and flags them with a **`DELETED BY SENDER`** badge when WhatsApp replaces them with *"This message was deleted"*.
- **Dedicated Deleted Feed**: Switch to the **Deleted** tab to see all deleted messages across all chats in one place, newest first.
- **1-on-1 & Group Chat Support**: Properly parses Android `MessagingStyle` notifications, preserving group names, individual sender names, and timestamps without duplicate entries.
- **WhatsApp & WA Business**: Supports both standard WhatsApp (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`) with quick filter chips.
- **Instant Search & Copy**: Search by contact, group, or message text, and copy any recovered message with one tap.
- **100% Private & Offline**: Requests **no `INTERNET` permission**—all captured messages stay strictly in a local SQLite database on your device.

---

## ⚠️ Limitations (How Android Works)

- **Only new messages after setup**: Messages sent or deleted *before* installing WhatsRecover and granting Notification Access cannot be recovered.
- **Notification dependency**: If a chat is muted, notifications are turned off for WhatsApp, or the chat is currently open on screen when a message arrives, Android does not fire a notification to capture.
- **Text & notification previews**: Captures text, emojis, and notification labels (`Photo`, `Voice message`, etc.) shown in notifications.

---

## 🛠️ Project Structure & Build

```text
app/src/main/java/com/whatsrecover/app/
├── data/
│   ├── RecoveredMessage.kt              # Data models (RecoveredMessage, ChatSummary)
│   └── MessageDbHelper.kt               # Local SQLite storage + deduplication + live listeners
├── service/
│   ├── WhatsAppNotificationParser.kt    # MessagingStyle & delete-marker parser
│   └── WhatsRecoverNotificationService.kt # Android NotificationListenerService
├── ui/
│   ├── MainActivity.kt                  # Chats, Deleted feed, Search, Settings & Guide
│   ├── ChatDetailActivity.kt            # Full conversation timeline with deleted highlights
│   ├── ChatSummaryAdapter.kt
│   ├── DeletedFeedAdapter.kt
│   └── MessageTimelineAdapter.kt
└── util/
    ├── AppPrefs.kt
    ├── NotificationHelper.kt
    └── TimeFormatters.kt
```

### Automated CI/CD Build (GitHub Actions)
Every push to `main` automatically runs [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml):
1. Runs JUnit4 unit tests (`gradle testDebugUnitTest`)
2. Builds `app-debug.apk` (`gradle assembleDebug`)
3. Renames it to `WhatsRecover.apk`, uploads a workflow artifact, and publishes a new **GitHub Release** (`--latest`).
