package com.samyukt.replyghost.data

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap

data class DirectReplyHandle(
    val actionIntent: PendingIntent,
    val remoteInputs: Array<RemoteInput>,
    val packageName: String,
    val timestamp: Long
)

data class NotificationActionHandle(
    val replyActionIntent: PendingIntent?,
    val contentIntent: PendingIntent?,
    val packageName: String,
    val subject: String? = null,
    val senderEmail: String? = null,
    val timestamp: Long
)

enum class ReplyOutcome {
    SENT_DIRECTLY,
    OPENED_REPLY_COMPOSER,
    OPENED_COMPOSE_PREFILLED,
    OPENED_THREAD,
    OPENED_APP,
    COPIED_ONLY
}

object ReplyStore {
    private val handles = ConcurrentHashMap<String, DirectReplyHandle>()
    private val actionHandles = ConcurrentHashMap<String, NotificationActionHandle>()

    fun put(conversationKey: String, handle: DirectReplyHandle) {
        handles[conversationKey] = handle
    }

    fun putActionHandle(conversationKey: String, handle: NotificationActionHandle) {
        actionHandles[conversationKey] = handle
    }

    fun hasReply(conversationKey: String): Boolean = handles.containsKey(conversationKey)

    fun hasFallbackReplyAction(conversationKey: String): Boolean =
        actionHandles[conversationKey]?.replyActionIntent != null

    fun hasContentIntent(conversationKey: String): Boolean =
        actionHandles[conversationKey]?.contentIntent != null

    fun sendReply(context: Context, conversationKey: String, replyText: String): Boolean {
        val handle = handles[conversationKey] ?: return false
        return try {
            val intent = Intent().apply {
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            val bundle = Bundle()
            for (input in handle.remoteInputs) {
                bundle.putCharSequence(input.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(handle.remoteInputs, intent, bundle)
            handle.actionIntent.send(context, 0, intent)
            true
        } catch (_: PendingIntent.CanceledException) {
            handles.remove(conversationKey)
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun sendReplyOrOpen(
        context: Context,
        conversationKey: String,
        packageName: String,
        replyText: String
    ): ReplyOutcome {
        // 1. Silent inline RemoteInput reply when available (WhatsApp, Telegram, SMS, IG, etc.)
        if (sendReply(context, conversationKey, replyText)) {
            return ReplyOutcome.SENT_DIRECTLY
        }

        // Copy reply so the user never loses it on fallback paths
        copyToClipboard(context, replyText)

        if (!SupportedApps.isInstalled(context, packageName)) {
            return ReplyOutcome.COPIED_ONLY
        }

        val actionHandle = actionHandles[conversationKey]
        if (actionHandle != null) {
            // 2. Notification's native "Reply" PendingIntent (e.g., Gmail Reply button)
            val replyIntent = actionHandle.replyActionIntent
            if (replyIntent != null && sendPendingIntent(context, replyIntent, conversationKey, isReplyAction = true)) {
                return ReplyOutcome.OPENED_REPLY_COMPOSER
            }

            // 3. For Gmail/email, open a pre-filled compose intent when we have a sender email address
            if (packageName == GMAIL_PACKAGE && !actionHandle.senderEmail.isNullOrBlank()) {
                if (openEmailCompose(context, packageName, actionHandle.senderEmail, actionHandle.subject, replyText)) {
                    return ReplyOutcome.OPENED_COMPOSE_PREFILLED
                }
            }

            // 4. Open the exact notification thread instead of the generic app inbox
            val contentIntent = actionHandle.contentIntent
            if (contentIntent != null && sendPendingIntent(context, contentIntent, conversationKey, isReplyAction = false)) {
                return ReplyOutcome.OPENED_THREAD
            }
        }

        // 5. Last resort: launch the app itself
        return if (openSourceApp(context, packageName)) {
            ReplyOutcome.OPENED_APP
        } else {
            ReplyOutcome.COPIED_ONLY
        }
    }

    fun toastMessageFor(outcome: ReplyOutcome, appName: String): String = when (outcome) {
        ReplyOutcome.SENT_DIRECTLY -> "Sent via $appName ✓"
        ReplyOutcome.OPENED_REPLY_COMPOSER -> "Copied! Paste in $appName reply"
        ReplyOutcome.OPENED_COMPOSE_PREFILLED -> "Opened $appName reply with your text"
        ReplyOutcome.OPENED_THREAD -> "Copied! Paste in the opened $appName chat"
        ReplyOutcome.OPENED_APP -> "Copied! Paste in $appName"
        ReplyOutcome.COPIED_ONLY -> "Reply copied ($appName not installed)"
    }

    private fun copyToClipboard(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ReplyGhost", text))
    }

    private fun sendPendingIntent(
        context: Context,
        pendingIntent: PendingIntent,
        conversationKey: String,
        isReplyAction: Boolean
    ): Boolean {
        return try {
            val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
            } else {
                null
            }
            if (options != null) {
                pendingIntent.send(context, 0, null, null, null, null, options)
            } else {
                pendingIntent.send()
            }
            true
        } catch (_: PendingIntent.CanceledException) {
            val existing = actionHandles[conversationKey]
            if (existing != null) {
                actionHandles[conversationKey] = if (isReplyAction) {
                    existing.copy(replyActionIntent = null)
                } else {
                    existing.copy(contentIntent = null)
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun openEmailCompose(
        context: Context,
        packageName: String,
        toEmail: String,
        subject: String?,
        body: String
    ): Boolean {
        return try {
            val cleanSubject = subject?.trim().orEmpty()
            val replySubject = when {
                cleanSubject.isEmpty() -> ""
                cleanSubject.startsWith("re:", ignoreCase = true) -> cleanSubject
                else -> "Re: $cleanSubject"
            }
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                setPackage(packageName)
                putExtra(Intent.EXTRA_EMAIL, arrayOf(toEmail))
                if (replySubject.isNotEmpty()) putExtra(Intent.EXTRA_SUBJECT, replySubject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun openSourceApp(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private const val GMAIL_PACKAGE = "com.google.android.gm"
}
