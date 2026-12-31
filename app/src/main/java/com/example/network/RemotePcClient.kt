package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.security.InputValidators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class InspectedCertificate(
    val sha256Hex: String,
    val subject: String,
    val issuer: String,
    val validUntil: String,
)

data class PcLiveStatus(
    val hostname: String,
    val osName: String,
    val cpuPercent: Int?,
    val ramPercent: Int?,
    val volumePercent: Int?,
    val latencyMs: Int,
)

data class CommandResult(
    val success: Boolean,
    val endpoint: String,
    val statusCode: Int?,
    val latencyMs: Int,
    val message: String,
    val isTlsMismatch: Boolean = false,
)

data class RemoteMonitor(
    val index: Int,
    val name: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val primary: Boolean,
)

data class ScreenFrame(
    val bitmap: Bitmap?,
    val unchanged: Boolean,
    val etag: String,
    val monitorIndex: Int,
    val monitorX: Int,
    val monitorY: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val cursorX: Int,
    val cursorY: Int,
    val bytesSize: Int,
    val latencyMs: Int,
)

class ScreenHttpException(val statusCode: Int, override val message: String) : IOException(message)

class TlsFingerprintMismatchException(
    val expectedHex: String,
    val actualHex: String,
) : CertificateException(
    "TLS certificate fingerprint mismatch! Expected ${InputValidators.shortFingerprint(expectedHex)}, " +
        "got ${InputValidators.shortFingerprint(actualHex)}. Connection aborted."
)

/**
 * Strict TLS 1.2+/1.3 remote PC control client with TOFU X.509 SHA-256 certificate pinning.
 * Cleartext HTTP is never used.
 */
object RemotePcClient {
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val clientCache = ConcurrentHashMap<String, OkHttpClient>()

