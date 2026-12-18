package com.samyukt.replyghost.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyukt.replyghost.ai.SmartReplyEngine
import com.samyukt.replyghost.data.ConversationSummary
import com.samyukt.replyghost.data.GhostSettings
import com.samyukt.replyghost.data.ReplyStore
import com.samyukt.replyghost.data.SupportedApps
import com.samyukt.replyghost.ui.theme.GhostColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    settings: GhostSettings,
    conversations: List<ConversationSummary>,
    overlayGranted: Boolean,
    onToggleBubble: (Boolean) -> Unit,
    onAddDemoMessage: () -> Unit,
    onMarkSeen: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedPkg by remember { mutableStateOf<String?>(null) }
    var activeConversation by remember { mutableStateOf<ConversationSummary?>(null) }

    val availableApps = remember(context, conversations) {
        val convPkgs = conversations.map { it.packageName }.toSet()
        SupportedApps.ALL.filter {
            SupportedApps.isInstalled(context, it.packageName) || convPkgs.contains(it.packageName)
        }
    }

    val filtered = remember(conversations, selectedPkg) {
        if (selectedPkg == null) conversations
        else conversations.filter { it.packageName == selectedPkg }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GhostColors.Obsidian)
            .padding(top = 18.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ghost Inbox",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = GhostColors.TextPrimary
                )
                Text(
                    text = "All unseen messages in one place",
                    fontSize = 13.sp,
                    color = GhostColors.TextSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (settings.bubbleEnabled) GhostColors.Mint.copy(alpha = 0.14f) else GhostColors.Steel,
                border = BorderStroke(
                    1.dp,
                    if (settings.bubbleEnabled) GhostColors.Mint.copy(alpha = 0.5f) else GhostColors.NightEdge
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (settings.bubbleEnabled) GhostColors.Mint else GhostColors.TextSecondary)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (settings.bubbleEnabled) "Live" else "Paused",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (settings.bubbleEnabled) GhostColors.Mint else GhostColors.TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Master 24/7 Floating Bubble Toggle Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(20.dp),
            color = GhostColors.Slate,
            border = BorderStroke(
                1.dp,
                if (settings.bubbleEnabled) GhostColors.Violet.copy(alpha = 0.55f) else GhostColors.NightEdge
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "24/7 Floating Bubble",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GhostColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (overlayGranted) "Hold & swipe to peek any app"
                        else "Tap toggle to enable overlay permission",
                        fontSize = 12.sp,
                        color = GhostColors.TextSecondary
                    )
                }
                Switch(
                    checked = settings.bubbleEnabled,
                    onCheckedChange = onToggleBubble,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GhostColors.Violet,
                        uncheckedThumbColor = GhostColors.TextSecondary,
                        uncheckedTrackColor = GhostColors.Steel
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // App Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedPkg == null,
                    onClick = { selectedPkg = null },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GhostColors.Violet,
                        selectedLabelColor = Color.White,
                        containerColor = GhostColors.Slate,
                        labelColor = GhostColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedPkg == null,
                        borderColor = GhostColors.NightEdge,
                        selectedBorderColor = GhostColors.Violet
                    ),
                    shape = RoundedCornerShape(999.dp)
                )
            }
            items(availableApps) { app ->
                val isSelected = selectedPkg == app.packageName
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedPkg = if (isSelected) null else app.packageName },
                    label = { Text(app.shortName) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(app.brandColorHex),
                        selectedLabelColor = if (app.brandColorHex == 0xFFFFFC00) Color.Black else Color.White,
                        containerColor = GhostColors.Slate,
                        labelColor = GhostColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = GhostColors.NightEdge,
                        selectedBorderColor = Color(app.brandColorHex)
                    ),
                    shape = RoundedCornerShape(999.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "All quiet for now",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GhostColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "New unseen messages from your enabled apps will appear here automatically.",
                        fontSize = 13.sp,
                        color = GhostColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    OutlinedButton(
                        onClick = onAddDemoMessage,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, GhostColors.Violet)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = GhostColors.Lavender,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send Test Message", color = GhostColors.Lavender)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.conversationKey }) { summary ->
                    ConversationCard(
                        summary = summary,
                        onClick = { activeConversation = summary }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        OutlinedButton(
                            onClick = onAddDemoMessage,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, GhostColors.NightEdge)
                        ) {
                            Text("Simulate New Message", color = GhostColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    activeConversation?.let { summary ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var replyText by remember(summary.conversationKey) { mutableStateOf("") }
        var tones by remember(summary.conversationKey) {
            mutableStateOf(SmartReplyEngine.offlineFallback(summary.lastMessage))
        }

        LaunchedEffect(summary.conversationKey, settings.apiKey) {
            if (settings.apiKey.isNotBlank()) {
                tones = SmartReplyEngine.generate(
                    summary.conversationKey,
                    summary.lastMessage,
                    settings.apiKey
                )
            }
        }

        ModalBottomSheet(
            onDismissRequest = { activeConversation = null },
            sheetState = sheetState,
            containerColor = GhostColors.Slate
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = summary.sender,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = GhostColors.TextPrimary
                )
                Text(
                    text = "${SupportedApps.displayNameFor(summary.packageName)} · Unseen peek",
                    fontSize = 12.sp,
                    color = GhostColors.Mint
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GhostColors.Steel
                ) {
                    Text(
                        text = summary.lastMessage,
                        color = GhostColors.TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "ReplyGhost Tone Pills",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val items = listOf(
                        Triple("Short", tones.short, GhostColors.ToneShort),
                        Triple("Funny", tones.funny, GhostColors.ToneFunny),
                        Triple("Professional", tones.professional, GhostColors.ToneProfessional),
                        Triple("Decline", tones.decline, GhostColors.ToneDecline),
                    )
                    items(items) { (label, text, accent) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent),
                            modifier = Modifier.clickable { replyText = text }
                        ) {
                            Text(
                                text = label,
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("Write a reply...", color = GhostColors.TextSecondary) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(999.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GhostColors.Violet,
                            unfocusedBorderColor = GhostColors.NightEdge,
                            focusedTextColor = GhostColors.TextPrimary,
                            unfocusedTextColor = GhostColors.TextPrimary,
                            focusedContainerColor = GhostColors.Steel,
                            unfocusedContainerColor = GhostColors.Steel
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val trimmed = replyText.trim()
                            if (trimmed.isEmpty()) return@IconButton
                            val outcome = ReplyStore.sendReplyOrOpen(
                                context,
                                summary.conversationKey,
                                summary.packageName,
                                trimmed
                            )
                            Toast.makeText(
                                context,
                                ReplyStore.toastMessageFor(
                                    outcome,
                                    SupportedApps.displayNameFor(summary.packageName)
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                            onMarkSeen(summary.conversationKey)
                            activeConversation = null
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GhostColors.Violet)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "Send",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationCard(
    summary: ConversationSummary,
    onClick: () -> Unit
) {
    val app = SupportedApps.byPackage(summary.packageName)
    val badgeColor = Color(SupportedApps.colorFor(summary.packageName))

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = GhostColors.Slate,
        border = BorderStroke(1.dp, GhostColors.NightEdge)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = app?.monogram ?: "G",
                    color = if (app?.brandColorHex == 0xFFFFFC00) Color.Black else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = summary.sender,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GhostColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatRelativeTime(summary.lastTimestamp),
                        fontSize = 11.sp,
                        color = GhostColors.TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = summary.lastMessage,
                    fontSize = 13.sp,
                    color = GhostColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (summary.unseenCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(GhostColors.Coral),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = summary.unseenCount.coerceAtMost(99).toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun formatRelativeTime(ts: Long): String {
    val diffSec = ((System.currentTimeMillis() - ts) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "now"
        diffSec < 3600 -> "${diffSec / 60}m"
        diffSec < 86400 -> "${diffSec / 3600}h"
        else -> "${diffSec / 86400}d"
    }
}
