package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.RemoteInputMode
import com.example.ui.ScreenQuality
import com.example.ui.ScreenStreamState
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun RemoteDesktopPanel(
    hostName: String,
    canWake: Boolean,
    state: ScreenStreamState,
    onTapDesktop: (x: Int, y: Int, click: String) -> Unit,
    onMouseMoveRelative: (Float, Float) -> Unit,
    onMouseClick: (String) -> Unit,
    onToggleDragLock: () -> Unit,
    onSendText: (String) -> Unit,
    onSendKeyCombo: (List<String>) -> Unit,
    onPowerAction: (String) -> Unit,
    onTogglePause: () -> Unit,
    onQualityChange: (ScreenQuality) -> Unit,
    onInputModeChange: (RemoteInputMode) -> Unit,
    onSelectMonitor: (Int) -> Unit,
    onToggleStatsHud: () -> Unit,
    onPullClipboard: ((String) -> Unit) -> Unit,
    onPushClipboard: (String) -> Unit,
    onReconnect: () -> Unit,
    onWake: () -> Unit,
) {
    var isFullscreen by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }
    var showSessionSheet by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Live remote desktop viewer canvas
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("remote_desktop_surface"),
        ) {
            RemoteDesktopCanvas(
                hostName = hostName,
                canWake = canWake,
                state = state,
                isFullscreen = false,
                onToggleFullscreen = { isFullscreen = true },
                onOpenSettings = { showSessionSheet = true },
                onToggleKeyboard = { showKeyboard = !showKeyboard },
                onTogglePause = onTogglePause,
                onToggleStatsHud = onToggleStatsHud,
                onReconnect = onReconnect,
                onWake = onWake,
                onTapDesktop = onTapDesktop,
                onMouseMoveRelative = onMouseMoveRelative,
                onMouseClick = onMouseClick,
            )
        }

        // Pro quick action strip (Touch/Cursor, Drag Lock, Monitors, Keyboard, Controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = state.inputMode == RemoteInputMode.CURSOR,
                onClick = {
                    val next = if (state.inputMode == RemoteInputMode.TOUCH) {
                        RemoteInputMode.CURSOR
                    } else {
                        RemoteInputMode.TOUCH
                    }
                    onInputModeChange(next)
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (state.inputMode == RemoteInputMode.CURSOR) Icons.Rounded.Mouse else Icons.Rounded.TouchApp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(state.inputMode.label, maxLines = 1) },
                modifier = Modifier.testTag("screen_mode_toggle"),
            )

            FilterChip(
                selected = state.isDragLocked,
                onClick = onToggleDragLock,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.PanTool,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(if (state.isDragLocked) "Dragging" else "Drag", maxLines = 1) },
                modifier = Modifier.testTag("screen_drag_lock"),
            )

            FilterChip(
                selected = showKeyboard,
                onClick = { showKeyboard = !showKeyboard },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text("Keys", maxLines = 1) },
                modifier = Modifier.testTag("screen_toggle_keyboard"),
            )

            if (state.monitors.size > 1) {
                state.monitors.forEach { mon ->
                    FilterChip(
                        selected = state.selectedMonitorIndex == mon.index,
                        onClick = { onSelectMonitor(mon.index) },
                        label = { Text("M${mon.index + 1}", maxLines = 1) },
                        modifier = Modifier.testTag("screen_monitor_${mon.index}"),
                    )
                }
            }

            FilterChip(
                selected = showSessionSheet,
                onClick = { showSessionSheet = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(state.quality.label, maxLines = 1) },
                modifier = Modifier.testTag("screen_session_settings"),
            )
        }

        AnimatedVisibility(visible = showKeyboard) {
            RemoteKeyboardDock(
                hostName = hostName,
                onSendText = onSendText,
                onSendKeyCombo = onSendKeyCombo,
                onClose = { showKeyboard = false },
            )
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                RemoteDesktopCanvas(
                    hostName = hostName,
                    canWake = canWake,
                    state = state,
                    isFullscreen = true,
                    onToggleFullscreen = { isFullscreen = false },
                    onOpenSettings = { showSessionSheet = true },
                    onToggleKeyboard = { showKeyboard = !showKeyboard },
                    onTogglePause = onTogglePause,
                    onToggleStatsHud = onToggleStatsHud,
                    onReconnect = onReconnect,
                    onWake = onWake,
                    onTapDesktop = onTapDesktop,
                    onMouseMoveRelative = onMouseMoveRelative,
                    onMouseClick = onMouseClick,
                )

                AnimatedVisibility(
                    visible = showKeyboard,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp),
                ) {
                    RemoteKeyboardDock(
                        hostName = hostName,
                        onSendText = onSendText,
                        onSendKeyCombo = onSendKeyCombo,
                        onClose = { showKeyboard = false },
                    )
                }
            }
        }
    }

    if (showSessionSheet) {
        RemoteSettingsSheet(
            hostName = hostName,
            state = state,
            onDismiss = { showSessionSheet = false },
            onQualityChange = onQualityChange,
            onInputModeChange = onInputModeChange,
            onSelectMonitor = onSelectMonitor,
            onToggleStatsHud = onToggleStatsHud,
            onPullClipboard = {
                onPullClipboard { text ->
                    clipboardManager.setText(AnnotatedString(text))
                }
            },
            onPushClipboard = {
                val clip = clipboardManager.getText()?.text.orEmpty()
                onPushClipboard(clip)
            },
            onPowerAction = onPowerAction,
            onSendKeyCombo = onSendKeyCombo,
        )
    }
}

