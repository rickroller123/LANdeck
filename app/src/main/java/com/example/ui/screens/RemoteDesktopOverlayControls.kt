package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.RemoteInputMode
import com.example.ui.ScreenQuality
import com.example.ui.ScreenStreamState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteKeyboardDock(
    hostName: String,
    onSendText: (String) -> Unit,
    onSendKeyCombo: (List<String>) -> Unit,
    onClose: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(false) }
    var win by remember { mutableStateOf(false) }
    var showFnRow by remember { mutableStateOf(false) }

    fun emitKey(key: String) {
        val combo = buildList {
            if (ctrl) add("ctrl")
            if (alt) add("alt")
            if (shift) add("shift")
            if (win) add("win")
            add(key)
        }
        onSendKeyCombo(combo)
        ctrl = false; alt = false; shift = false; win = false
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Type to $hostName…") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("screen_quick_text_input"),
                )
                FilledIconButton(
                    onClick = {
                        if (draft.isNotEmpty()) {
                            onSendText(draft)
                            draft = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("screen_quick_text_send"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send text")
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("screen_keyboard_close"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close keyboard")
                }
            }

            // Modifiers + core keys row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(selected = ctrl, onClick = { ctrl = !ctrl }, label = { Text("Ctrl") })
                FilterChip(selected = alt, onClick = { alt = !alt }, label = { Text("Alt") })
                FilterChip(selected = shift, onClick = { shift = !shift }, label = { Text("Shift") })
                FilterChip(selected = win, onClick = { win = !win }, label = { Text("Win") })
                FilterChip(selected = showFnRow, onClick = { showFnRow = !showFnRow }, label = { Text("F1–12") })
                OutlinedButton(onClick = { emitKey("esc") }, modifier = Modifier.height(48.dp)) { Text("Esc") }
                OutlinedButton(onClick = { emitKey("tab") }, modifier = Modifier.height(48.dp)) { Text("Tab") }
                OutlinedButton(onClick = { emitKey("backspace") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = { emitKey("delete") }, modifier = Modifier.height(48.dp)) { Text("Del") }
                OutlinedButton(onClick = { emitKey("space") }, modifier = Modifier.height(48.dp)) { Text("Space") }
                FilledTonalButton(onClick = { emitKey("enter") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, contentDescription = "Enter", modifier = Modifier.size(16.dp))
                }
            }

            // Arrow keys + Power chords row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { emitKey("left") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Left", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = { emitKey("up") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = { emitKey("down") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = { emitKey("right") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Right", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("alt", "tab")) }, modifier = Modifier.height(48.dp)) { Text("Alt+Tab") }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("ctrl", "shift", "esc")) }, modifier = Modifier.height(48.dp)) { Text("Task Mgr") }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("win", "d")) }, modifier = Modifier.height(48.dp)) { Text("Desktop") }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("ctrl", "c")) }, modifier = Modifier.height(48.dp)) { Text("Copy") }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("ctrl", "v")) }, modifier = Modifier.height(48.dp)) { Text("Paste") }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("ctrl", "z")) }, modifier = Modifier.height(48.dp)) { Text("Undo") }
                OutlinedButton(onClick = { onSendKeyCombo(listOf("win", "shift", "s")) }, modifier = Modifier.height(48.dp)) { Text("Snip") }
            }

            if (showFnRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..12).forEach { n ->
                        OutlinedButton(
                            onClick = { emitKey("f$n") },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("F$n")
                        }
                    }
                    OutlinedButton(onClick = { emitKey("home") }, modifier = Modifier.height(48.dp)) { Text("Home") }
                    OutlinedButton(onClick = { emitKey("end") }, modifier = Modifier.height(48.dp)) { Text("End") }
                    OutlinedButton(onClick = { emitKey("pageup") }, modifier = Modifier.height(48.dp)) { Text("PgUp") }
                    OutlinedButton(onClick = { emitKey("pagedown") }, modifier = Modifier.height(48.dp)) { Text("PgDn") }
                    OutlinedButton(onClick = { emitKey("printscreen") }, modifier = Modifier.height(48.dp)) { Text("PrtSc") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemoteSettingsSheet(
    hostName: String,
    state: ScreenStreamState,
    onDismiss: () -> Unit,
    onQualityChange: (ScreenQuality) -> Unit,
    onInputModeChange: (RemoteInputMode) -> Unit,
    onSelectMonitor: (Int) -> Unit,
    onToggleStatsHud: () -> Unit,
    onPullClipboard: () -> Unit,
    onPushClipboard: () -> Unit,
    onPowerAction: (String) -> Unit,
    onSendKeyCombo: (List<String>) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Remote Session · $hostName",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Input mode (CRD Touch vs Parsec Cursor)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Input Mode", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RemoteInputMode.entries.forEach { m ->
                        FilterChip(
                            selected = state.inputMode == m,
                            onClick = { onInputModeChange(m) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (m == RemoteInputMode.TOUCH) Icons.Rounded.TouchApp else Icons.Rounded.Mouse,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(if (m == RemoteInputMode.TOUCH) "Direct Touch" else "Trackpad Cursor")
                            },
                            modifier = Modifier.testTag("sheet_input_${m.name.lowercase()}"),
                        )
                    }
                }
            }

            // Stream quality / bitrate target
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Stream Quality", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Q${state.activeJpegQuality} · ${(state.activeScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScreenQuality.entries.forEach { preset ->
                        FilterChip(
                            selected = state.quality == preset,
                            onClick = { onQualityChange(preset) },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("sheet_quality_${preset.name.lowercase()}"),
                        )
                    }
                }
            }

            // Multi-monitor picker
            if (state.monitors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Display Monitor", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.monitors.forEach { mon ->
                            FilterChip(
                                selected = state.selectedMonitorIndex == mon.index,
                                onClick = { onSelectMonitor(mon.index) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Mon ${mon.index + 1} (${mon.width}×${mon.height})") },
                                modifier = Modifier.testTag("sheet_monitor_${mon.index}"),
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // Two-way clipboard sync (Chrome Remote Desktop style)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Clipboard Sync", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            onPullClipboard()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("clipboard_pull_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PC → Phone")
                    }
                    FilledTonalButton(
                        onClick = {
                            onPushClipboard()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("clipboard_push_button"),
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Phone → PC")
                    }
                }
            }

            // Telemetry HUD switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Performance HUD", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = state.showStatsHud,
                    onCheckedChange = { onToggleStatsHud() },
                    modifier = Modifier.testTag("sheet_toggle_hud"),
                )
            }

            // Quick host actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onSendKeyCombo(listOf("ctrl", "c"))
                        onDismiss()
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = {
                        onSendKeyCombo(listOf("ctrl", "v"))
                        onDismiss()
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Paste")
                }
                OutlinedButton(
                    onClick = {
                        onPowerAction("display_off")
                        onDismiss()
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sleep Display")
                }
                OutlinedButton(
                    onClick = {
                        onPowerAction("lock")
                        onDismiss()
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lock PC")
                }
            }
        }
    }
}