    private fun sha256Hex(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = InputValidators.normalizeFingerprint(hex)
        return clean.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    private fun buildPinnedClient(pinnedSha256Hex: String): OkHttpClient {
        val normalized = InputValidators.normalizeFingerprint(pinnedSha256Hex)
        return clientCache.getOrPut(normalized) {
            val expectedBytes = hexToBytes(normalized)
            val trustManager = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    val leaf = chain?.firstOrNull()
                        ?: throw CertificateException("Server presented no TLS certificate.")
                    val actualBytes = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                    if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
                        throw TlsFingerprintMismatchException(
                            expectedHex = normalized,
                            actualHex = sha256Hex(leaf),
                        )
                    }
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
            }
            OkHttpClient.Builder()
                .sslSocketFactory(sslContext.socketFactory, trustManager)
                // Verification is strictly bound to the pinned leaf certificate SHA-256 fingerprint.
                .hostnameVerifier { _, _ -> true }
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .writeTimeout(4, TimeUnit.SECONDS)
                .build()
        }
    }

    /**
     * Explicit TOFU inspection handshake: opens a TLS socket, grabs the leaf certificate,
     * and returns its SHA-256 fingerprint so the user can visually verify it before pinning.
     */
    suspend fun inspectCertificate(host: String, port: Int): Result<InspectedCertificate> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(InputValidators.isValidHost(host)) { "Invalid host address or hostname." }
                require(InputValidators.isValidPort(port)) { "Port must be between 1 and 65535." }

                var capturedCert: X509Certificate? = null
                val captureTrustManager = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                        capturedCert = chain?.firstOrNull()
                    }
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, arrayOf<TrustManager>(captureTrustManager), SecureRandom())
                }
                val factory = sslContext.socketFactory
                (factory.createSocket() as SSLSocket).use { socket ->
                    socket.connect(java.net.InetSocketAddress(host.trim(), port), 4000)
                    socket.soTimeout = 4000
                    socket.startHandshake()
                }
                val cert = capturedCert
                    ?: throw SSLException("Host did not present an X.509 TLS certificate.")
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                InspectedCertificate(
                    sha256Hex = sha256Hex(cert),
                    subject = cert.subjectX500Principal.name,
                    issuer = cert.issuerX500Principal.name,
                    validUntil = fmt.format(cert.notAfter),
                )
            }
        }

    suspend fun pairWithPin(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        pairingPin: String,
        deviceName: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildPinnedClient(pinnedFingerprintHex)
            val body = JSONObject().apply {
                put("pin", pairingPin.trim())
                put("device_name", deviceName)
            }.toString().toRequestBody(JSON_MEDIA_TYPE)

            val request = Request.Builder()
                .url("https://${host.trim()}:$port/api/v1/pair")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Pairing failed (HTTP ${response.code}): ${text.ifBlank { response.message }}")
                }
                val json = JSONObject(text)
                val token = json.optString("token")
                if (token.isBlank()) throw IOException("Host did not return a pairing token.")
                token
            }
        }
    }

    suspend fun fetchStatus(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        authToken: String,
    ): Result<PcLiveStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val client = buildPinnedClient(pinnedFingerprintHex)
            val request = Request.Builder()
                .url("https://${host.trim()}:$port/api/v1/status")
                .header("Authorization", "Bearer $authToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val latency = (System.currentTimeMillis() - start).toInt()
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: ${response.message}")
                }
                val json = JSONObject(text)
                PcLiveStatus(
                    hostname = json.optString("hostname", host),
                    osName = json.optString("os", "Unknown OS"),
                    cpuPercent = if (json.has("cpu")) json.optInt("cpu") else null,
                    ramPercent = if (json.has("ram")) json.optInt("ram") else null,
                    volumePercent = if (json.has("volume")) json.optInt("volume") else null,
                    latencyMs = latency,
                )
            }
        }
    }

    suspend fun fetchMonitors(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        authToken: String,
    ): Result<List<RemoteMonitor>> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildPinnedClient(pinnedFingerprintHex)
            val request = Request.Builder()
                .url("https://${host.trim()}:$port/api/v1/monitors")
                .header("Authorization", "Bearer $authToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw ScreenHttpException(response.code, "HTTP ${response.code}: ${response.message}")
                }
                val text = response.body?.string().orEmpty()
                val arr = JSONObject(text).optJSONArray("monitors") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            RemoteMonitor(
                                index = obj.optInt("index", i),
                                name = obj.optString("name", "Display ${i + 1}"),
                                x = obj.optInt("x", 0),
                                y = obj.optInt("y", 0),
                                width = obj.optInt("width", 1920),
                                height = obj.optInt("height", 1080),
                                primary = obj.optBoolean("primary", i == 0),
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun getRemoteClipboard(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        authToken: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildPinnedClient(pinnedFingerprintHex)
            val request = Request.Builder()
                .url("https://${host.trim()}:$port/api/v1/clipboard")
                .header("Authorization", "Bearer $authToken")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw ScreenHttpException(response.code, "HTTP ${response.code}: ${response.message}")
                }
                JSONObject(response.body?.string().orEmpty()).optString("text", "")
            }
        }
    }

    suspend fun setRemoteClipboard(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        authToken: String,
        text: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildPinnedClient(pinnedFingerprintHex)
            val body = JSONObject().put("text", text).toString().toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url("https://${host.trim()}:$port/api/v1/clipboard")
                .header("Authorization", "Bearer $authToken")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw ScreenHttpException(response.code, "HTTP ${response.code}: ${response.message}")
                }
            }
        }
    }

    suspend fun fetchScreenFrame(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        authToken: String,
        quality: Int = 58,
        scale: Float = 0.75f,
        monitorIndex: Int = -1,
        prevETag: String = "",
    ): Result<ScreenFrame> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val client = buildPinnedClient(pinnedFingerprintHex)
            val safeQ = quality.coerceIn(25, 92)
            val safeScale = String.format(Locale.US, "%.2f", scale.coerceIn(0.4f, 1.0f))
            val monitorParam = if (monitorIndex >= 0) "&monitor=$monitorIndex" else ""
            val reqBuilder = Request.Builder()
                .url("https://${host.trim()}:$port/api/v1/screen?q=$safeQ&scale=$safeScale$monitorParam")
                .header("Authorization", "Bearer $authToken")
            if (prevETag.isNotBlank()) {
                reqBuilder.header("If-None-Match", prevETag)
            }

            client.newCall(reqBuilder.get().build()).execute().use { response ->
                val latency = (System.currentTimeMillis() - start).toInt()
                val etag = response.header("ETag").orEmpty()
                val monIdx = response.header("X-Monitor-Index")?.toIntOrNull() ?: 0
                val monX = response.header("X-Monitor-X")?.toIntOrNull() ?: 0
                val monY = response.header("X-Monitor-Y")?.toIntOrNull() ?: 0
                val sw = response.header("X-Screen-Width")?.toIntOrNull() ?: 0
                val sh = response.header("X-Screen-Height")?.toIntOrNull() ?: 0
                val cx = response.header("X-Cursor-X")?.toIntOrNull() ?: -1
                val cy = response.header("X-Cursor-Y")?.toIntOrNull() ?: -1

                if (response.code == 304) {
                    return@use ScreenFrame(
                        bitmap = null,
                        unchanged = true,
                        etag = etag.ifBlank { prevETag },
                        monitorIndex = monIdx,
                        monitorX = monX,
                        monitorY = monY,
                        screenWidth = sw,
                        screenHeight = sh,
                        cursorX = cx,
                        cursorY = cy,
                        bytesSize = 0,
                        latencyMs = latency,
                    )
                }

                if (!response.isSuccessful) {
                    val bodyText = response.body?.string().orEmpty()
                    val detail = runCatching {
                        JSONObject(bodyText).optString("error").ifBlank { bodyText }
                    }.getOrDefault(bodyText).ifBlank { response.message }
                    throw ScreenHttpException(
                        statusCode = response.code,
                        message = "HTTP ${response.code}: $detail",
                    )
                }
                val bytes = response.body?.bytes()
                    ?: throw IOException("Empty screen frame body.")
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IOException("Failed to decode JPEG frame.")
                ScreenFrame(
                    bitmap = bitmap,
                    unchanged = false,
                    etag = etag,
                    monitorIndex = monIdx,
                    monitorX = monX,
                    monitorY = monY,
                    screenWidth = if (sw > 0) sw else bitmap.width,
                    screenHeight = if (sh > 0) sh else bitmap.height,
                    cursorX = cx,
                    cursorY = cy,
                    bytesSize = bytes.size,
                    latencyMs = latency,
                )
            }
        }
    }

    suspend fun sendCommand(
        host: String,
        port: Int,
        pinnedFingerprintHex: String,
        authToken: String,
        endpoint: String,
        payload: JSONObject,
    ): CommandResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val client = buildPinnedClient(pinnedFingerprintHex)
            val request = Request.Builder()
                .url("https://${host.trim()}:$port$endpoint")
                .header("Authorization", "Bearer $authToken")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val latency = (System.currentTimeMillis() - start).toInt()
                if (response.isSuccessful) {
                    CommandResult(
                        success = true,
                        endpoint = endpoint,
                        statusCode = response.code,
                        latencyMs = latency,
                        message = "TLS $endpoint · ${response.code} OK · ${latency}ms",
                    )
                } else {
                    CommandResult(
                        success = false,
                        endpoint = endpoint,
                        statusCode = response.code,
                        latencyMs = latency,
                        message = "Host returned HTTP ${response.code} on $endpoint",
                    )
                }
            }
        } catch (e: TlsFingerprintMismatchException) {
            CommandResult(
                success = false,
                endpoint = endpoint,
                statusCode = null,
                latencyMs = (System.currentTimeMillis() - start).toInt(),
                message = e.message ?: "TLS fingerprint mismatch.",
                isTlsMismatch = true,
            )
        } catch (e: Exception) {
            val cause = e.cause
            if (cause is TlsFingerprintMismatchException) {
                CommandResult(
                    success = false,
                    endpoint = endpoint,
                    statusCode = null,
                    latencyMs = (System.currentTimeMillis() - start).toInt(),
                    message = cause.message ?: "TLS fingerprint mismatch.",
                    isTlsMismatch = true,
                )
            } else {
                CommandResult(
                    success = false,
                    endpoint = endpoint,
                    statusCode = null,
                    latencyMs = (System.currentTimeMillis() - start).toInt(),
                    message = e.localizedMessage ?: "Connection failed.",
                )
            }
        }
    }
}
