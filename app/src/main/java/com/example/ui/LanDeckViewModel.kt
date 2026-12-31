package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GroundedSource
import com.example.ai.NetGuideAiRepository
import com.example.data.AuditLogEntity
import com.example.data.ConnectionStateLabel
import com.example.data.LanDeckDatabase
import com.example.data.MacroActionEntity
import com.example.data.PcHostEntity
import com.example.data.PcOsType
import com.example.data.UserPreferences
import com.example.data.UserPrefsRepository
import com.example.network.DiscoveredDevice
import com.example.network.InspectedCertificate
import com.example.network.LanDiscoveryManager
import com.example.network.LocalNetStatus
import com.example.network.LocalNetworkInfo
import com.example.network.PcLiveStatus
import com.example.network.RemoteMonitor
import com.example.network.RemotePcClient
import com.example.network.ScreenHttpException
import com.example.network.TlsFingerprintMismatchException
import com.example.network.WakeOnLanSender
import com.example.security.InputValidators
import com.example.security.PairingQrParser
import com.example.security.SecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface NetGuideState {
    data object Idle : NetGuideState
    data class Loading(val prompt: String) : NetGuideState
    data class Streaming(
        val prompt: String,
        val text: String,
        val sources: List<GroundedSource>,
        val queries: List<String>,
    ) : NetGuideState
    data class Success(
        val prompt: String,
        val text: String,
        val sources: List<GroundedSource>,
        val queries: List<String>,
    ) : NetGuideState
    data class Error(val prompt: String, val message: String) : NetGuideState
}

data class ActiveSessionState(
    val hostId: Long? = null,
    val connectionState: ConnectionStateLabel = ConnectionStateLabel.OFFLINE,
    val isConnecting: Boolean = false,
    val liveStatus: PcLiveStatus? = null,
    val lastFeedback: String? = null,
    val lastFeedbackIsError: Boolean = false,
    val lastLatencyMs: Int? = null,
    val tlsMismatchDetail: String? = null,
)

data class PairingFormState(
    val isOpen: Boolean = false,
    val name: String = "",
    val hostAddress: String = "",
    val port: String = "8443",
    val macAddress: String = "",
    val osType: PcOsType = PcOsType.WINDOWS,
    val pairingPin: String = "",
    val manualFingerprint: String = "",
    val inspectedCert: InspectedCertificate? = null,
    val isInspecting: Boolean = false,
    val isPairing: Boolean = false,
    val errorMessage: String? = null,
    val fingerprintVerifiedByUser: Boolean = false,
)

data class NetGuideMessage(
    val id: Long,
    val prompt: String,
    val answer: String,
    val sources: List<GroundedSource>,
    val queries: List<String>,
)

enum class ScreenQuality(val label: String, val jpegQuality: Int, val scale: Float, val isAuto: Boolean = false) {
    AUTO("Auto", 60, 0.75f, isAuto = true),
    FAST("Fast", 40, 0.55f),
    BALANCED("Balanced", 60, 0.75f),
    CRISP("Crisp", 78, 0.90f),
    NATIVE("Native", 86, 1.0f),
}

enum class RemoteInputMode(val label: String) {
    TOUCH("Touch"),
    CURSOR("Cursor"),
}

data class ScreenStreamState(
    val bitmap: Bitmap? = null,
    val monitors: List<RemoteMonitor> = emptyList(),
    val selectedMonitorIndex: Int = -1,
    val monitorX: Int = 0,
    val monitorY: Int = 0,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val cursorX: Int = -1,
    val cursorY: Int = -1,
    val fps: Float = 0f,
    val bandwidthKbps: Int = 0,
    val lastFrameKb: Int = 0,
    val lastLatencyMs: Int = 0,
    val skippedFrames: Int = 0,
    val activeJpegQuality: Int = 60,
    val activeScale: Float = 0.75f,
    val isStreaming: Boolean = false,
    val isPaused: Boolean = false,
    val quality: ScreenQuality = ScreenQuality.AUTO,
    val inputMode: RemoteInputMode = RemoteInputMode.TOUCH,
    val isDragLocked: Boolean = false,
    val showStatsHud: Boolean = true,
    val errorMessage: String? = null,
    val isAgentOutdated: Boolean = false,
    val isTlsMismatch: Boolean = false,
    val lastClipboardNotice: String? = null,
)

class LanDeckViewModel(application: Application) : AndroidViewModel(application) {
    private val tag = "LanDeckVM"
    private val db = LanDeckDatabase.getInstance(application)
    private val hostDao = db.pcHostDao()
    private val macroDao = db.macroActionDao()
    private val auditDao = db.auditLogDao()
    private val prefsRepo = UserPrefsRepository(application)
    private val discovery = LanDiscoveryManager(application)
    private val aiRepo = NetGuideAiRepository()

    val hosts: StateFlow<List<PcHostEntity>> = hostDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val macros: StateFlow<List<MacroActionEntity>> = macroDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = auditDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = discovery.devices
    val isScanning: StateFlow<Boolean> = discovery.isScanning
    val scanMessage: StateFlow<String?> = discovery.statusMessage

    private val _localNet = MutableStateFlow(LocalNetworkInfo.read(application))
    val localNet: StateFlow<LocalNetStatus> = _localNet.asStateFlow()

    private val _session = MutableStateFlow(ActiveSessionState())
    val session: StateFlow<ActiveSessionState> = _session.asStateFlow()

