package com.samyukt.ghostly.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyukt.ghostly.data.GhostSettings
import com.samyukt.ghostly.data.SupportedApp
import com.samyukt.ghostly.data.SupportedApps
import com.samyukt.ghostly.ui.theme.GhostColors

@Composable
fun AppsToggleScreen(
    settings: GhostSettings,
    onToggleApp: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val installedApps = remember(context) { SupportedApps.installedApps(context) }
    val notInstalledApps = remember(context) { SupportedApps.notInstalledApps(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GhostColors.Obsidian)
            .padding(top = 18.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = "Connected Apps",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = GhostColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Only installed apps appear in your floating bubble.",
                fontSize = 13.sp,
                color = GhostColors.TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (installedApps.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = GhostColors.Slate,
                        border = BorderStroke(1.dp, GhostColors.NightEdge)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No supported apps installed",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GhostColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Install a supported messaging app like Gmail, Messages, Telegram, or WhatsApp to use quick reply.",
                                fontSize = 12.sp,
                                color = GhostColors.TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(installedApps, key = { it.packageName }) { app ->
                    val enabled = settings.enabledPackages.contains(app.packageName)
                    AppToggleRow(
                        app = app,
                        enabled = enabled,
                        installed = true,
                        onToggle = { onToggleApp(app.packageName, it) }
                    )
                }
            }

            if (notInstalledApps.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "NOT INSTALLED ON THIS DEVICE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = GhostColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                items(notInstalledApps, key = { it.packageName }) { app ->
                    AppToggleRow(
                        app = app,
                        enabled = false,
                        installed = false,
                        onToggle = {}
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun AppToggleRow(
    app: SupportedApp,
    enabled: Boolean,
    installed: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (installed) 1f else 0.52f),
        shape = RoundedCornerShape(20.dp),
        color = GhostColors.Slate,
        border = BorderStroke(
            1.dp,
            if (installed && enabled) GhostColors.Mint.copy(alpha = 0.35f) else GhostColors.NightEdge
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val context = LocalContext.current
            val iconBitmap = remember(app.packageName, installed) {
                if (installed) SupportedApps.loadAppIconBitmap(context, app.packageName, 128) else null
            }
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = app.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(app.brandColorHex)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.monogram,
                        color = if (app.brandColorHex == 0xFFFFFC00) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextPrimary
                )
                Text(
                    text = when {
                        !installed -> "Not installed · Hidden from bubble"
                        enabled -> "Listening silently"
                        else -> "Off"
                    },
                    fontSize = 12.sp,
                    color = when {
                        !installed -> GhostColors.TextSecondary
                        enabled -> GhostColors.Mint
                        else -> GhostColors.TextSecondary
                    }
                )
            }
            Switch(
                checked = enabled,
                enabled = installed,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = GhostColors.Mint,
                    uncheckedThumbColor = GhostColors.TextSecondary,
                    uncheckedTrackColor = GhostColors.Steel
                )
            )
        }
    }
}
