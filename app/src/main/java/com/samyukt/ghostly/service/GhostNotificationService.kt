package com.samyukt.ghostly.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.samyukt.ghostly.data.DirectReplyHandle
import com.samyukt.ghostly.data.GhostPreferences
import com.samyukt.ghostly.data.GhostRepository
import com.samyukt.ghostly.data.MessageEntity
import com.samyukt.ghostly.data.NotificationActionHandle
import com.samyukt.ghostly.data.ReplyStore

class GhostNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Immediately capture active notifications and their RemoteInput reply handles
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        for (sbn in active) {
            processNotification(sbn)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        processNotification(sbn)
    }

    private fun processNotification(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val prefs = GhostPreferences.get(applicationContext)
        if (!prefs.isPackageEnabled(pkg)) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return

        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val sender = when {
            !conversationTitle.isNullOrBlank() -> conversationTitle
            rawTitle.isNotBlank() -> rawTitle
            else -> return
        }

        val text = extractMessageText(notification) ?: return
        if (text.isBlank()) return

        // Ignore generic WhatsApp/system status lines
        val lower = text.lowercase()
        if (lower.contains("checking for new messages") ||
            lower.contains("new messages") && text.length < 22 ||
            lower.contains("backup in progress")
        ) {
            return
        }

        val conversationKey = "$pkg::${sender.lowercase()}"

        val replyAction = findDirectReplyAction(notification)
        val hasReply = replyAction != null
        if (replyAction != null) {
            val remoteInputs = replyAction.remoteInputs
            if (remoteInputs != null && remoteInputs.isNotEmpty()) {
                ReplyStore.put(
                    conversationKey,
                    DirectReplyHandle(
                        actionIntent = replyAction.actionIntent,
                        remoteInputs = remoteInputs,
                        packageName = pkg,
                        timestamp = sbn.postTime
                    )
                )
            }
        }

        // Capture non-RemoteInput "Reply" action (e.g. Gmail) and contentIntent to open the exact thread
        val fallbackReplyAction = findFallbackReplyAction(notification)
        val emailSubject = if (pkg == GMAIL_PACKAGE) {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val senderEmail = if (pkg == GMAIL_PACKAGE) {
            extractEmailAddress(rawTitle, text)
        } else {
            null
        }
        if (fallbackReplyAction?.actionIntent != null || notification.contentIntent != null || senderEmail != null) {
            ReplyStore.putActionHandle(
                conversationKey,
                NotificationActionHandle(
                    replyActionIntent = fallbackReplyAction?.actionIntent,
                    contentIntent = notification.contentIntent,
                    packageName = pkg,
                    subject = emailSubject,
                    senderEmail = senderEmail,
                    timestamp = sbn.postTime
                )
            )
        }

        GhostRepository.get(applicationContext).insertMessage(
            MessageEntity(
                packageName = pkg,
                conversationKey = conversationKey,
                sender = sender,
                text = text,
                timestamp = sbn.postTime,
                isSeen = false,
                hasDirectReply = hasReply
            )
        )
    }

    private fun extractMessageText(notification: Notification): String? {
        val extras = notification.extras ?: return null

        // Prefer MessagingStyle last message when available
        val messages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, android.os.Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                ?.filterIsInstance<android.os.Bundle>()
                ?.toTypedArray()
        }
        if (!messages.isNullOrEmpty()) {
            val last = messages.last()
            val msgText = last.getCharSequence("text")?.toString()?.trim()
            if (!msgText.isNullOrBlank()) return msgText
        }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        if (!bigText.isNullOrBlank()) return bigText

        return extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
    }

    private fun findDirectReplyAction(notification: Notification): Notification.Action? {
        val actions = notification.actions ?: return null
        return actions.firstOrNull { action ->
            action.actionIntent != null && !action.remoteInputs.isNullOrEmpty()
        }
    }

    private fun findFallbackReplyAction(notification: Notification): Notification.Action? {
        val actions = notification.actions ?: return null
        // Prefer exact "Reply" over "Reply all"
        val replyActions = actions.filter { action ->
            action.actionIntent != null &&
                action.title?.toString()?.contains("reply", ignoreCase = true) == true
        }
        return replyActions.firstOrNull {
            it.title?.toString()?.trim().equals("reply", ignoreCase = true)
        } ?: replyActions.firstOrNull()
    }

    private fun extractEmailAddress(vararg candidates: String?): String? {
        for (candidate in candidates) {
            if (candidate.isNullOrBlank()) continue
            val match = EMAIL_REGEX.find(candidate)
            if (match != null) return match.value
        }
        return null
    }

    companion object {
        private const val GMAIL_PACKAGE = "com.google.android.gm"
        private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, GhostNotificationService::class.java).flattenToString()
            return flat.contains(component)
        }
    }
}
