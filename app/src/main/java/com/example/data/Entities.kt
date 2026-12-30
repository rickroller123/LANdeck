package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PcOsType(val label: String) {
    WINDOWS("Windows"),
    MACOS("macOS"),
    LINUX("Linux"),
    UNKNOWN("PC"),
}

enum class ConnectionStateLabel {
    ONLINE_VERIFIED,
    OFFLINE,
    TLS_MISMATCH,
    UNPAIRED,
}

@Entity(tableName = "pc_hosts")
data class PcHostEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val hostAddress: String,
    val port: Int = 8443,
    val macAddress: String = "",
    val broadcastAddress: String = "255.255.255.255",
    val wolPort: Int = 9,
    val osType: String = PcOsType.UNKNOWN.name,
    val pinnedCertSha256: String,
    val encryptedTokenBase64: String,
    val tokenIvBase64: String,
    val lastConnectedEpochMs: Long? = null,
    val lastLatencyMs: Int? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "macro_actions")
data class MacroActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val category: String, // SHORTCUT, COMMAND, MEDIA
    val payloadType: String, // KEY_COMBO, COMMAND
    val payloadValue: String,
    val iconKey: String, // terminal, lock, desktop, browser, screenshot, audio, code, folder
    val sortOrder: Int = 0,
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hostName: String,
    val eventType: String, // PAIR, CONNECT, WOL, COMMAND, TLS_REJECT, ERROR, DELETE
    val summary: String,
    val isWarning: Boolean = false,
    val timestampEpochMs: Long = System.currentTimeMillis(),
)
