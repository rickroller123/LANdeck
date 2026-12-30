package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopMac
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ConnectionStateLabel
import com.example.data.PcOsType
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald

fun osIcon(osTypeName: String): ImageVector = when (runCatching { PcOsType.valueOf(osTypeName) }.getOrNull()) {
    PcOsType.WINDOWS -> Icons.Rounded.DesktopWindows
    PcOsType.MACOS -> Icons.Rounded.DesktopMac
    PcOsType.LINUX -> Icons.Rounded.Terminal
    else -> Icons.Rounded.Dns
}

@Composable
fun ConnectionStatusPill(
    state: ConnectionStateLabel,
    latencyMs: Int? = null,
    modifier: Modifier = Modifier,
) {
    val (label, color, icon) = when (state) {
        ConnectionStateLabel.ONLINE_VERIFIED -> Triple(
            if (latencyMs != null) "TLS · ${latencyMs}ms" else "TLS Verified",
            SignalEmerald,
            Icons.Rounded.VerifiedUser,
        )
        ConnectionStateLabel.TLS_MISMATCH -> Triple(
            "Cert Changed",
            SignalCoral,
            Icons.Rounded.GppBad,
        )
        ConnectionStateLabel.UNPAIRED -> Triple(
            "Unpaired",
            SignalAmber,
            Icons.Rounded.LockOpen,
        )
        ConnectionStateLabel.OFFLINE -> Triple(
            "Offline",
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.LinkOff,
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color,
            )
        }
    }
}

@Composable
fun LiveDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .drawBehind {
                drawCircle(color = color.copy(alpha = 0.35f), radius = size.minDimension * 0.9f)
                drawCircle(color = color, radius = size.minDimension * 0.48f)
            }
    )
}

@Composable
fun FingerprintChip(
    shortHex: String,
    isVerified: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = if (isVerified) MaterialTheme.colorScheme.primary else SignalAmber
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .drawBehind { drawCircle(accent) },
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isVerified) "SHA-256 · $shortHex" else "No TLS Pin",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
        }
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp,
        content = content,
    )
}
