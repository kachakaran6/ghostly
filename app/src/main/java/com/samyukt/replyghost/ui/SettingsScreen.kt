package com.samyukt.replyghost.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyukt.replyghost.data.GhostSettings
import com.samyukt.replyghost.ui.theme.GhostColors

@Composable
fun SettingsScreen(
    settings: GhostSettings,
    onUpdate: ((GhostSettings) -> GhostSettings) -> Unit,
    onClearInbox: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GhostColors.Obsidian)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Text(
            text = "Bubble & Tones",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = GhostColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Tune your 24/7 floating circle and AI tone pills.",
            fontSize = 13.sp,
            color = GhostColors.TextSecondary
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Bubble Appearance Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = GhostColors.Slate,
            border = BorderStroke(1.dp, GhostColors.NightEdge)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Bubble Size · ${settings.bubbleSizeDp}dp",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextPrimary
                )
                Slider(
                    value = settings.bubbleSizeDp.toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(bubbleSizeDp = v.toInt()) } },
                    valueRange = 44f..72f,
                    colors = SliderDefaults.colors(
                        thumbColor = GhostColors.Violet,
                        activeTrackColor = GhostColors.Violet,
                        inactiveTrackColor = GhostColors.Steel
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Idle Opacity · ${(settings.idleOpacity * 100).toInt()}%",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextPrimary
                )
                Slider(
                    value = settings.idleOpacity,
                    onValueChange = { v -> onUpdate { it.copy(idleOpacity = v) } },
                    valueRange = 0.25f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = GhostColors.Lavender,
                        activeTrackColor = GhostColors.Lavender,
                        inactiveTrackColor = GhostColors.Steel
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                ToggleRow(
                    title = "Haptic Pulse on Swipe",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(hapticsEnabled = v) } }
                )
                ToggleRow(
                    title = "Snap Bubble to Screen Edge",
                    checked = settings.snapToEdge,
                    onCheckedChange = { v -> onUpdate { it.copy(snapToEdge = v) } }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Tone Pills Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = GhostColors.Slate,
            border = BorderStroke(1.dp, GhostColors.NightEdge)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "ReplyGhost Tone Pills",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Short" to GhostColors.ToneShort,
                        "Funny" to GhostColors.ToneFunny,
                        "Pro" to GhostColors.ToneProfessional,
                        "Decline" to GhostColors.ToneDecline
                    ).forEach { (label, color) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = color.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, color)
                        ) {
                            Text(
                                text = label,
                                color = color,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Gemini API Key (Optional)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextPrimary
                )
                Text(
                    text = "Leave blank to use instant built-in offline smart replies.",
                    fontSize = 12.sp,
                    color = GhostColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = settings.apiKey,
                    onValueChange = { v -> onUpdate { it.copy(apiKey = v) } },
                    placeholder = { Text("AIza...", color = GhostColors.TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GhostColors.Violet,
                        unfocusedBorderColor = GhostColors.NightEdge,
                        focusedTextColor = GhostColors.TextPrimary,
                        unfocusedTextColor = GhostColors.TextPrimary,
                        focusedContainerColor = GhostColors.Steel,
                        unfocusedContainerColor = GhostColors.Steel
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenPermissions,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GhostColors.NightEdge)
            ) {
                Text("Permissions", color = GhostColors.Lavender)
            }
            OutlinedButton(
                onClick = onClearInbox,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GhostColors.Coral.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = GhostColors.Coral)
            ) {
                Text("Clear Inbox")
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            color = GhostColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = GhostColors.Mint,
                uncheckedThumbColor = GhostColors.TextSecondary,
                uncheckedTrackColor = GhostColors.Steel
            )
        )
    }
}