    private val _pairing = MutableStateFlow(PairingFormState())
    val pairing: StateFlow<PairingFormState> = _pairing.asStateFlow()

    private val _netGuideState = MutableStateFlow<NetGuideState>(NetGuideState.Idle)
    val netGuideState: StateFlow<NetGuideState> = _netGuideState.asStateFlow()

    private val _guideHistory = MutableStateFlow<List<NetGuideMessage>>(emptyList())
    val guideHistory: StateFlow<List<NetGuideMessage>> = _guideHistory.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _screenState = MutableStateFlow(ScreenStreamState())
    val screenState: StateFlow<ScreenStreamState> = _screenState.asStateFlow()

    val isKeystoreAvailable: Boolean by lazy { SecretVault.isHardwareVaultAvailable() }

    private var messageCounter = 0L
    private var screenStreamJob: Job? = null

    init {
        viewModelScope.launch {
            if (macroDao.count() == 0) {
                macroDao.insertAll(
                    listOf(
                        MacroActionEntity(
                            label = "Switch App",
                            category = "SHORTCUT",
                            payloadType = "KEY_COMBO",
                            payloadValue = "alt,tab",
                            iconKey = "desktop",
                            sortOrder = 1,
                        ),
                        MacroActionEntity(
                            label = "Copy",
                            category = "SHORTCUT",
                            payloadType = "KEY_COMBO",
                            payloadValue = "ctrl,c",
                            iconKey = "copy",
                            sortOrder = 2,
                        ),
                        MacroActionEntity(
                            label = "Paste",
                            category = "SHORTCUT",
                            payloadType = "KEY_COMBO",
                            payloadValue = "ctrl,v",
                            iconKey = "paste",
                            sortOrder = 3,
                        ),
                        MacroActionEntity(
                            label = "Screenshot",
                            category = "SHORTCUT",
                            payloadType = "KEY_COMBO",
                            payloadValue = "win,shift,s",
                            iconKey = "screenshot",
                            sortOrder = 4,
                        ),
                        MacroActionEntity(
                            label = "Task Manager",
                            category = "SHORTCUT",
                            payloadType = "KEY_COMBO",
                            payloadValue = "ctrl,shift,esc",
                            iconKey = "terminal",
                            sortOrder = 5,
                        ),
                        MacroActionEntity(
                            label = "Show Desktop",
                            category = "SHORTCUT",
                            payloadType = "KEY_COMBO",
                            payloadValue = "win,d",
                            iconKey = "folder",
                            sortOrder = 6,
                        ),
                    )
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopScreenStream()
        discovery.stopScan()
    }

    fun showSnackbar(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun refreshLocalNetwork() {
        _localNet.value = LocalNetworkInfo.read(getApplication())
    }

    fun toggleLanScan() {
        refreshLocalNetwork()
        if (discovery.isScanning.value) {
            discovery.stopScan()
        } else {
            discovery.startScan()
        }
    }

    fun stopLanScan() {
        discovery.stopScan()
    }

    // --- Pairing Sheet ---
    fun openPairingSheet(prefill: DiscoveredDevice? = null) {
        _pairing.value = PairingFormState(
            isOpen = true,
            name = prefill?.serviceName ?: "",
            hostAddress = prefill?.hostAddress ?: "",
            port = prefill?.port?.toString() ?: "8443",
        )
    }

    fun closePairingSheet() {
        _pairing.value = PairingFormState(isOpen = false)
    }

    fun updatePairingForm(transform: (PairingFormState) -> PairingFormState) {
        _pairing.update { transform(it).copy(errorMessage = null) }
    }

    fun applyScannedQr(rawPayload: String) {
        PairingQrParser.parse(rawPayload).fold(
            onSuccess = { parsed ->
                _pairing.value = PairingFormState(
                    isOpen = true,
                    name = parsed.name,
                    hostAddress = parsed.hostAddress,
                    port = parsed.port.toString(),
                    macAddress = parsed.macAddress,
                    osType = parsed.osType,
                    pairingPin = parsed.pairingPin,
                    manualFingerprint = parsed.sha256FingerprintHex,
                    fingerprintVerifiedByUser = true,
                )
                _snackbarMessage.value = "Loaded ${parsed.name} from QR code — tap Verify & Pair PC"
            },
            onFailure = { err ->
                _pairing.update {
                    it.copy(
                        isOpen = true,
                        errorMessage = err.localizedMessage ?: "Invalid LanDeck pairing QR code.",
                    )
                }
            },
        )
    }

    fun inspectHostCertificate() {
        val form = _pairing.value
        val host = form.hostAddress.trim()
        val port = form.port.trim().toIntOrNull()
        if (!InputValidators.isValidHost(host)) {
            _pairing.update { it.copy(errorMessage = "Enter a valid IPv4 address or LAN hostname.") }
            return
        }
        if (port == null || !InputValidators.isValidPort(port)) {
            _pairing.update { it.copy(errorMessage = "Port must be between 1 and 65535.") }
            return
        }

        _pairing.update { it.copy(isInspecting = true, errorMessage = null, inspectedCert = null) }
        viewModelScope.launch {
            val result = RemotePcClient.inspectCertificate(host, port)
            result.fold(
                onSuccess = { cert ->
                    _pairing.update {
                        it.copy(
                            isInspecting = false,
                            inspectedCert = cert,
                            manualFingerprint = InputValidators.formatFingerprintColon(cert.sha256Hex),
                            fingerprintVerifiedByUser = false,
                        )
                    }
                },
                onFailure = { err ->
                    _pairing.update {
                        it.copy(
                            isInspecting = false,
                            errorMessage = "Could not inspect TLS cert: ${err.localizedMessage ?: "Host unreachable"}",
                        )
                    }
                },
            )
        }
    }

    fun pairAndSaveHost() {
        val form = _pairing.value
        val name = form.name.trim().ifEmpty { form.hostAddress.trim() }
        val host = form.hostAddress.trim()
        val port = form.port.trim().toIntOrNull()
        val mac = form.macAddress.trim()
        val pin = form.pairingPin.trim()
        val rawFp = form.manualFingerprint.trim()

        if (!InputValidators.isValidHost(host)) {
            _pairing.update { it.copy(errorMessage = "Enter a valid IPv4 address or hostname.") }
            return
        }
        if (port == null || !InputValidators.isValidPort(port)) {
            _pairing.update { it.copy(errorMessage = "Port must be between 1 and 65535.") }
            return
        }
        if (!InputValidators.isValidMac(mac)) {
            _pairing.update { it.copy(errorMessage = "MAC format must be AA:BB:CC:DD:EE:FF (or leave blank).") }
            return
        }
        if (!InputValidators.isValidSha256Fingerprint(rawFp)) {
            _pairing.update {
                it.copy(errorMessage = "Inspect the host TLS certificate or paste its 64-hex SHA-256 fingerprint first.")
            }
            return
        }
        if (!form.fingerprintVerifiedByUser) {
            _pairing.update {
                it.copy(errorMessage = "Confirm that the SHA-256 fingerprint matches your PC terminal.")
            }
            return
        }
        if (pin.length < 4) {
            _pairing.update { it.copy(errorMessage = "Enter the pairing PIN displayed on your PC.") }
            return
        }

        val normalizedFp = InputValidators.normalizeFingerprint(rawFp)
        val deviceName = android.os.Build.MODEL ?: "LanDeck Android"

        _pairing.update { it.copy(isPairing = true, errorMessage = null) }
        viewModelScope.launch {
            val pairResult = RemotePcClient.pairWithPin(
                host = host,
                port = port,
                pinnedFingerprintHex = normalizedFp,
                pairingPin = pin,
                deviceName = deviceName,
            )

            pairResult.fold(
                onSuccess = { token ->
                    val encrypted = SecretVault.encrypt(token)
                    val entity = PcHostEntity(
                        name = name,
                        hostAddress = host,
                        port = port,
                        macAddress = if (mac.isNotEmpty()) InputValidators.normalizeMac(mac) else "",
                        broadcastAddress = _localNet.value.broadcastAddress,
                        osType = form.osType.name,
                        pinnedCertSha256 = normalizedFp,
                        encryptedTokenBase64 = encrypted.ciphertextBase64,
                        tokenIvBase64 = encrypted.ivBase64,
                        lastConnectedEpochMs = System.currentTimeMillis(),
                    )
                    val id = hostDao.insert(entity)
                    logEvent(name, "PAIR", "Paired over pinned TLS (${InputValidators.shortFingerprint(normalizedFp)})")
                    _pairing.value = PairingFormState(isOpen = false)
                    _session.value = ActiveSessionState(
                        hostId = id,
                        connectionState = ConnectionStateLabel.ONLINE_VERIFIED,
                        lastFeedback = "Paired & pinned $name",
                    )
                    _snackbarMessage.value = "Paired securely with $name"
                },
                onFailure = { err ->
                    val isTlsError = err is TlsFingerprintMismatchException || err.cause is TlsFingerprintMismatchException
                    if (isTlsError) {
                        logEvent(name, "TLS_REJECT", err.message ?: "Certificate mismatch", isWarning = true)
                    }
                    _pairing.update {
                        it.copy(
                            isPairing = false,
                            errorMessage = err.localizedMessage ?: "Pairing failed.",
                        )
                    }
                },
            )
        }
    }

    /**
     * Allows saving a host profile directly with a user-verified fingerprint & pre-generated token
     * (useful when configuring Wake-on-LAN or pre-provisioning a host before turning it on).
     */
    fun saveHostProfileForLater() {
        val form = _pairing.value
        val name = form.name.trim().ifEmpty { form.hostAddress.trim() }
        val host = form.hostAddress.trim()
        val port = form.port.trim().toIntOrNull() ?: 8443
        val mac = form.macAddress.trim()
        val rawFp = form.manualFingerprint.trim()

        if (!InputValidators.isValidHost(host)) {
            _pairing.update { it.copy(errorMessage = "Enter a valid IPv4 address or hostname.") }
            return
        }
        if (!InputValidators.isValidPort(port)) {
            _pairing.update { it.copy(errorMessage = "Port must be between 1 and 65535.") }
            return
        }
        if (!InputValidators.isValidMac(mac)) {
            _pairing.update { it.copy(errorMessage = "MAC format must be AA:BB:CC:DD:EE:FF (or leave blank).") }
            return
        }
        val fp = if (rawFp.isNotEmpty() && InputValidators.isValidSha256Fingerprint(rawFp)) {
            InputValidators.normalizeFingerprint(rawFp)
        } else {
            ""
        }

        viewModelScope.launch {
            val encrypted = SecretVault.encrypt("")
            val entity = PcHostEntity(
                name = name,
                hostAddress = host,
                port = port,
                macAddress = if (mac.isNotEmpty()) InputValidators.normalizeMac(mac) else "",
                broadcastAddress = _localNet.value.broadcastAddress,
                osType = form.osType.name,
                pinnedCertSha256 = fp,
                encryptedTokenBase64 = encrypted.ciphertextBase64,
                tokenIvBase64 = encrypted.ivBase64,
            )
            val id = hostDao.insert(entity)
            logEvent(name, "PAIR", "Saved host profile ($host:$port) — awaiting TLS pairing")
            _pairing.value = PairingFormState(isOpen = false)
            _session.value = ActiveSessionState(
                hostId = id,
                connectionState = if (fp.isEmpty()) ConnectionStateLabel.UNPAIRED else ConnectionStateLabel.OFFLINE,
                lastFeedback = "Saved $name (pair when agent is running)",
            )
            _snackbarMessage.value = "Saved $name to Hosts"
        }
    }

    fun selectHost(host: PcHostEntity) {
        _session.value = ActiveSessionState(
            hostId = host.id,
            connectionState = if (host.pinnedCertSha256.isBlank()) {
                ConnectionStateLabel.UNPAIRED
            } else {
                ConnectionStateLabel.OFFLINE
            },
            lastLatencyMs = host.lastLatencyMs,
        )
        connectToHost(host)
    }

    fun connectToHost(host: PcHostEntity) {
        if (host.pinnedCertSha256.isBlank()) {
            _session.update {
                it.copy(
                    hostId = host.id,
                    connectionState = ConnectionStateLabel.UNPAIRED,
                    isConnecting = false,
                    lastFeedback = "Pin a TLS certificate & pairing PIN before sending commands.",
                    lastFeedbackIsError = true,
                )
            }
            return
        }

        _session.update {
            it.copy(
                hostId = host.id,
                isConnecting = true,
                tlsMismatchDetail = null,
                lastFeedback = "Verifying TLS certificate fingerprint…",
                lastFeedbackIsError = false,
            )
        }

        viewModelScope.launch {
            val token = runCatching {
                SecretVault.decrypt(host.encryptedTokenBase64, host.tokenIvBase64)
            }.getOrDefault("")

            if (token.isBlank()) {
                _session.update {
                    it.copy(
                        isConnecting = false,
                        connectionState = ConnectionStateLabel.UNPAIRED,
                        lastFeedback = "No pairing token stored. Re-pair with your PC PIN.",
                        lastFeedbackIsError = true,
                    )
                }
                return@launch
            }

            val result = RemotePcClient.fetchStatus(
                host = host.hostAddress,
                port = host.port,
                pinnedFingerprintHex = host.pinnedCertSha256,
                authToken = token,
            )

            result.fold(
                onSuccess = { status ->
                    hostDao.markConnected(host.id, System.currentTimeMillis(), status.latencyMs)
                    logEvent(host.name, "CONNECT", "Verified TLS session (${status.latencyMs}ms)")
                    _session.update {
                        it.copy(
                            isConnecting = false,
                            connectionState = ConnectionStateLabel.ONLINE_VERIFIED,
                            liveStatus = status,
                            lastLatencyMs = status.latencyMs,
                            lastFeedback = "Verified TLS · ${status.osName} · ${status.latencyMs}ms",
                            lastFeedbackIsError = false,
                            tlsMismatchDetail = null,
                        )
                    }
                },
                onFailure = { err ->
                    val isTlsMismatch = err is TlsFingerprintMismatchException ||
                        err.cause is TlsFingerprintMismatchException
                    if (isTlsMismatch) {
                        val msg = (err.cause as? TlsFingerprintMismatchException)?.message
                            ?: err.message
                            ?: "Certificate fingerprint changed!"
                        logEvent(host.name, "TLS_REJECT", msg, isWarning = true)
                        _session.update {
                            it.copy(
                                isConnecting = false,
                                connectionState = ConnectionStateLabel.TLS_MISMATCH,
                                lastFeedback = msg,
                                lastFeedbackIsError = true,
                                tlsMismatchDetail = msg,
                            )
                        }
                    } else {
                        val msg = err.localizedMessage ?: "Host unreachable"
                        logEvent(host.name, "ERROR", "Connect failed: $msg", isWarning = true)
                        _session.update {
                            it.copy(
                                isConnecting = false,
                                connectionState = ConnectionStateLabel.OFFLINE,
                                lastFeedback = "Unreachable: $msg",
                                lastFeedbackIsError = true,
                            )
                        }
                    }
                },
            )
        }
    }

    fun deleteHost(host: PcHostEntity) {
        viewModelScope.launch {
            hostDao.deleteById(host.id)
            logEvent(host.name, "DELETE", "Removed host & erased pinned TLS fingerprint")
            if (_session.value.hostId == host.id) {
                _session.value = ActiveSessionState()
            }
            _snackbarMessage.value = "Removed ${host.name}"
        }
    }

    fun sendWakeOnLan(host: PcHostEntity) {
        if (host.macAddress.isBlank()) {
            _snackbarMessage.value = "Add a MAC address to ${host.name} to use Wake-on-LAN."
            return
        }
        viewModelScope.launch {
            val res = WakeOnLanSender.sendMagicPacket(
                macAddress = host.macAddress,
                broadcastAddress = _localNet.value.broadcastAddress.ifBlank { host.broadcastAddress },
                port = host.wolPort,
            )
            res.fold(
                onSuccess = { msg ->
                    logEvent(host.name, "WOL", msg)
                    _snackbarMessage.value = "Wake-on-LAN sent to ${host.name}"
                    _session.update {
                        if (it.hostId == host.id) {
                            it.copy(lastFeedback = msg, lastFeedbackIsError = false)
                        } else it
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Failed to send magic packet"
                    logEvent(host.name, "ERROR", "WoL failed: $msg", isWarning = true)
                    _snackbarMessage.value = "WoL failed: $msg"
                },
            )
        }
    }

    // --- Remote Control Dispatch ---
    private fun dispatchToActiveHost(endpoint: String, payload: JSONObject, auditLabel: String? = null) {
        val activeId = _session.value.hostId
        val host = hosts.value.firstOrNull { it.id == activeId } ?: hosts.value.firstOrNull()
        if (host == null) {
            _snackbarMessage.value = "Pair a PC first on the Hosts tab."
            return
        }
        if (host.pinnedCertSha256.isBlank()) {
            _session.update {
                it.copy(
                    hostId = host.id,
                    connectionState = ConnectionStateLabel.UNPAIRED,
                    lastFeedback = "Pair ${host.name} with its TLS fingerprint & PIN to send controls.",
                    lastFeedbackIsError = true,
                )
            }
            return
        }

        viewModelScope.launch {
            val token = runCatching {
                SecretVault.decrypt(host.encryptedTokenBase64, host.tokenIvBase64)
            }.getOrDefault("")
            if (token.isBlank()) {
                _session.update {
                    it.copy(
                        hostId = host.id,
                        connectionState = ConnectionStateLabel.UNPAIRED,
                        lastFeedback = "Missing auth token — re-pair ${host.name}.",
                        lastFeedbackIsError = true,
                    )
                }
                return@launch
            }

            val result = RemotePcClient.sendCommand(
                host = host.hostAddress,
                port = host.port,
                pinnedFingerprintHex = host.pinnedCertSha256,
                authToken = token,
                endpoint = endpoint,
                payload = payload,
            )

            if (result.success) {
                if (auditLabel != null) logEvent(host.name, "COMMAND", auditLabel)
                _session.update {
                    it.copy(
                        hostId = host.id,
                        connectionState = ConnectionStateLabel.ONLINE_VERIFIED,
                        lastLatencyMs = result.latencyMs,
                        lastFeedback = result.message,
                        lastFeedbackIsError = false,
                        tlsMismatchDetail = null,
                    )
                }
            } else {
                if (result.isTlsMismatch) {
                    logEvent(host.name, "TLS_REJECT", result.message, isWarning = true)
                }
                _session.update {
                    it.copy(
                        hostId = host.id,
                        connectionState = if (result.isTlsMismatch) {
                            ConnectionStateLabel.TLS_MISMATCH
                        } else {
                            ConnectionStateLabel.OFFLINE
                        },
                        lastFeedback = result.message,
                        lastFeedbackIsError = true,
                        tlsMismatchDetail = if (result.isTlsMismatch) result.message else null,
                    )
                }
            }
        }
    }

    fun sendMouseMove(dx: Float, dy: Float) {
        val sens = preferences.value.trackpadSensitivity
        dispatchToActiveHost(
            "/api/v1/mouse/move",
            JSONObject().put("dx", (dx * sens).toInt()).put("dy", (dy * sens).toInt()),
        )
    }

    fun sendMouseClick(button: String) {
        dispatchToActiveHost(
            "/api/v1/mouse/click",
            JSONObject().put("button", button),
        )
    }

    fun sendMouseAbs(x: Int, y: Int, click: String = "left") {
        dispatchToActiveHost(
            "/api/v1/mouse/abs",
            JSONObject()
                .put("x", x)
                .put("y", y)
                .put("click", click),
        )
    }

    fun sendScroll(dy: Float) {
        val prefs = preferences.value
        val dir = if (prefs.naturalScrolling) -1f else 1f
        val amount = (dy * prefs.scrollSensitivity * dir).toInt()
        if (amount != 0) {
            dispatchToActiveHost("/api/v1/mouse/scroll", JSONObject().put("dy", amount))
        }
    }

    fun sendMouseButton(button: String, down: Boolean) {
        dispatchToActiveHost(
            "/api/v1/mouse/button",
            JSONObject().put("button", button).put("down", down),
        )
    }

    fun toggleDragLock() {
        val next = !_screenState.value.isDragLocked
        _screenState.update { it.copy(isDragLocked = next) }
        sendMouseButton("left", next)
        _snackbarMessage.value = if (next) "Drag-hold active (left button held)" else "Released left button"
    }

    fun setRemoteInputMode(mode: RemoteInputMode) {
        if (_screenState.value.isDragLocked && mode != _screenState.value.inputMode) {
            sendMouseButton("left", false)
        }
        _screenState.update { it.copy(inputMode = mode, isDragLocked = false) }
    }

    fun selectMonitor(index: Int) {
        _screenState.update { it.copy(selectedMonitorIndex = index, errorMessage = null) }
    }

    fun toggleStatsHud() {
        _screenState.update { it.copy(showStatsHud = !it.showStatsHud) }
    }

    fun pullClipboardFromPc(onTextReceived: (String) -> Unit) {
        val activeId = _session.value.hostId
        val host = hosts.value.firstOrNull { it.id == activeId } ?: hosts.value.firstOrNull() ?: return
        viewModelScope.launch {
            val token = runCatching {
                SecretVault.decrypt(host.encryptedTokenBase64, host.tokenIvBase64)
            }.getOrDefault("")
            if (token.isBlank()) return@launch
            RemotePcClient.getRemoteClipboard(host.hostAddress, host.port, host.pinnedCertSha256, token).fold(
                onSuccess = { text ->
                    if (text.isEmpty()) {
                        _snackbarMessage.value = "PC clipboard is empty"
                    } else {
                        onTextReceived(text)
                        _snackbarMessage.value = "Copied ${text.length} chars from ${host.name}"
                    }
                },
                onFailure = { err ->
                    _snackbarMessage.value = "Clipboard pull failed: ${err.localizedMessage}"
                },
            )
        }
    }

    fun pushClipboardToPc(text: String) {
        if (text.isEmpty()) {
            _snackbarMessage.value = "Phone clipboard is empty"
            return
        }
        val activeId = _session.value.hostId
        val host = hosts.value.firstOrNull { it.id == activeId } ?: hosts.value.firstOrNull() ?: return
        viewModelScope.launch {
            val token = runCatching {
                SecretVault.decrypt(host.encryptedTokenBase64, host.tokenIvBase64)
            }.getOrDefault("")
            if (token.isBlank()) return@launch
            RemotePcClient.setRemoteClipboard(host.hostAddress, host.port, host.pinnedCertSha256, token, text).fold(
                onSuccess = {
                    _snackbarMessage.value = "Sent ${text.length} chars to ${host.name} clipboard"
                },
                onFailure = { err ->
                    _snackbarMessage.value = "Clipboard push failed: ${err.localizedMessage}"
                },
            )
        }
    }

    // --- Live Remote Desktop Streaming (Parsec-style adaptive + HTTP 304 delta caching) ---
    fun startScreenStream() {
        val activeId = _session.value.hostId
        val host = hosts.value.firstOrNull { it.id == activeId } ?: hosts.value.firstOrNull()
        if (host == null) {
            _screenState.update { it.copy(isStreaming = false, errorMessage = "Pair a PC first on the Hosts tab.") }
            return
        }
        if (host.pinnedCertSha256.isBlank()) {
            _screenState.update {
                it.copy(
                    isStreaming = false,
                    errorMessage = "Pin a TLS certificate and pairing PIN before viewing the screen.",
                )
            }
            return
        }
        if (screenStreamJob?.isActive == true) return

        _screenState.update {
            it.copy(
                isStreaming = true,
                isPaused = false,
                errorMessage = null,
                isAgentOutdated = false,
                isTlsMismatch = false,
            )
        }

        screenStreamJob = viewModelScope.launch {
            val token = runCatching {
                SecretVault.decrypt(host.encryptedTokenBase64, host.tokenIvBase64)
            }.getOrDefault("")
            if (token.isBlank()) {
                _screenState.update {
                    it.copy(
                        isStreaming = false,
                        errorMessage = "No auth token stored. Re-pair ${host.name} with its PIN.",
                    )
                }
                return@launch
            }

            // Probe available displays once when stream starts
            launch {
                RemotePcClient.fetchMonitors(
                    host.hostAddress,
                    host.port,
                    host.pinnedCertSha256,
                    token,
                ).onSuccess { list ->
                    if (list.isNotEmpty()) {
                        _screenState.update { current ->
                            val selected = if (current.selectedMonitorIndex in list.indices) {
                                current.selectedMonitorIndex
                            } else {
                                list.indexOfFirst { it.primary }.takeIf { it >= 0 } ?: 0
                            }
                            current.copy(monitors = list, selectedMonitorIndex = selected)
                        }
                    }
                }
            }

            var lastFrameTimeMs = 0L
            var lastETag = ""
            var lastMonIdx = -2
            var autoQuality = 62
            var autoScale = 0.75f
            var bwWindowStartMs = System.currentTimeMillis()
            var bwWindowBytes = 0L
            var skippedCount = 0

            while (isActive) {
                if (_screenState.value.isPaused) {
                    delay(120L)
                    continue
                }
                val currentHost = hosts.value.firstOrNull { it.id == _session.value.hostId } ?: host
                val snap = _screenState.value
                val monIdx = snap.selectedMonitorIndex
                if (monIdx != lastMonIdx) {
                    lastETag = ""
                    lastMonIdx = monIdx
                }

                val targetQ = if (snap.quality.isAuto) autoQuality else snap.quality.jpegQuality
                val targetS = if (snap.quality.isAuto) autoScale else snap.quality.scale

                val result = RemotePcClient.fetchScreenFrame(
                    host = currentHost.hostAddress,
                    port = currentHost.port,
                    pinnedFingerprintHex = currentHost.pinnedCertSha256,
                    authToken = token,
                    quality = targetQ,
                    scale = targetS,
                    monitorIndex = monIdx,
                    prevETag = lastETag,
                )

                var continueLoop = true
                result.fold(
                    onSuccess = { frame ->
                        val now = System.currentTimeMillis()
                        lastETag = frame.etag

                        // Parsec-style adaptive quality adjustment based on live round-trip latency
                        if (snap.quality.isAuto) {
                            when {
                                frame.latencyMs < 48 -> {
                                    autoQuality = (autoQuality + 4).coerceAtMost(78)
                                    autoScale = (autoScale + 0.04f).coerceAtMost(0.90f)
                                }
                                frame.latencyMs in 48..115 -> {
                                    autoQuality = 60
                                    autoScale = 0.75f
                                }
                                frame.latencyMs in 116..220 -> {
                                    autoQuality = (autoQuality - 6).coerceAtLeast(40)
                                    autoScale = (autoScale - 0.06f).coerceAtLeast(0.55f)
                                }
                                else -> {
                                    autoQuality = 32
                                    autoScale = 0.45f
                                }
                            }
                        }

                        bwWindowBytes += frame.bytesSize
                        val elapsedBw = (now - bwWindowStartMs).coerceAtLeast(1L)
                        var currentKbps = _screenState.value.bandwidthKbps
                        if (elapsedBw >= 1000L) {
                            currentKbps = ((bwWindowBytes * 8L) / elapsedBw).toInt()
                            bwWindowBytes = 0L
                            bwWindowStartMs = now
                        }

                        val instantFps = if (lastFrameTimeMs > 0L) {
                            1000f / (now - lastFrameTimeMs).coerceAtLeast(1L)
                        } else {
                            0f
                        }
                        lastFrameTimeMs = now
                        val prevFps = _screenState.value.fps
                        val smoothedFps = if (prevFps <= 0f) instantFps else prevFps * 0.7f + instantFps * 0.3f

                        if (frame.unchanged) {
                            skippedCount++
                            _screenState.update {
                                it.copy(
                                    monitorX = frame.monitorX,
                                    monitorY = frame.monitorY,
                                    screenWidth = if (frame.screenWidth > 0) frame.screenWidth else it.screenWidth,
                                    screenHeight = if (frame.screenHeight > 0) frame.screenHeight else it.screenHeight,
                                    cursorX = frame.cursorX,
                                    cursorY = frame.cursorY,
                                    fps = smoothedFps,
                                    bandwidthKbps = currentKbps,
                                    lastLatencyMs = frame.latencyMs,
                                    skippedFrames = skippedCount,
                                    activeJpegQuality = targetQ,
                                    activeScale = targetS,
                                    isStreaming = true,
                                    errorMessage = null,
                                    isAgentOutdated = false,
                                    isTlsMismatch = false,
                                )
                            }
                            delay(55L) // Idle screen saves CPU/battery cleanly
                        } else {
                            _screenState.update {
                                it.copy(
                                    bitmap = frame.bitmap ?: it.bitmap,
                                    monitorX = frame.monitorX,
                                    monitorY = frame.monitorY,
                                    screenWidth = frame.screenWidth,
                                    screenHeight = frame.screenHeight,
                                    cursorX = frame.cursorX,
                                    cursorY = frame.cursorY,
                                    fps = smoothedFps,
                                    bandwidthKbps = currentKbps,
                                    lastFrameKb = (frame.bytesSize / 1024).coerceAtLeast(1),
                                    lastLatencyMs = frame.latencyMs,
                                    skippedFrames = skippedCount,
                                    activeJpegQuality = targetQ,
                                    activeScale = targetS,
                                    isStreaming = true,
                                    errorMessage = null,
                                    isAgentOutdated = false,
                                    isTlsMismatch = false,
                                )
                            }
                            _session.update {
                                it.copy(
                                    hostId = currentHost.id,
                                    connectionState = ConnectionStateLabel.ONLINE_VERIFIED,
                                    lastLatencyMs = frame.latencyMs,
                                    lastFeedback = "Live · ${frame.screenWidth}×${frame.screenHeight} · ${frame.latencyMs}ms",
                                    lastFeedbackIsError = false,
                                    tlsMismatchDetail = null,
                                )
                            }
                            delay(16L)
                        }
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        val isTls = err is TlsFingerprintMismatchException ||
                            err.cause is TlsFingerprintMismatchException
                        val httpCode = (err as? ScreenHttpException)?.statusCode
                        val isOutdated = httpCode == 404
                        val isUnauthorized = httpCode == 401
                        val message = when {
                            isTls -> (err.cause as? TlsFingerprintMismatchException)?.message
                                ?: err.message
                                ?: "TLS certificate fingerprint mismatch."
                            isOutdated -> "Your PC agent doesn't support live screen streaming yet. Rebuild & re-run LanDeckAgent.exe from the updated windows-agent folder."
                            isUnauthorized -> "Auth token rejected by ${currentHost.name}. Re-pair this PC."
                            else -> err.localizedMessage ?: "Screen stream unreachable."
                        }
                        if (isTls) {
                            logEvent(currentHost.name, "TLS_REJECT", message, isWarning = true)
                        }
                        _screenState.update {
                            it.copy(
                                fps = 0f,
                                isStreaming = !(isTls || isOutdated || isUnauthorized),
                                errorMessage = message,
                                isAgentOutdated = isOutdated,
                                isTlsMismatch = isTls,
                            )
                        }
                        _session.update {
                            it.copy(
                                hostId = currentHost.id,
                                connectionState = if (isTls) {
                                    ConnectionStateLabel.TLS_MISMATCH
                                } else {
                                    ConnectionStateLabel.OFFLINE
                                },
                                lastFeedback = message,
                                lastFeedbackIsError = true,
                                tlsMismatchDetail = if (isTls) message else null,
                            )
                        }
                        if (isTls || isOutdated || isUnauthorized) {
                            continueLoop = false
                        } else {
                            delay(800L)
                        }
                    },
                )
                if (!continueLoop) break
            }
        }
    }

    fun stopScreenStream() {
        screenStreamJob?.cancel()
        screenStreamJob = null
        _screenState.update { it.copy(isStreaming = false, fps = 0f) }
    }

    fun toggleScreenPause() {
        val paused = !_screenState.value.isPaused
        _screenState.update { it.copy(isPaused = paused, fps = if (paused) 0f else it.fps) }
    }

    fun setScreenQuality(quality: ScreenQuality) {
        _screenState.update { it.copy(quality = quality) }
    }

    fun reconnectScreenStream() {
        stopScreenStream()
        _screenState.update { it.copy(errorMessage = null, isAgentOutdated = false, isTlsMismatch = false) }
        startScreenStream()
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        dispatchToActiveHost(
            "/api/v1/keyboard/text",
            JSONObject().put("text", text),
            auditLabel = "Sent ${text.length}-char text input",
        )
    }

    fun sendKeyCombo(keys: List<String>) {
        if (keys.isEmpty()) return
        val arr = JSONArray()
        keys.forEach { arr.put(it) }
        dispatchToActiveHost(
            "/api/v1/keyboard/key",
            JSONObject().put("keys", arr),
            auditLabel = "Keys: ${keys.joinToString("+")}",
        )
    }

    fun sendMediaAction(action: String) {
        dispatchToActiveHost(
            "/api/v1/media",
            JSONObject().put("action", action),
            auditLabel = "Media: $action",
        )
    }

    fun sendPowerAction(action: String) {
        dispatchToActiveHost(
            "/api/v1/power",
            JSONObject().put("action", action),
            auditLabel = "Power action: $action",
        )
    }

    fun runMacro(macro: MacroActionEntity) {
        val keys = macro.payloadValue.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        sendKeyCombo(keys)
    }

    fun addMacro(label: String, keyComboCsv: String, iconKey: String = "terminal") {
        val cleanLabel = label.trim()
        val cleanCombo = keyComboCsv.trim().lowercase()
        if (cleanLabel.isEmpty() || cleanCombo.isEmpty()) return
        viewModelScope.launch {
            macroDao.insert(
                MacroActionEntity(
                    label = cleanLabel,
                    category = "SHORTCUT",
                    payloadType = "KEY_COMBO",
                    payloadValue = cleanCombo,
                    iconKey = iconKey,
                    sortOrder = (macros.value.size + 1),
                )
            )
            _snackbarMessage.value = "Added macro '$cleanLabel'"
        }
    }

    fun deleteMacro(macro: MacroActionEntity) {
        viewModelScope.launch {
            macroDao.deleteById(macro.id)
        }
    }

    // --- Preferences ---
    fun setTrackpadSensitivity(value: Float) = viewModelScope.launch {
        prefsRepo.setTrackpadSensitivity(value)
    }

    fun setScrollSensitivity(value: Float) = viewModelScope.launch {
        prefsRepo.setScrollSensitivity(value)
    }

    fun setNaturalScrolling(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setNaturalScrolling(enabled)
    }

    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setHapticsEnabled(enabled)
    }

    fun setKeepScreenAwake(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setKeepScreenAwake(enabled)
    }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setDarkTheme(enabled)
    }

    fun clearAuditLogs() = viewModelScope.launch {
        auditDao.clearAll()
        _snackbarMessage.value = "Security log cleared"
    }

    // --- Search-Grounded NetGuide AI ---
    fun askNetGuide(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        viewModelScope.launch {
            _netGuideState.value = NetGuideState.Loading(prompt)
            try {
                val result = aiRepo.streamAnswer(prompt) { event ->
                    _netGuideState.value = NetGuideState.Streaming(
                        prompt = prompt,
                        text = event.accumulatedText,
                        sources = event.sources,
                        queries = event.searchQueries,
                    )
                }
                if (result.accumulatedText.isNotBlank()) {
                    _netGuideState.value = NetGuideState.Success(
                        prompt = prompt,
                        text = result.accumulatedText,
                        sources = result.sources,
                        queries = result.searchQueries,
                    )
                    _guideHistory.update { current ->
                        listOf(
                            NetGuideMessage(
                                id = ++messageCounter,
                                prompt = prompt,
                                answer = result.accumulatedText,
                                sources = result.sources,
                                queries = result.searchQueries,
                            )
                        ) + current
                    }
                } else {
                    _netGuideState.value = NetGuideState.Error(
                        prompt = prompt,
                        message = "No response text was returned. Please try rephrasing your question.",
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(tag, "NetGuide timed out after fallback", e)
                _netGuideState.value = NetGuideState.Error(
                    prompt = prompt,
                    message = "Search-grounded lookup timed out. Check your internet connection and try again.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(tag, "NetGuide request failed", e)
                _netGuideState.value = NetGuideState.Error(
                    prompt = prompt,
                    message = e.localizedMessage ?: "Failed to reach NetGuide. Please verify connection.",
                )
            }
        }
    }

    fun resetNetGuideState() {
        _netGuideState.value = NetGuideState.Idle
    }

    private suspend fun logEvent(
        hostName: String,
        eventType: String,
        summary: String,
        isWarning: Boolean = false,
    ) {
        auditDao.insert(
            AuditLogEntity(
                hostName = hostName,
                eventType = eventType,
                summary = summary,
                isWarning = isWarning,
            )
        )
    }
}
