package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ConnectionStateLabel
import com.example.data.MacroActionEntity
import com.example.data.PcHostEntity
import com.example.ui.ActiveSessionState
import com.example.ui.RemoteInputMode
import com.example.ui.ScreenQuality
import com.example.ui.ScreenStreamState
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.SurfaceCard
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald
import kotlin.math.abs

private enum class DeckMode(val label: String) {
    SCREEN("Screen"),
    TRACKPAD("Trackpad"),
    MEDIA("Media"),
    KEYS("Keys"),
    MACROS("Macros"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlDeckScreen(
    hosts: List<PcHostEntity>,
    macros: List<MacroActionEntity>,
    session: ActiveSessionState,
    screenState: ScreenStreamState,
    hapticsEnabled: Boolean,
    keepScreenAwake: Boolean,
    onSelectHost: (PcHostEntity) -> Unit,
    onReconnect: (PcHostEntity) -> Unit,
    onWakeHost: (PcHostEntity) -> Unit,
    onOpenHostsTab: () -> Unit,
    onMouseMove: (Float, Float) -> Unit,
    onMouseClick: (String) -> Unit,
    onMouseAbs: (Int, Int, String) -> Unit,
    onScroll: (Float) -> Unit,
    onSendText: (String) -> Unit,
    onSendKeyCombo: (List<String>) -> Unit,
    onMediaAction: (String) -> Unit,
    onPowerAction: (String) -> Unit,
    onRunMacro: (MacroActionEntity) -> Unit,
    onAddMacro: (String, String) -> Unit,
    onDeleteMacro: (MacroActionEntity) -> Unit,
    onStartScreenStream: () -> Unit,
    onStopScreenStream: () -> Unit,
    onToggleScreenPause: () -> Unit,
    onScreenQualityChange: (ScreenQuality) -> Unit,
    onInputModeChange: (RemoteInputMode) -> Unit,
    onToggleDragLock: () -> Unit,
    onSelectMonitor: (Int) -> Unit,
    onToggleStatsHud: () -> Unit,
    onPullClipboard: ((String) -> Unit) -> Unit,
    onPushClipboard: (String) -> Unit,
    onReconnectScreen: () -> Unit,
) {
    val activeHost = hosts.firstOrNull { it.id == session.hostId } ?: hosts.firstOrNull()
    var mode by remember { mutableStateOf(DeckMode.SCREEN) }
    var hostMenuOpen by remember { mutableStateOf(false) }
    var pendingPowerAction by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showAddMacro by remember { mutableStateOf(false) }

    DisposableEffect(mode, activeHost?.id) {
        if (mode == DeckMode.SCREEN && activeHost != null) {
            onStartScreenStream()
        } else {
            onStopScreenStream()
        }
        onDispose {
            onStopScreenStream()
        }
    }

    val view = LocalView.current
    DisposableEffect(keepScreenAwake) {
        val prev = view.keepScreenOn
        if (keepScreenAwake) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }

    val haptic = LocalHapticFeedback.current
    fun tick() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    if (activeHost == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            SurfaceCard(modifier = Modifier.widthIn(max = 420.dp)) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mouse,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                    Text("No Active PC Selected", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Pair or select a workstation on the Hosts tab to unlock trackpad, keyboard, media, and power controls.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenHostsTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("deck_go_hosts_button"),
                    ) {
                        Text("Go to Hosts")
                    }
                }
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Host selector header
            SurfaceCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        TextButton(
                            onClick = { hostMenuOpen = true },
                            modifier = Modifier.testTag("deck_host_selector"),
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = activeHost.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${activeHost.hostAddress}:${activeHost.port}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = hostMenuOpen,
                            onDismissRequest = { hostMenuOpen = false },
                        ) {
                            hosts.forEach { host ->
                                DropdownMenuItem(
                                    text = { Text("${host.name} (${host.hostAddress})") },
                                    onClick = {
                                        hostMenuOpen = false
                                        onSelectHost(host)
                                    },
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (session.isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            ConnectionStatusPill(
                                state = session.connectionState,
                                latencyMs = session.lastLatencyMs,
                            )
                        }
                        IconButton(
                            onClick = { onReconnect(activeHost) },
                            modifier = Modifier.testTag("deck_reconnect_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Verify TLS connection",
                            )
                        }
                    }
                }
            }

            // TLS Mismatch critical alert
            if (session.tlsMismatchDetail != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SignalCoral.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SignalCoral.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = session.tlsMismatchDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = SignalCoral,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            }

            // Mode switcher tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeckMode.entries.forEach { item ->
                    val icon = when (item) {
                        DeckMode.SCREEN -> Icons.Rounded.DesktopWindows
                        DeckMode.TRACKPAD -> Icons.Rounded.Mouse
                        DeckMode.MEDIA -> Icons.Rounded.MusicNote
                        DeckMode.KEYS -> Icons.Rounded.Keyboard
                        DeckMode.MACROS -> Icons.Rounded.Bolt
                    }
                    FilterChip(
                        selected = mode == item,
                        onClick = {
                            tick()
                            mode = item
                        },
                        label = { Text(item.label, maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.testTag("deck_mode_${item.name.lowercase()}"),
                    )
                }
            }

            // Mode content area
            Box(modifier = Modifier.weight(1f)) {
                when (mode) {
                    DeckMode.SCREEN -> RemoteDesktopPanel(
                        hostName = activeHost.name,
                        canWake = activeHost.macAddress.isNotBlank(),
                        state = screenState,
                        onTapDesktop = { x, y, click ->
                            tick()
                            onMouseAbs(x, y, click)
                        },
                        onMouseMoveRelative = onMouseMove,
                        onMouseClick = { btn ->
                            tick()
                            onMouseClick(btn)
                        },
                        onToggleDragLock = {
                            tick()
                            onToggleDragLock()
                        },
                        onSendText = { txt ->
                            tick()
                            onSendText(txt)
                        },
                        onSendKeyCombo = { keys ->
                            tick()
                            onSendKeyCombo(keys)
                        },
                        onPowerAction = { action ->
                            tick()
                            onPowerAction(action)
                        },
                        onTogglePause = {
                            tick()
                            onToggleScreenPause()
                        },
                        onQualityChange = { quality ->
                            tick()
                            onScreenQualityChange(quality)
                        },
                        onInputModeChange = { nextMode ->
                            tick()
                            onInputModeChange(nextMode)
                        },
                        onSelectMonitor = { idx ->
                            tick()
                            onSelectMonitor(idx)
                        },
                        onToggleStatsHud = onToggleStatsHud,
                        onPullClipboard = onPullClipboard,
                        onPushClipboard = onPushClipboard,
                        onReconnect = {
                            tick()
                            onReconnectScreen()
                        },
                        onWake = {
                            tick()
                            onWakeHost(activeHost)
                        },
                    )

                    DeckMode.TRACKPAD -> TrackpadPanel(
                        onMove = onMouseMove,
                        onClick = { btn ->
                            tick()
                            onMouseClick(btn)
                        },
                        onScroll = onScroll,
                    )

                    DeckMode.MEDIA -> MediaPanel(
                        onMedia = { action ->
                            tick()
                            onMediaAction(action)
                        },
                    )

                    DeckMode.KEYS -> KeyboardPanel(
                        onSendText = { txt ->
                            tick()
                            onSendText(txt)
                        },
                        onSendKeyCombo = { keys ->
                            tick()
                            onSendKeyCombo(keys)
                        },
                    )

                    DeckMode.MACROS -> MacrosAndPowerPanel(
                        macros = macros,
                        canWake = activeHost.macAddress.isNotBlank(),
                        onWake = {
                            tick()
                            onWakeHost(activeHost)
                        },
                        onRunMacro = { macro ->
                            tick()
                            onRunMacro(macro)
                        },
                        onAddMacro = { showAddMacro = true },
                        onDeleteMacro = onDeleteMacro,
                        onRequestPower = { action, label ->
                            if (action == "lock") {
                                tick()
                                onPowerAction("lock")
                            } else {
                                pendingPowerAction = action to label
                            }
                        },
                    )
                }
            }

            // Real transport telemetry footer
            session.lastFeedback?.let { feedback ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (session.lastFeedbackIsError) {
                        SignalCoral.copy(alpha = 0.1f)
                    } else {
                        SignalEmerald.copy(alpha = 0.08f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (session.lastFeedbackIsError) SignalCoral.copy(alpha = 0.3f)
                        else SignalEmerald.copy(alpha = 0.25f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = feedback,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (session.lastFeedbackIsError) SignalCoral else SignalEmerald,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (session.lastFeedbackIsError && activeHost.macAddress.isNotBlank()) {
                            TextButton(onClick = { onWakeHost(activeHost) }) {
                                Text("Wake PC")
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPowerAction?.let { (action, label) ->
        AlertDialog(
            onDismissRequest = { pendingPowerAction = null },
            title = { Text("Confirm $label") },
            text = {
                Text("Send encrypted TLS '$action' command to ${activeHost.name}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        tick()
                        onPowerAction(action)
                        pendingPowerAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalCoral),
                    modifier = Modifier.testTag("confirm_power_button"),
                ) {
                    Text(label)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerAction = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAddMacro) {
        AddMacroDialog(
            onDismiss = { showAddMacro = false },
            onSave = { label, combo ->
                onAddMacro(label, combo)
                showAddMacro = false
            },
        )
    }
}

@Composable
private fun TrackpadPanel(
    onMove: (Float, Float) -> Unit,
    onClick: (String) -> Unit,
    onScroll: (Float) -> Unit,
) {
    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var lastDispatchMs by remember { mutableLongStateOf(0L) }
    var accumDx by remember { mutableFloatStateOf(0f) }
    var accumDy by remember { mutableFloatStateOf(0f) }
    var accumScroll by remember { mutableFloatStateOf(0f) }

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val accentColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Precision Trackpad Canvas
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("trackpad_surface"),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        touchPoint = it
                                        onClick("left")
                                    },
                                    onDoubleTap = {
                                        touchPoint = it
                                        onClick("double")
                                    },
                                    onLongPress = {
                                        touchPoint = it
                                        onClick("right")
                                    },
                                )
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        touchPoint = start
                                        accumDx = 0f
                                        accumDy = 0f
                                    },
                                    onDragEnd = {
                                        if (abs(accumDx) >= 1f || abs(accumDy) >= 1f) {
                                            onMove(accumDx, accumDy)
                                        }
                                        accumDx = 0f
                                        accumDy = 0f
                                        touchPoint = null
                                    },
                                    onDragCancel = {
                                        touchPoint = null
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        touchPoint = change.position
                                        accumDx += dragAmount.x
                                        accumDy += dragAmount.y
                                        val now = System.currentTimeMillis()
                                        if (now - lastDispatchMs >= 45L &&
                                            (abs(accumDx) >= 2f || abs(accumDy) >= 2f)
                                        ) {
                                            onMove(accumDx, accumDy)
                                            accumDx = 0f
                                            accumDy = 0f
                                            lastDispatchMs = now
                                        }
                                    },
                                )
                            }
                    ) {
                        val step = 32.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            var y = step
                            while (y < size.height) {
                                drawCircle(
                                    color = gridColor,
                                    radius = 1.6.dp.toPx(),
                                    center = Offset(x, y),
                                )
                                y += step
                            }
                            x += step
                        }

                        touchPoint?.let { pt ->
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.28f),
                                        accentColor.copy(alpha = 0f),
                                    ),
                                    center = pt,
                                    radius = 56.dp.toPx(),
                                ),
                                radius = 56.dp.toPx(),
                                center = pt,
                            )
                            drawCircle(
                                color = accentColor,
                                radius = 5.dp.toPx(),
                                center = pt,
                            )
                        }
                    }

                    Text(
                        text = "Tap = Left  ·  Hold = Right  ·  Drag = Move",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp),
                    )
                }
            }

            // Vertical Scroll Strip
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .width(54.dp)
                    .fillMaxHeight()
                    .testTag("trackpad_scroll_strip"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { accumScroll = 0f },
                                onDrag = { change, drag ->
                                    change.consume()
                                    accumScroll += drag.y
                                    if (abs(accumScroll) >= 14f) {
                                        onScroll(accumScroll / 4f)
                                        accumScroll = 0f
                                    }
                                },
                            )
                        },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Scroll up",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "SCR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Scroll down",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Physical Mouse Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = { onClick("left") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
                    .testTag("mouse_left_button"),
            ) {
                Text("Left Click", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = { onClick("middle") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(0.75f)
                    .fillMaxHeight()
                    .testTag("mouse_middle_button"),
            ) {
                Text("Mid")
            }
            FilledTonalButton(
                onClick = { onClick("right") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
                    .testTag("mouse_right_button"),
            ) {
                Text("Right Click", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MediaPanel(onMedia: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Text(
                        text = "Media Playback",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = { onMedia("prev") },
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("media_prev_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastRewind,
                                contentDescription = "Previous track",
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        FilledIconButton(
                            onClick = { onMedia("play_pause") },
                            modifier = Modifier
                                .size(84.dp)
                                .testTag("media_play_pause_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play or pause",
                                modifier = Modifier.size(40.dp),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { onMedia("next") },
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("media_next_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastForward,
                                contentDescription = "Next track",
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
            }
        }

        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "System Volume",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onMedia("mute") },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("media_mute_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mute")
                        }
                        FilledTonalButton(
                            onClick = { onMedia("vol_down") },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("media_vol_down_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Volume down")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Vol -")
                        }
                        Button(
                            onClick = { onMedia("vol_up") },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("media_vol_up_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume up")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Vol +")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardPanel(
    onSendText: (String) -> Unit,
    onSendKeyCombo: (List<String>) -> Unit,
) {
    var draftText by remember { mutableStateOf("") }
    var stickyCtrl by remember { mutableStateOf(false) }
    var stickyAlt by remember { mutableStateOf(false) }
    var stickyShift by remember { mutableStateOf(false) }

    fun sendKey(key: String) {
        val combo = buildList {
            if (stickyCtrl) add("ctrl")
            if (stickyAlt) add("alt")
            if (stickyShift) add("shift")
            add(key)
        }
        onSendKeyCombo(combo)
        stickyCtrl = false
        stickyAlt = false
        stickyShift = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Type to PC", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = { Text("Enter text to send over TLS…") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("keyboard_text_input"),
                        )
                        FilledIconButton(
                            onClick = {
                                if (draftText.isNotEmpty()) {
                                    onSendText(draftText)
                                    draftText = ""
                                }
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("keyboard_send_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send text")
                        }
                    }
                }
            }
        }

        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Modifiers & Special Keys", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = stickyCtrl,
                            onClick = { stickyCtrl = !stickyCtrl },
                            label = { Text("Ctrl") },
                        )
                        FilterChip(
                            selected = stickyAlt,
                            onClick = { stickyAlt = !stickyAlt },
                            label = { Text("Alt") },
                        )
                        FilterChip(
                            selected = stickyShift,
                            onClick = { stickyShift = !stickyShift },
                            label = { Text("Shift") },
                        )
                        OutlinedButton(onClick = { sendKey("esc") }) { Text("Esc") }
                        OutlinedButton(onClick = { sendKey("tab") }) { Text("Tab") }
                        OutlinedButton(onClick = { sendKey("win") }) { Text("Win/Cmd") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { sendKey("backspace") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Back")
                        }
                        FilledTonalButton(
                            onClick = { sendKey("space") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text("Space")
                        }
                        Button(
                            onClick = { sendKey("enter") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, contentDescription = "Enter")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enter")
                        }
                    }
                }
            }
        }

        // D-Pad
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Navigation Pad", style = MaterialTheme.typography.titleSmall)
                    FilledTonalIconButton(
                        onClick = { sendKey("up") },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up arrow")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalIconButton(
                            onClick = { sendKey("left") },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Left arrow")
                        }
                        FilledIconButton(
                            onClick = { sendKey("enter") },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Text("OK", fontWeight = FontWeight.Bold)
                        }
                        FilledTonalIconButton(
                            onClick = { sendKey("right") },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Right arrow")
                        }
                    }
                    FilledTonalIconButton(
                        onClick = { sendKey("down") },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down arrow")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacrosAndPowerPanel(
    macros: List<MacroActionEntity>,
    canWake: Boolean,
    onWake: () -> Unit,
    onRunMacro: (MacroActionEntity) -> Unit,
    onAddMacro: () -> Unit,
    onDeleteMacro: (MacroActionEntity) -> Unit,
    onRequestPower: (String, String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Quick Shortcuts", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            onClick = onAddMacro,
                            modifier = Modifier.testTag("add_macro_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        macros.forEach { macro ->
                            val icon = when (macro.iconKey) {
                                "copy" -> Icons.Rounded.ContentCopy
                                "paste" -> Icons.Rounded.ContentPaste
                                "screenshot" -> Icons.Rounded.Screenshot
                                "terminal" -> Icons.Rounded.Terminal
                                "folder" -> Icons.Rounded.Folder
                                else -> Icons.Rounded.DesktopWindows
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                onClick = { onRunMacro(macro) },
                                modifier = Modifier.testTag("macro_chip_${macro.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(macro.label, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            macro.payloadValue.replace(",", "+").uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteMacro(macro) },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Delete ${macro.label}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Power controls card
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Power Controls", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onRequestPower("lock", "Lock PC") },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("power_lock_button"),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lock")
                        }
                        FilledTonalButton(
                            onClick = { onRequestPower("sleep", "Sleep PC") },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("power_sleep_button"),
                        ) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sleep")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onRequestPower("restart", "Restart PC") },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("power_restart_button"),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restart")
                        }
                        OutlinedButton(
                            onClick = { onRequestPower("shutdown", "Shut Down PC") },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalCoral),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("power_shutdown_button"),
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shut Down")
                        }
                    }

                    if (canWake) {
                        Button(
                            onClick = onWake,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalAmber,
                                contentColor = MaterialTheme.colorScheme.background,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("power_wol_button"),
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send Wake-on-LAN Magic Packet", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMacroDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var combo by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Shortcut Macro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    placeholder = { Text("Mute Mic / DevTools") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = combo,
                    onValueChange = { combo = it },
                    label = { Text("Keys (comma-separated)") },
                    placeholder = { Text("ctrl,shift,i") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, combo) },
                enabled = label.isNotBlank() && combo.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
