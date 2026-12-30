package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ConnectionStateLabel
import com.example.data.PcHostEntity
import com.example.network.DiscoveredDevice
import com.example.network.LocalNetStatus
import com.example.security.InputValidators
import com.example.ui.ActiveSessionState
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.FingerprintChip
import com.example.ui.components.LiveDot
import com.example.ui.components.SurfaceCard
import com.example.ui.components.osIcon
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald

@Composable
fun HostsScreen(
    hosts: List<PcHostEntity>,
    discoveredDevices: List<DiscoveredDevice>,
    isScanning: Boolean,
    scanMessage: String?,
    localNet: LocalNetStatus,
    session: ActiveSessionState,
    onRefreshNetwork: () -> Unit,
    onToggleScan: () -> Unit,
    onPairManual: () -> Unit,
    onPairDiscovered: (DiscoveredDevice) -> Unit,
    onOpenHostDeck: (PcHostEntity) -> Unit,
    onWakeHost: (PcHostEntity) -> Unit,
    onDeleteHost: (PcHostEntity) -> Unit,
    onOpenSetupScript: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<PcHostEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HeroBannerCard(
                    localNet = localNet,
                    isScanning = isScanning,
                    onRefreshNetwork = onRefreshNetwork,
                    onToggleScan = onToggleScan,
                    onPairManual = onPairManual,
                )
            }

            // Live mDNS Discovery panel
            item {
                AnimatedVisibility(visible = isScanning || discoveredDevices.isNotEmpty()) {
                    DiscoverySection(
                        devices = discoveredDevices,
                        isScanning = isScanning,
                        scanMessage = scanMessage,
                        onStopScan = onToggleScan,
                        onPairDevice = onPairDiscovered,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (hosts.isEmpty()) "Paired Workstations" else "Paired Workstations (${hosts.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(
                        onClick = onOpenSetupScript,
                        modifier = Modifier.testTag("hosts_setup_script_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("MSI & Setup")
                    }
                }
            }

            if (hosts.isEmpty()) {
                item {
                    EmptyHostsCard(
                        onScan = onToggleScan,
                        onPairManual = onPairManual,
                        onOpenSetupScript = onOpenSetupScript,
                    )
                }
            } else {
                items(hosts, key = { it.id }) { host ->
                    val isSelected = session.hostId == host.id
                    val status = when {
                        isSelected -> session.connectionState
                        host.pinnedCertSha256.isBlank() -> ConnectionStateLabel.UNPAIRED
                        else -> ConnectionStateLabel.OFFLINE
                    }
                    HostCard(
                        host = host,
                        status = status,
                        latencyMs = if (isSelected) session.lastLatencyMs else host.lastLatencyMs,
                        onConnect = { onOpenHostDeck(host) },
                        onWake = { onWakeHost(host) },
                        onDelete = { pendingDelete = host },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    pendingDelete?.let { host ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove ${host.name}?") },
            text = {
                Text(
                    "This erases the pinned TLS certificate fingerprint and encrypted pairing token from this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteHost(host)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalCoral),
                    modifier = Modifier.testTag("confirm_delete_host_button"),
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HeroBannerCard(
    localNet: LocalNetStatus,
    isScanning: Boolean,
    onRefreshNetwork: () -> Unit,
    onToggleScan: () -> Unit,
    onPairManual: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_deck_1798662512316)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9.2f),
        ) {
            AsyncImage(
                model = R.drawable.img_hero_deck_1798662512316,
                contentDescription = "Encrypted LAN link between mobile device and desktop PC",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEB0B0F14),
                                Color(0xCC0B0F14),
                                Color(0x330B0F14),
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (localNet.isOnLan) SignalEmerald.copy(alpha = 0.16f)
                        else SignalAmber.copy(alpha = 0.18f),
                        border = BorderStroke(
                            1.dp,
                            if (localNet.isOnLan) SignalEmerald.copy(alpha = 0.4f)
                            else SignalAmber.copy(alpha = 0.45f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (localNet.isOnLan) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = if (localNet.isOnLan) SignalEmerald else SignalAmber,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = buildString {
                                    append(localNet.transportLabel)
                                    localNet.localIpv4?.let { append(" · $it") }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (localNet.isOnLan) SignalEmerald else SignalAmber,
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefreshNetwork,
                        modifier = Modifier.testTag("refresh_network_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh local network status",
                            tint = Color(0xFFF1F5F9),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "LanDeck",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color(0xFFF1F5F9),
                    )
                    Text(
                        text = "Pinned TLS · Zero cloud relay",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onToggleScan,
                            modifier = Modifier.testTag("scan_lan_button"),
                        ) {
                            Icon(
                                imageVector = if (isScanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isScanning) "Stop Scan" else "Scan LAN")
                        }
                        FilledTonalButton(
                            onClick = onPairManual,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xCC1A222E),
                                contentColor = Color(0xFFF1F5F9),
                            ),
                            modifier = Modifier.testTag("hero_pair_manual_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pair PC")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverySection(
    devices: List<DiscoveredDevice>,
    isScanning: Boolean,
    scanMessage: String?,
    onStopScan: () -> Unit,
    onPairDevice: (DiscoveredDevice) -> Unit,
) {
    SurfaceCard(
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        LiveDot(color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isScanning) "Scanning Local Network" else "Discovered Hosts",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = scanMessage ?: "${devices.size} service(s) resolved via mDNS",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (isScanning) {
                    TextButton(onClick = onStopScan) {
                        Text("Stop")
                    }
                }
            }

            devices.forEach { device ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lan,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = device.serviceName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${device.hostAddress}:${device.port} · ${device.serviceType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { onPairDevice(device) },
                            modifier = Modifier.testTag("pair_discovered_${device.hostAddress}"),
                        ) {
                            Text("Pair")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostCard(
    host: PcHostEntity,
    status: ConnectionStateLabel,
    latencyMs: Int?,
    onConnect: () -> Unit,
    onWake: () -> Unit,
    onDelete: () -> Unit,
) {
    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = osIcon(host.osType),
                                contentDescription = host.osType,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = host.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${host.hostAddress}:${host.port}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ConnectionStatusPill(state = status, latencyMs = latencyMs)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FingerprintChip(
                    shortHex = InputValidators.shortFingerprint(host.pinnedCertSha256),
                    isVerified = host.pinnedCertSha256.isNotBlank(),
                )
                if (host.macAddress.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = "WoL ${host.macAddress.takeLast(8)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onConnect,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_deck_${host.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Deck", fontWeight = FontWeight.SemiBold)
                }

                FilledTonalIconButton(
                    onClick = onWake,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = SignalAmber.copy(alpha = 0.16f),
                        contentColor = SignalAmber,
                    ),
                    modifier = Modifier.testTag("wake_host_${host.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = "Send Wake-on-LAN packet to ${host.name}",
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_host_${host.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${host.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHostsCard(
    onScan: () -> Unit,
    onPairManual: () -> Unit,
    onOpenSetupScript: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_hosts_1798662511069)
    } else {
        null
    }

    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_hosts_1798662511069,
                contentDescription = "No paired PCs yet",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp)),
            )

            Text(
                text = "No workstations paired yet",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Install the Windows MSI agent (or run the Python script on macOS/Linux), scan the pairing QR code on screen, and control your PC over pinned TLS.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onPairManual,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_pair_button"),
                ) {
                    Text("Pair a PC")
                }
                OutlinedButton(
                    onClick = onScan,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_scan_button"),
                ) {
                    Text("Scan Wi-Fi")
                }
            }
            TextButton(
                onClick = onOpenSetupScript,
                modifier = Modifier.testTag("empty_script_button"),
            ) {
                Text("Windows MSI & Host Setup")
            }
        }
    }
}
