package com.example.network

import com.example.security.InputValidators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WakeOnLanSender {
    suspend fun sendMagicPacket(
        macAddress: String,
        broadcastAddress: String = "255.255.255.255",
        port: Int = 9,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val macBytes = InputValidators.parseMacBytes(macAddress)
            require(InputValidators.isValidPort(port)) { "Invalid WoL port: $port" }
            val safeBroadcast = broadcastAddress.trim().ifEmpty { "255.255.255.255" }
            require(InputValidators.isValidHost(safeBroadcast)) { "Invalid broadcast address" }

            // IEEE 802.3 Magic Packet: 6 bytes of 0xFF followed by 16 repetitions of the 6-byte MAC
            val payload = ByteArray(6 + 16 * macBytes.size)
            for (i in 0 until 6) payload[i] = 0xFF.toByte()
            for (i in 0 until 16) {
                System.arraycopy(macBytes, 0, payload, 6 + i * macBytes.size, macBytes.size)
            }

            val targets = linkedSetOf(safeBroadcast, "255.255.255.255")
            DatagramSocket().use { socket ->
                socket.broadcast = true
                for (target in targets) {
                    val address = InetAddress.getByName(target)
                    val packet = DatagramPacket(payload, payload.size, address, port)
                    socket.send(packet)
                }
            }
            "Magic packet sent to ${InputValidators.normalizeMac(macAddress)} ($safeBroadcast:$port)"
        }
    }
}
