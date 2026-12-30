package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.ScreenQuality
import com.example.ui.ScreenStreamState
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun RemoteDesktopPanel(
    hostName: String,
    canWake: Boolean,
    state: ScreenStreamState,
    onTapDesktop: (x: Int, y: Int, click: String) -> Unit,
    onSendText: (String) -> Unit,
    onSendKeyCombo: (List<String>) -> Unit,
    onTogglePause: () -> Unit,
    onQualityChange: (ScreenQuality) -> Unit,
    onReconnect: () -> Unit,
    onWake: () -> Unit,
) {
    var isFullscreen by remember { mutableStateOf(false) }
    var showQuickKeyboard by remember { mutableStateOf(false) }
    var quickText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Live viewer canvas (inline)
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
                onTogglePause = onTogglePause,
                onReconnect = onReconnect,
                onWake = onWake,
                onTapDesktop = onTapDesktop,
            )
        }

        // Quality selector & quick remote keyboard toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScreenQuality.entries.forEach { preset ->
                FilterChip(
                    selected = state.quality == preset,
                    onClick = { onQualityChange(preset) },
                    label = { Text(preset.label, maxLines = 1) },
                    modifier = Modifier.testTag("screen_quality_${preset.name.lowercase()}"),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            FilterChip(
                selected = showQuickKeyboard,
                onClick = { showQuickKeyboard = !showQuickKeyboard },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text("Type", maxLines = 1) },
                modifier = Modifier.testTag("screen_toggle_keyboard"),
            )
            OutlinedButton(
                onClick = { onSendKeyCombo(listOf("esc")) },
                modifier = Modifier.height(48.dp).testTag("screen_key_esc"),
            ) {
                Text("Esc")
            }
            OutlinedButton(
                onClick = { onSendKeyCombo(listOf("win")) },
                modifier = Modifier.height(48.dp).testTag("screen_key_win"),
            ) {
                Text("Win")
            }
            OutlinedButton(
                onClick = { onSendKeyCombo(listOf("enter")) },
                modifier = Modifier.height(48.dp).testTag("screen_key_enter"),
            ) {
                Text("Enter")
            }
        }

        AnimatedVisibility(visible = showQuickKeyboard) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = quickText,
                    onValueChange = { quickText = it },
                    placeholder = { Text("Type directly to $hostName…") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("screen_quick_text_input"),
                )
                FilledIconButton(
                    onClick = {
                        if (quickText.isNotEmpty()) {
                            onSendText(quickText)
                            quickText = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("screen_quick_text_send"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send text to PC",
                    )
                }
            }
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
                    onTogglePause = onTogglePause,
                    onReconnect = onReconnect,
                    onWake = onWake,
                    onTapDesktop = onTapDesktop,
                )
            }
        }
    }
}

