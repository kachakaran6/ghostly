package com.samyukt.replyghost

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.samyukt.replyghost.data.GhostPreferences
import com.samyukt.replyghost.data.GhostRepository
import com.samyukt.replyghost.data.MessageEntity
import com.samyukt.replyghost.data.SupportedApps
import com.samyukt.replyghost.service.FloatingBubbleService
import com.samyukt.replyghost.service.GhostNotificationService
import com.samyukt.replyghost.ui.GhostApp
import com.samyukt.replyghost.ui.OnboardingScreen
import com.samyukt.replyghost.ui.theme.ReplyGhostTheme

class MainActivity : ComponentActivity() {

    private lateinit var prefs: GhostPreferences
    private lateinit var repo: GhostRepository

    private var notificationGrantedState = mutableStateOf(false)
    private var overlayGrantedState = mutableStateOf(false)
    private var demoCounter = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = GhostPreferences.get(this)
        repo = GhostRepository.get(this)
        refreshPermissions()

        setContent {
            ReplyGhostTheme {
                val settings by prefs.settings.collectAsState()
                val conversations by repo.conversations.collectAsState()
                val notificationGranted by notificationGrantedState
                val overlayGranted by overlayGrantedState
                var forceOnboarding by remember { mutableStateOf(false) }

                if (!settings.onboardingDone || forceOnboarding) {
                    OnboardingScreen(
                        notificationGranted = notificationGranted,
                        overlayGranted = overlayGranted,
                        onRequestNotification = { openNotificationAccessSettings() },
                        onRequestOverlay = { openOverlaySettings() },
                        onContinue = {
                            prefs.update { it.copy(onboardingDone = true) }
                            forceOnboarding = false
                            if (Settings.canDrawOverlays(this)) {
                                prefs.update { it.copy(bubbleEnabled = true) }
                                FloatingBubbleService.start(this)
                            }
                        }
                    )
                } else {
                    GhostApp(
                        settings = settings,
                        conversations = conversations,
                        overlayGranted = overlayGranted,
                        onToggleBubble = { enable ->
                            if (enable) {
                                if (!Settings.canDrawOverlays(this)) {
                                    Toast.makeText(
                                        this,
                                        "Enable Display over other apps first",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    openOverlaySettings()
                                } else {
                                    prefs.update { it.copy(bubbleEnabled = true) }
                                    FloatingBubbleService.start(this)
                                }
                            } else {
                                prefs.update { it.copy(bubbleEnabled = false) }
                                FloatingBubbleService.stop(this)
                            }
                        },
                        onToggleApp = { pkg, enabled ->
                            prefs.togglePackage(pkg, enabled)
                        },
                        onUpdateSettings = { transform ->
                            prefs.update(transform)
                        },
                        onAddDemoMessage = { insertDemoMessage() },
                        onMarkSeen = { key -> repo.markConversationSeen(key) },
                        onClearInbox = {
                            repo.clearAll()
                            Toast.makeText(this, "Ghost Inbox cleared", Toast.LENGTH_SHORT).show()
                        },
                        onOpenPermissions = { forceOnboarding = true }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        notificationGrantedState.value = GhostNotificationService.isPermissionGranted(this)
        overlayGrantedState.value = Settings.canDrawOverlays(this)
    }

    private fun openNotificationAccessSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun openOverlaySettings() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun insertDemoMessage() {
        val samples = listOf(
            Triple("com.whatsapp", "Aarav", "Hey! Are we still on for coffee at 6?"),
            Triple("com.instagram.android", "Riya", "Bro send that PDF notes link when you're free"),
            Triple("com.google.android.gm", "Placement Cell", "Reminder: Please confirm your interview slot before 5 PM."),
            Triple("com.snapchat.android", "Kabir", "Where have you reached? 😂"),
            Triple("org.telegram.messenger", "Dev Group", "Can you push the latest build?"),
            Triple("com.google.android.apps.messaging", "Mom", "Reach home safely and call me.")
        ).filter { (pkg, _, _) -> SupportedApps.isInstalled(this, pkg) }

        if (samples.isEmpty()) {
            Toast.makeText(this, "No supported messaging apps installed", Toast.LENGTH_SHORT).show()
            return
        }

        val (pkg, sender, text) = samples[demoCounter % samples.size]
        demoCounter++
        repo.insertMessage(
            MessageEntity(
                packageName = pkg,
                conversationKey = "$pkg::${sender.lowercase()}",
                sender = sender,
                text = text,
                timestamp = System.currentTimeMillis(),
                isSeen = false,
                hasDirectReply = false
            )
        )
    }
}
