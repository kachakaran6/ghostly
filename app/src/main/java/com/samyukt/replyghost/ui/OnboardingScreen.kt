package com.samyukt.replyghost.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyukt.replyghost.R
import com.samyukt.replyghost.ui.theme.GhostColors

@Composable
fun OnboardingScreen(
    notificationGranted: Boolean,
    overlayGranted: Boolean,
    onRequestNotification: () -> Unit,
    onRequestOverlay: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GhostColors.Obsidian)
            .padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(GhostColors.Violet.copy(alpha = 0.45f), GhostColors.Slate)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_ghost),
                contentDescription = "ReplyGhost",
                modifier = Modifier.size(48.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "ReplyGhost",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = GhostColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Peek silently. Swipe once. Reply anywhere.",
            fontSize = 14.sp,
            color = GhostColors.TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(34.dp))

        PermissionCard(
            icon = Icons.Rounded.NotificationsActive,
            title = "Notification Access",
            description = "Reads new messages from apps you turn on. 100% private & stored only on your phone.",
            granted = notificationGranted,
            buttonLabel = "Allow Access",
            onClick = onRequestNotification
        )

        Spacer(modifier = Modifier.height(14.dp))

        PermissionCard(
            icon = Icons.Rounded.Layers,
            title = "Floating Bubble Overlay",
            description = "Shows your 24/7 floating circle and quick-reply mini-window over other apps.",
            granted = overlayGranted,
            buttonLabel = "Enable Overlay",
            onClick = onRequestOverlay
        )

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = GhostColors.Violet,
                contentColor = Color.White
            )
        ) {
            Text(
                text = "Start Ghost Mode",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (!notificationGranted || !overlayGranted) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "You can also finish granting permissions anytime from settings.",
                fontSize = 12.sp,
                color = GhostColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GhostColors.Slate,
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) GhostColors.Mint.copy(alpha = 0.6f) else GhostColors.NightEdge
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (granted) GhostColors.Mint.copy(alpha = 0.16f)
                            else GhostColors.Violet.copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (granted) GhostColors.Mint else GhostColors.Lavender,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GhostColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (granted) {
                    Text(
                        text = "Ready",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GhostColors.Mint
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                color = GhostColors.TextSecondary,
                lineHeight = 18.sp
            )
            if (!granted) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GhostColors.Steel,
                        contentColor = GhostColors.Lavender
                    )
                ) {
                    Text(text = buttonLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