@Composable
private fun RemoteDesktopCanvas(
    hostName: String,
    canWake: Boolean,
    state: ScreenStreamState,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onTogglePause: () -> Unit,
    onReconnect: () -> Unit,
    onWake: () -> Unit,
    onTapDesktop: (x: Int, y: Int, click: String) -> Unit,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var tapMarker by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(tapMarker) {
        if (tapMarker != null) {
            delay(450L)
            tapMarker = null
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestOnTap by rememberUpdatedState(onTapDesktop)
    val accentColor = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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

            fun mapToDesktop(localOffset: Offset): Pair<Int, Int>? {
                val s = latestState
                if (s.screenWidth <= 0 || s.screenHeight <= 0) return null
                val z = latestZoom
                val p = latestPan
                val ux = (localOffset.x - p.x - cx) / z + cx
                val uy = (localOffset.y - p.y - cy) / z + cy
                val nx = (ux - ox) / rw
                val ny = (uy - oy) / rh
                if (nx < 0f || nx > 1f || ny < 0f || ny > 1f) return null
                val dx = (nx * s.screenWidth).roundToInt().coerceIn(0, s.screenWidth - 1)
                val dy = (ny * s.screenHeight).roundToInt().coerceIn(0, s.screenHeight - 1)
                return dx to dy
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cw, ch, rw, rh) {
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
                    }
                    .pointerInput(cw, ch, rw, rh) {
                        detectTapGestures(
                            onTap = { pos ->
                                mapToDesktop(pos)?.let { (dx, dy) ->
                                    tapMarker = pos
                                    latestOnTap(dx, dy, "left")
                                }
                            },
                            onDoubleTap = { pos ->
                                mapToDesktop(pos)?.let { (dx, dy) ->
                                    tapMarker = pos
                                    latestOnTap(dx, dy, "double")
                                }
                            },
                            onLongPress = { pos ->
                                mapToDesktop(pos)?.let { (dx, dy) ->
                                    tapMarker = pos
                                    latestOnTap(dx, dy, "right")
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

                    // Remote cursor indicator
                    if (state.cursorX >= 0 && state.cursorY >= 0 &&
                        state.screenWidth > 0 && state.screenHeight > 0
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val mx = ox + (state.cursorX.toFloat() / state.screenWidth.toFloat()) * rw
                            val my = oy + (state.cursorY.toFloat() / state.screenHeight.toFloat()) * rh
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.65f),
                                radius = 6.dp.toPx() / zoom.coerceAtLeast(1f),
                                center = Offset(mx, my),
                            )
                            drawCircle(
                                color = accentColor,
                                radius = 4.dp.toPx() / zoom.coerceAtLeast(1f),
                                center = Offset(mx, my),
                            )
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
                            color = accentColor.copy(alpha = 0.25f),
                            radius = 18.dp.toPx(),
                            center = marker,
                        )
                    }
                }
            }
        } else {
            // Connecting / offline / outdated-agent overlay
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
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = SignalCoral,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "TLS Fingerprint Mismatch",
                                style = MaterialTheme.typography.titleMedium,
                                color = SignalCoral,
                            )
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }

                        state.isAgentOutdated -> {
                            Icon(
                                imageVector = Icons.Rounded.DesktopWindows,
                                contentDescription = null,
                                tint = SignalAmber,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "Update PC Agent",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = onReconnect,
                                modifier = Modifier.height(48.dp).testTag("screen_retry_button"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Check Again")
                            }
                        }

                        state.errorMessage != null -> {
                            Icon(
                                imageVector = Icons.Rounded.DesktopWindows,
                                contentDescription = null,
                                tint = SignalCoral,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "Unable to view $hostName",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onReconnect,
                                    modifier = Modifier.height(48.dp).testTag("screen_reconnect_button"),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reconnect")
                                }
                                if (canWake) {
                                    OutlinedButton(
                                        onClick = onWake,
                                        modifier = Modifier.height(48.dp).testTag("screen_wake_button"),
                                    ) {
                                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Wake PC")
                                    }
                                }
                            }
                        }

                        else -> {
                            CircularProgressIndicator(strokeWidth = 3.dp)
                            Text(
                                text = "Connecting to $hostName screen…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Encrypted TLS · Port 8443",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
        }

        // Top-left live telemetry HUD
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (bitmap != null) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    val statusColor = when {
                        state.isPaused -> SignalAmber
                        state.errorMessage != null -> SignalCoral
                        else -> SignalEmerald
                    }
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(statusColor, CircleShape),
                        )
                        val label = when {
                            state.isPaused -> "PAUSED"
                            state.errorMessage != null -> "RECONNECTING"
                            else -> "${state.fps.roundToInt()} FPS · ${state.lastFrameKb}KB · ${state.lastLatencyMs}ms"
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
        }

        // Top-right viewer controls
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (zoom > 1.05f) {
                IconButton(
                    onClick = {
                        zoom = 1f
                        pan = Offset.Zero
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("screen_reset_zoom_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = "Reset zoom",
                    )
                }
            }
            IconButton(
                onClick = onTogglePause,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("screen_pause_button"),
            ) {
                Icon(
                    imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (state.isPaused) "Resume screen stream" else "Pause screen stream",
                )
            }
            IconButton(
                onClick = onToggleFullscreen,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("screen_fullscreen_button"),
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Open fullscreen",
                )
            }
        }

        // Subtle gesture hint at bottom when live and not errored
        if (bitmap != null && state.errorMessage == null && !isFullscreen) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
            ) {
                Text(
                    text = "Tap = Click · Hold = Right-click · Pinch = Zoom",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        // Error banner while keeping last frame visible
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
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TextButton(onClick = onReconnect) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
