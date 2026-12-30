package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AuditLogEntity
import com.example.data.UserPreferences
import com.example.network.LocalNetStatus
import com.example.ui.components.SurfaceCard
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    localNet: LocalNetStatus,
    isKeystoreAvailable: Boolean,
    auditLogs: List<AuditLogEntity>,
    onTrackpadSensitivity: (Float) -> Unit,
    onScrollSensitivity: (Float) -> Unit,
    onNaturalScrolling: (Boolean) -> Unit,
    onHapticsEnabled: (Boolean) -> Unit,
    onKeepScreenAwake: (Boolean) -> Unit,
    onDarkTheme: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
) {
    val timeFormat = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.US) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("Security & Settings", style = MaterialTheme.typography.headlineMedium)
            }

            // Security Posture Card
            item {
                SurfaceCard(
                    borderColor = SignalEmerald.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = SignalEmerald,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Security Posture", style = MaterialTheme.typography.titleMedium)
                        }
                        SecurityStatusRow(
                            icon = Icons.Rounded.Lock,
                            label = "Transport Policy",
                            value = "Strict TLS · Cleartext Blocked",
                            ok = true,
                        )
                        SecurityStatusRow(
                            icon = Icons.Rounded.Key,
                            label = "Token Storage",
                            value = if (isKeystoreAvailable) "Android Keystore AES-256-GCM" else "Software Keystore",
                            ok = isKeystoreAvailable,
                        )
                        SecurityStatusRow(
                            icon = Icons.Rounded.Wifi,
                            label = "Active Interface",
                            value = buildString {
                                append(localNet.transportLabel)
                                localNet.localIpv4?.let { append(" · $it") }
                            },
                            ok = localNet.isOnLan,
                        )
                    }
                }
            }

            // Input & Display Preferences
            item {
                SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Trackpad & Deck", style = MaterialTheme.typography.titleMedium)

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Cursor Sensitivity", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "%.1fx".format(prefs.trackpadSensitivity),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = prefs.trackpadSensitivity,
                                onValueChange = onTrackpadSensitivity,
                                valueRange = 0.6f..3.2f,
                                modifier = Modifier.testTag("slider_trackpad_sensitivity"),
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Scroll Speed", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "%.1fx".format(prefs.scrollSensitivity),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = prefs.scrollSensitivity,
                                onValueChange = onScrollSensitivity,
                                valueRange = 0.5f..2.8f,
                                modifier = Modifier.testTag("slider_scroll_sensitivity"),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PreferenceSwitchRow(
                            title = "Natural Scrolling",
                            subtitle = "Invert vertical scroll strip direction",
                            checked = prefs.naturalScrolling,
                            onCheckedChange = onNaturalScrolling,
                            testTag = "switch_natural_scroll",
                        )
                        PreferenceSwitchRow(
                            title = "Haptic Feedback",
                            subtitle = "Tactile click response on trackpad & deck buttons",
                            checked = prefs.hapticsEnabled,
                            onCheckedChange = onHapticsEnabled,
                            testTag = "switch_haptics",
                        )
                        PreferenceSwitchRow(
                            title = "Keep Screen Awake",
                            subtitle = "Prevent sleep while Control Deck is open",
                            checked = prefs.keepScreenAwake,
                            onCheckedChange = onKeepScreenAwake,
                            testTag = "switch_keep_awake",
                        )
                        PreferenceSwitchRow(
                            title = "Obsidian Dark Theme",
                            subtitle = "Low-glare studio console palette",
                            checked = prefs.darkTheme,
                            onCheckedChange = onDarkTheme,
                            testTag = "switch_dark_theme",
                        )
                    }
                }
            }

            // Audit Log Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Security & Activity Log (${auditLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (auditLogs.isNotEmpty()) {
                        TextButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_logs_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            if (auditLogs.isEmpty()) {
                item {
                    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No pairing, TLS, or Wake-on-LAN events recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(auditLogs, key = { it.id }) { log ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = if (log.isWarning) Icons.Rounded.WarningAmber else Icons.Rounded.Security,
                                contentDescription = null,
                                tint = when {
                                    log.eventType == "TLS_REJECT" -> SignalCoral
                                    log.isWarning -> SignalAmber
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${log.eventType} · ${log.hostName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = timeFormat.format(Date(log.timestampEpochMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SecurityStatusRow(
    icon: ImageVector,
    label: String,
    value: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = if (ok) SignalEmerald else SignalAmber,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