@Composable
private fun RemoteDesktopCanvas(
    hostName: String,
    canWake: Boolean,
    state: ScreenStreamState,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleStatsHud: () -> Unit,
    onReconnect: () -> Unit,
    onWake: () -> Unit,
    onTapDesktop: (x: Int, y: Int, click: String) -> Unit,
    onMouseMoveRelative: (Float, Float) -> Unit,
    onMouseClick: (String) -> Unit,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var tapMarker by remember { mutableStateOf<Offset?>(null) }
    var lastMoveMs by remember { mutableLongStateOf(0L) }
    var accumDx by remember { mutableFloatStateOf(0f) }
    var accumDy by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(tapMarker) {
        if (tapMarker != null) {
            delay(420L)
            tapMarker = null
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestOnTap by rememberUpdatedState(onTapDesktop)
    val latestOnMove by rememberUpdatedState(onMouseMoveRelative)
    val latestOnClick by rememberUpdatedState(onMouseClick)
    val accentColor = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else MaterialTheme.colorScheme.background)
            .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 20.dp)),
    ) {
        val cw = constraints.maxWidth.toFloat()
        val ch = constraints.maxHeight.toFloat()
        val bitmap = state.bitmap

        if (bitmap != null && cw > 0f && ch > 0f) {
            val bw = bitmap.width.toFloat().coerceAtLeast(1f)
            val bh = bitmap.height.toFloat().coerceAtLeast(1f)
            val fitScale = min(cw / bw, ch / bh)
            val rw = bw * fitScale
            val rh = bh * fitScale
            val ox = (cw - rw) / 2f
            val oy = (ch - rh) / 2f
            val cx = cw / 2f
            val cy = ch / 2f

            fun mapToVirtualDesktop(localOffset: Offset): Pair<Int, Int>? {
                val s = latestState
                if (s.screenWidth <= 0 || s.screenHeight <= 0) return null
                val z = latestZoom
                val p = latestPan
                val ux = (localOffset.x - p.x - cx) / z + cx
                val uy = (localOffset.y - p.y - cy) / z + cy
                val nx = (ux - ox) / rw
                val ny = (uy - oy) / rh
                if (nx < 0f || nx > 1f || ny < 0f || ny > 1f) return null
                val localX = (nx * s.screenWidth).roundToInt().coerceIn(0, s.screenWidth - 1)
                val localY = (ny * s.screenHeight).roundToInt().coerceIn(0, s.screenHeight - 1)
                return (s.monitorX + localX) to (s.monitorY + localY)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cw, ch, rw, rh, state.inputMode) {
                        if (state.inputMode == RemoteInputMode.TOUCH) {
                            detectTransformGestures { _, panChange, zoomChange, _ ->
                                val newZoom = (latestZoom * zoomChange).coerceIn(1f, 4f)
                                zoom = newZoom
                                if (newZoom <= 1.02f) {
                                    pan = Offset.Zero
                                } else {
                                    val maxX = (cw * (newZoom - 1f)) / 2f
                                    val maxY = (ch * (newZoom - 1f)) / 2f
                                    pan = Offset(
                                        x = (latestPan.x + panChange.x).coerceIn(-maxX, maxX),
                                        y = (latestPan.y + panChange.y).coerceIn(-maxY, maxY),
                                    )
                                }
                            }
                        } else {
                            // Parsec Trackpad Cursor mode: drag moves remote cursor relatively
                            detectDragGestures(
                                onDragStart = {
                                    accumDx = 0f
                                    accumDy = 0f
                                },
                                onDragEnd = {
                                    if (abs(accumDx) >= 1f || abs(accumDy) >= 1f) {
                                        latestOnMove(accumDx, accumDy)
                                    }
                                    accumDx = 0f
                                    accumDy = 0f
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    accumDx += drag.x
                                    accumDy += drag.y
                                    val now = System.currentTimeMillis()
                                    if (now - lastMoveMs >= 40L && (abs(accumDx) >= 2f || abs(accumDy) >= 2f)) {
                                        latestOnMove(accumDx, accumDy)
                                        accumDx = 0f
                                        accumDy = 0f
                                        lastMoveMs = now
                                    }
                                },
                            )
                        }
                    }
                    .pointerInput(cw, ch, rw, rh, state.inputMode) {
                        detectTapGestures(
                            onTap = { pos ->
                                if (state.inputMode == RemoteInputMode.CURSOR) {
                                    latestOnClick("left")
                                } else {
                                    mapToVirtualDesktop(pos)?.let { (vx, vy) ->
                                        tapMarker = pos
                                        latestOnTap(vx, vy, "left")
                                    }
                                }
                            },
                            onDoubleTap = { pos ->
                                if (state.inputMode == RemoteInputMode.CURSOR) {
                                    latestOnClick("double")
                                } else {
                                    mapToVirtualDesktop(pos)?.let { (vx, vy) ->
                                        tapMarker = pos
                                        latestOnTap(vx, vy, "double")
                                    }
                                }
                            },
                            onLongPress = { pos ->
                                if (state.inputMode == RemoteInputMode.CURSOR) {
                                    latestOnClick("right")
                                } else {
                                    mapToVirtualDesktop(pos)?.let { (vx, vy) ->
                                        tapMarker = pos
                                        latestOnTap(vx, vy, "right")
                                    }
                                }
                            },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        },
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Live screen of $hostName",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Multi-monitor accurate remote cursor dot
                    if (state.screenWidth > 0 && state.screenHeight > 0) {
                        val relX = state.cursorX - state.monitorX
                        val relY = state.cursorY - state.monitorY
                        if (relX in 0..state.screenWidth && relY in 0..state.screenHeight) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val mx = ox + (relX.toFloat() / state.screenWidth.toFloat()) * rw
                                val my = oy + (relY.toFloat() / state.screenHeight.toFloat()) * rh
                                val haloR = if (state.inputMode == RemoteInputMode.CURSOR) 10.dp.toPx() else 6.dp.toPx()
                                if (state.inputMode == RemoteInputMode.CURSOR || state.isDragLocked) {
                                    drawCircle(
                                        color = (if (state.isDragLocked) SignalAmber else accentColor).copy(alpha = 0.28f),
                                        radius = haloR / zoom.coerceAtLeast(1f),
                                        center = Offset(mx, my),
                                    )
                                }
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.7f),
                                    radius = 5.5.dp.toPx() / zoom.coerceAtLeast(1f),
                                    center = Offset(mx, my),
                                )
                                drawCircle(
                                    color = if (state.isDragLocked) SignalAmber else accentColor,
                                    radius = 3.8.dp.toPx() / zoom.coerceAtLeast(1f),
                                    center = Offset(mx, my),
                                )
                            }
                        }
                    }
                }

                // Local tap ripple feedback
                tapMarker?.let { marker ->
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.9f),
                            radius = 18.dp.toPx(),
                            center = marker,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawCircle(
                            color = accentColor.copy(alpha = 0.22f),
                            radius = 18.dp.toPx(),
                            center = marker,
                        )
                    }
                }
            }
        } else {
            // Connecting / offline / outdated-agent state
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when {
                        state.isTlsMismatch -> {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = SignalCoral, modifier = Modifier.size(40.dp))
                            Text("TLS Fingerprint Mismatch", style = MaterialTheme.typography.titleMedium, color = SignalCoral)
                            Text(state.errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }

                        state.isAgentOutdated -> {
                            Icon(Icons.Rounded.DesktopWindows, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(40.dp))
                            Text("Update PC Agent", style = MaterialTheme.typography.titleMedium)
                            Text(state.errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Button(onClick = onReconnect, modifier = Modifier.height(48.dp).testTag("screen_retry_button")) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Check Again")
                            }
                        }

                        state.errorMessage != null -> {
                            Icon(Icons.Rounded.DesktopWindows, contentDescription = null, tint = SignalCoral, modifier = Modifier.size(40.dp))
                            Text("Unable to view $hostName", style = MaterialTheme.typography.titleMedium)
                            Text(state.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onReconnect, modifier = Modifier.height(48.dp).testTag("screen_reconnect_button")) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reconnect")
                                }
                                if (canWake) {
                                    OutlinedButton(onClick = onWake, modifier = Modifier.height(48.dp).testTag("screen_wake_button")) {
                                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Wake PC")
                                    }
                                }
                            }
                        }

                        else -> {
                            CircularProgressIndicator(strokeWidth = 3.dp)
                            Text("Connecting to $hostName…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Adaptive TLS Stream · Port 8443", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                        }
                    }
                }
            }
        }

        // Top-left Parsec-style Performance Telemetry HUD (tap to collapse/expand)
        if (bitmap != null) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clickable { onToggleStatsHud() }
                    .testTag("screen_telemetry_hud"),
            ) {
                val statusColor = when {
                    state.isPaused -> SignalAmber
                    state.errorMessage != null -> SignalCoral
                    state.lastLatencyMs > 180 -> SignalAmber
                    else -> SignalEmerald
                }
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.size(7.dp).background(statusColor, CircleShape))
                    val label = when {
                        state.isPaused -> "PAUSED"
                        state.errorMessage != null -> "RECONNECTING"
                        state.showStatsHud ->
                            "${state.fps.roundToInt()} FPS · ${state.lastLatencyMs}ms · ${state.bandwidthKbps} kbps · Q${state.activeJpegQuality}"
                        else -> "${state.fps.roundToInt()} FPS"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // Top-right floating controls
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isFullscreen) {
                IconButton(
                    onClick = onToggleKeyboard,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                    modifier = Modifier.testTag("screen_fs_keyboard_button"),
                ) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = "Toggle keyboard")
                }
                IconButton(
                    onClick = onOpenSettings,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                    modifier = Modifier.testTag("screen_fs_settings_button"),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Session settings")
                }
            }
            if (zoom > 1.05f) {
                IconButton(
                    onClick = { zoom = 1f; pan = Offset.Zero },
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                    modifier = Modifier.testTag("screen_reset_zoom_button"),
                ) {
                    Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Reset zoom")
                }
            }
            IconButton(
                onClick = onTogglePause,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                modifier = Modifier.testTag("screen_pause_button"),
            ) {
                Icon(
                    imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (state.isPaused) "Resume stream" else "Pause stream",
                )
            }
            IconButton(
                onClick = onToggleFullscreen,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
                modifier = Modifier.testTag("screen_fullscreen_button"),
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Open fullscreen",
                )
            }
        }

        // Subtle contextual hint at bottom
        if (bitmap != null && state.errorMessage == null && !isFullscreen) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
            ) {
                val hint = if (state.inputMode == RemoteInputMode.CURSOR) {
                    "Drag = Move cursor · Tap = Click · Hold = Right-click"
                } else {
                    "Tap = Click · Hold = Right-click · Pinch = Zoom"
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        // Inline reconnect banner keeping last frame visible
        if (bitmap != null && state.errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SignalCoral.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(state.errorMessage, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.weight(1f, fill = false))
                    TextButton(onClick = onReconnect) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
