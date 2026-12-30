package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.GroundedSource
import com.example.network.CompanionHostScript
import com.example.security.InputValidators
import com.example.ui.NetGuideMessage
import com.example.ui.NetGuideState
import com.example.ui.components.SurfaceCard
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalEmerald

enum class GuideSubTab(val label: String) {
    NET_GUIDE("NetGuide"),
    WINDOWS_MSI("Windows MSI"),
    HOST_SCRIPT("Python"),
}

private val QUICK_PROMPTS = listOf(
    "Enable Wake-on-LAN in Windows 11 BIOS & NIC",
    "Windows Firewall rule for TCP port 8443",
    "Ubuntu ufw rule for LAN-only port 8443",
    "Set up static DHCP lease on home router",
    "Install pyautogui & cryptography on Python 3",
)

@Composable
fun GuideScreen(
    initialSubTab: GuideSubTab,
    netGuideState: NetGuideState,
    history: List<NetGuideMessage>,
    onAskNetGuide: (String) -> Unit,
    onNotify: (String) -> Unit,
) {
    var activeTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = activeTab == GuideSubTab.NET_GUIDE,
                    onClick = { activeTab = GuideSubTab.NET_GUIDE },
                    leadingIcon = {
                        Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(GuideSubTab.NET_GUIDE.label, maxLines = 1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("guide_tab_search"),
                )
                FilterChip(
                    selected = activeTab == GuideSubTab.WINDOWS_MSI,
                    onClick = { activeTab = GuideSubTab.WINDOWS_MSI },
                    leadingIcon = {
                        Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(GuideSubTab.WINDOWS_MSI.label, maxLines = 1) },
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("guide_tab_msi"),
                )
                FilterChip(
                    selected = activeTab == GuideSubTab.HOST_SCRIPT,
                    onClick = { activeTab = GuideSubTab.HOST_SCRIPT },
                    leadingIcon = {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(GuideSubTab.HOST_SCRIPT.label, maxLines = 1) },
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("guide_tab_script"),
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    GuideSubTab.NET_GUIDE -> NetGuidePanel(
                        state = netGuideState,
                        history = history,
                        onAsk = onAskNetGuide,
                    )

                    GuideSubTab.WINDOWS_MSI -> WindowsMsiPanel(onNotify = onNotify)

                    GuideSubTab.HOST_SCRIPT -> HostScriptPanel(onNotify = onNotify)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetGuidePanel(
    state: NetGuideState,
    history: List<NetGuideMessage>,
    onAsk: (String) -> Unit,
) {
    var queryText by remember { mutableStateOf("") }
    val context = LocalContext.current

    fun openSafeUrl(url: String) {
        if (!InputValidators.isSafeUrl(url)) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Composer card
        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Grounded with Google Search",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = { queryText = it },
                        placeholder = { Text("Ask about WoL, firewalls, TLS, or SSH…") },
                        maxLines = 2,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("netguide_query_input"),
                    )
                    FilledIconButton(
                        onClick = {
                            if (queryText.isNotBlank()) {
                                onAsk(queryText)
                                queryText = ""
                            }
                        },
                        enabled = state !is NetGuideState.Loading && state !is NetGuideState.Streaming,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("netguide_send_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Ask NetGuide")
                    }
                }
            }
        }

        // Scrollable answers & quick prompts
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            if (state is NetGuideState.Idle && history.isEmpty()) {
                item {
                    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Quick Setup Lookups",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Get up-to-date OS firewall rules, BIOS Wake-on-LAN guides, and TLS setup steps backed by live Google Search sources.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                QUICK_PROMPTS.forEach { prompt ->
                                    AssistChip(
                                        onClick = { onAsk(prompt) },
                                        label = { Text(prompt, style = MaterialTheme.typography.bodySmall) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (state) {
                is NetGuideState.Loading -> item {
                    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                            Column {
                                Text(
                                    text = "Searching & synthesizing…",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = state.prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                is NetGuideState.Streaming -> item {
                    GroundedAnswerCard(
                        prompt = state.prompt,
                        answer = state.text,
                        sources = state.sources,
                        queries = state.queries,
                        isStreaming = true,
                        onOpenSource = ::openSafeUrl,
                    )
                }

                is NetGuideState.Error -> item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SignalCoral.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, SignalCoral.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Lookup failed",
                                style = MaterialTheme.typography.titleSmall,
                                color = SignalCoral,
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            OutlinedButton(onClick = { onAsk(state.prompt) }) {
                                Text("Retry")
                            }
                        }
                    }
                }

                else -> Unit
            }

            items(history, key = { it.id }) { msg ->
                GroundedAnswerCard(
                    prompt = msg.prompt,
                    answer = msg.answer,
                    sources = msg.sources,
                    queries = msg.queries,
                    isStreaming = false,
                    onOpenSource = ::openSafeUrl,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroundedAnswerCard(
    prompt: String,
    answer: String,
    sources: List<GroundedSource>,
    queries: List<String>,
    isStreaming: Boolean,
    onOpenSource: (String) -> Unit,
) {
    SurfaceCard(
        borderColor = if (isStreaming) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.outline,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (isStreaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }

            Text(
                text = answer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (queries.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    queries.take(4).forEach { q ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = q,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (sources.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sources (${sources.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalEmerald,
                        fontWeight = FontWeight.SemiBold,
                    )
                    sources.take(5).forEach { src ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            onClick = { onOpenSource(src.url) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = src.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = src.url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open source link",
                                    tint = MaterialTheme.colorScheme.primary,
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

@Composable
private fun HostScriptPanel(onNotify: (String) -> Unit) {
    val context = LocalContext.current

    fun copyScript() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("landeck_agent.py", CompanionHostScript.SOURCE))
        onNotify("Copied landeck_agent.py to clipboard")
    }

    fun shareScript() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, CompanionHostScript.FILE_NAME)
            putExtra(Intent.EXTRA_TEXT, CompanionHostScript.SOURCE)
        }
        context.startActivity(Intent.createChooser(intent, "Send landeck_agent.py to your PC"))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "LanDeck PC Companion (${CompanionHostScript.FILE_NAME})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "1. Save this Python 3 script on your Windows, macOS, or Linux PC.\n" +
                            "2. Install input control: pip install pyautogui\n" +
                            "3. Run: python3 landeck_agent.py\n" +
                            "4. Allow TCP port 8443 on your Private LAN firewall only.\n" +
                            "5. Match the printed SHA-256 fingerprint & enter the 6-digit PIN in LanDeck.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = ::copyScript,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("copy_script_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Script")
                        }
                        OutlinedButton(
                            onClick = ::shareScript,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_script_button"),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = CompanionHostScript.SOURCE,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            }
        }
    }
}

@Composable
private fun WindowsMsiPanel(onNotify: (String) -> Unit) {
    val context = LocalContext.current
    var bootServiceMode by remember { mutableStateOf(false) }

    val installCmd = if (bootServiceMode) {
        "msiexec /i LanDeckSetup.msi ALWAYS_ON_REBOOT=1 AUTOSTART_MODE=service"
    } else {
        "msiexec /i LanDeckSetup.msi ALWAYS_ON_REBOOT=1 AUTOSTART_MODE=logon"
    }

    fun copyText(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        onNotify("Copied $label to clipboard")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Windows Native MSI Installer (No Python)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "The project includes a standalone Go TLS agent (windows-agent/), a WiX v4 installer (Product.wxs), and a GitHub Actions workflow (.github/workflows/build-windows-msi.yml) that automatically compiles and outputs LanDeckSetup.msi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "1. Push this project to GitHub.\n" +
                            "2. Run the \"Build Windows MSI Installer\" workflow in Actions.\n" +
                            "3. Download LanDeckSetup.msi and run it on your PC.\n" +
                            "4. Launch \"LanDeck — Show Pairing QR\" from the Start Menu.\n" +
                            "5. In LanDeck on Android, tap Pair PC → Scan Pairing QR Code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Always-On After Reboot",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Choose how LanDeck stays active across Windows reboots:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = !bootServiceMode,
                            onClick = { bootServiceMode = false },
                            label = { Text("Desktop Input (Logon)", maxLines = 1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("msi_mode_logon"),
                        )
                        FilterChip(
                            selected = bootServiceMode,
                            onClick = { bootServiceMode = true },
                            label = { Text("Boot Service", maxLines = 1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("msi_mode_service"),
                        )
                    }

                    Text(
                        text = if (bootServiceMode) {
                            "Starts immediately on boot even before Windows login with automatic crash recovery (restart/5000). Note: Windows blocks mouse/keyboard injection inside Session 0 before login, so this mode is best for status checks and power commands."
                        } else {
                            "Recommended: Registers a Task Scheduler logon task (Highest privileges) that starts automatically after every reboot/login with full trackpad, keyboard, media, and power control."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = installCmd,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        )
                    }

                    Button(
                        onClick = { copyText("MSI install command", installCmd) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("copy_msi_cmd_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Install Command")
                    }
                }
            }
        }

        item {
            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Built-in Security & Firewall",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "• Automatically allows TCP port 8443 on Private LAN only (never Public Wi-Fi).\n" +
                            "• Generates an ECDSA P-256 TLS certificate in %ProgramData%\\LanDeck\\ that survives reboots.\n" +
                            "• Start Menu includes one-click shortcuts to switch between Boot Service, Desktop Input, or Disable Always-On.\n" +
                            "• Unsigned personal MSI builds show a SmartScreen prompt — click More info → Run anyway.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
