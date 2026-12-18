package com.samyukt.replyghost.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.samyukt.replyghost.data.ConversationSummary
import com.samyukt.replyghost.data.GhostSettings
import com.samyukt.replyghost.ui.theme.GhostColors

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
fun GhostApp(
    settings: GhostSettings,
    conversations: List<ConversationSummary>,
    overlayGranted: Boolean,
    onToggleBubble: (Boolean) -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onUpdateSettings: ((GhostSettings) -> GhostSettings) -> Unit,
    onAddDemoMessage: () -> Unit,
    onMarkSeen: (String) -> Unit,
    onClearInbox: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val tabs = remember {
        listOf(
            NavTab("Inbox", Icons.Rounded.Inbox),
            NavTab("Apps", Icons.Rounded.Apps),
            NavTab("Bubble", Icons.Rounded.Tune)
        )
    }
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = GhostColors.Obsidian,
        bottomBar = {
            NavigationBar(containerColor = GhostColors.Slate) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GhostColors.Lavender,
                            selectedTextColor = GhostColors.Lavender,
                            indicatorColor = GhostColors.Violet.copy(alpha = 0.22f),
                            unselectedIconColor = GhostColors.TextSecondary,
                            unselectedTextColor = GhostColors.TextSecondary
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (selectedTab) {
                0 -> InboxScreen(
                    settings = settings,
                    conversations = conversations,
                    overlayGranted = overlayGranted,
                    onToggleBubble = onToggleBubble,
                    onAddDemoMessage = onAddDemoMessage,
                    onMarkSeen = onMarkSeen
                )
                1 -> AppsToggleScreen(
                    settings = settings,
                    onToggleApp = onToggleApp
                )
                2 -> SettingsScreen(
                    settings = settings,
                    onUpdate = onUpdateSettings,
                    onClearInbox = onClearInbox,
                    onOpenPermissions = onOpenPermissions
                )
            }
        }
    }
}
