package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PcOsType
import com.example.security.InputValidators
import com.example.security.QrCodeScanner
import com.example.ui.PairingFormState
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PairHostSheet(
    state: PairingFormState,
    onDismiss: () -> Unit,
    onUpdate: ((PairingFormState) -> PairingFormState) -> Unit,
    onInspectCert: () -> Unit,
    onPairAndSave: () -> Unit,
    onSaveForLater: () -> Unit,
    onQrScanned: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Pair Local PC",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Strict TLS + SHA-256 certificate pinning",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("pair_sheet_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close pairing sheet",
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    QrCodeScanner.scan(
                        context = context,
                        onSuccess = onQrScanned,
                        onError = { msg -> onUpdate { it.copy(errorMessage = msg) } },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pair_scan_qr_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Pairing QR Code (from PC)")
            }

            OutlinedTextField(
                value = state.name,
                onValueChange = { v -> onUpdate { it.copy(name = v) } },
                label = { Text("Display Name") },
                placeholder = { Text("Studio Workstation") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pair_name_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = state.hostAddress,
                    onValueChange = { v -> onUpdate { it.copy(hostAddress = v) } },
                    label = { Text("IP or Hostname") },
                    placeholder = { Text("192.168.1.42") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .weight(1.7f)
                        .testTag("pair_host_input"),
                )
                OutlinedTextField(
                    value = state.port,
                    onValueChange = { v -> onUpdate { it.copy(port = v.filter { ch -> ch.isDigit() }) } },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .weight(0.8f)
                        .testTag("pair_port_input"),
                )
            }

            Text(
                text = "Operating System",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PcOsType.WINDOWS, PcOsType.MACOS, PcOsType.LINUX).forEach { os ->
                    FilterChip(
                        selected = state.osType == os,
                        onClick = { onUpdate { it.copy(osType = os) } },
                        label = { Text(os.label) },
                        modifier = Modifier.testTag("pair_os_${os.name.lowercase()}"),
                    )
                }
            }

            OutlinedTextField(
                value = state.macAddress,
                onValueChange = { v -> onUpdate { it.copy(macAddress = v) } },
                label = { Text("MAC Address (Optional, for Wake-on-LAN)") },
                placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pair_mac_input"),
            )

            // Step 1: Inspect & Pin TLS Certificate
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (state.inspectedCert != null) SignalEmerald.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outline,
                ),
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
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "TLS Certificate Pin",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        OutlinedButton(
                            onClick = onInspectCert,
                            enabled = !state.isInspecting,
                            modifier = Modifier.testTag("inspect_tls_button"),
                        ) {
                            if (state.isInspecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text("Inspect")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.manualFingerprint,
                        onValueChange = { v -> onUpdate { it.copy(manualFingerprint = v) } },
                        label = { Text("SHA-256 Fingerprint") },
                        placeholder = { Text("Inspect host or paste from terminal") },
                        textStyle = MaterialTheme.typography.labelSmall,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pair_fingerprint_input"),
                    )

                    if (state.inspectedCert != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = SignalEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Valid until ${state.inspectedCert.validUntil} · ${state.inspectedCert.subject}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SignalEmerald,
                            )
                        }
                    }

                    if (InputValidators.isValidSha256Fingerprint(state.manualFingerprint)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(
                                checked = state.fingerprintVerifiedByUser,
                                onCheckedChange = { checked ->
                                    onUpdate { it.copy(fingerprintVerifiedByUser = checked) }
                                },
                                modifier = Modifier.testTag("pair_verify_checkbox"),
                            )
                            Text(
                                text = "I verified this SHA-256 matches my PC agent terminal.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.pairingPin,
                onValueChange = { v -> onUpdate { it.copy(pairingPin = v.filter { ch -> ch.isDigit() }.take(8)) } },
                label = { Text("One-Time Pairing PIN") },
                placeholder = { Text("6-digit PIN from landeck_agent.py") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pair_pin_input"),
            )

            if (state.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SignalCoral.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SignalCoral.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = SignalCoral,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onPairAndSave,
                enabled = !state.isPairing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("pair_submit_button"),
            ) {
                if (state.isPairing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Completing TLS Handshake…")
                } else {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verify & Pair PC", fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedButton(
                onClick = onSaveForLater,
                enabled = !state.isPairing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_profile_later_button"),
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save Profile (Pair or Wake Later)")
            }
        }
    }
}
