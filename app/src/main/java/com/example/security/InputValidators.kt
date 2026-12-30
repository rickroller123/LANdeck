package com.example.security

object InputValidators {
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )
    private val HOSTNAME_REGEX = Regex(
        "^(?=.{1,253}$)([a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)*[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$"
    )
    private val MAC_REGEX = Regex("^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$")
    private val SHA256_HEX_REGEX = Regex("^[0-9A-Fa-f]{64}$")

    fun isValidHost(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.isNotEmpty() && (IPV4_REGEX.matches(trimmed) || HOSTNAME_REGEX.matches(trimmed))
    }

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun isValidMac(value: String): Boolean = value.trim().isEmpty() || MAC_REGEX.matches(value.trim())

    fun normalizeMac(value: String): String {
        val clean = value.trim().replace("-", ":").uppercase()
        return clean
    }

    fun normalizeFingerprint(value: String): String {
        return value.trim()
            .removePrefix("SHA256:")
            .removePrefix("SHA-256:")
            .replace(":", "")
            .replace(" ", "")
            .uppercase()
    }

    fun isValidSha256Fingerprint(value: String): Boolean {
        return SHA256_HEX_REGEX.matches(normalizeFingerprint(value))
    }

    fun formatFingerprintColon(rawHex: String): String {
        val clean = normalizeFingerprint(rawHex)
        return clean.chunked(2).joinToString(":")
    }

    fun shortFingerprint(rawHex: String): String {
        val clean = normalizeFingerprint(rawHex)
        if (clean.length < 12) return clean
        return "${clean.take(4)}:${clean.substring(4, 8)}…${clean.takeLast(4)}"
    }

    fun isSafeUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    fun parseMacBytes(mac: String): ByteArray {
        val normalized = normalizeMac(mac)
        require(MAC_REGEX.matches(normalized)) { "Invalid MAC address format (expected AA:BB:CC:DD:EE:FF)" }
        return normalized.split(":").map { it.toInt(16).toByte() }.toByteArray()
    }
}
