package solutions.sybil.bluey.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

const val SERVICE_TYPE = "_googly._tcp."
val blueyJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
private const val QR_PREFIX = "bluey-pair:"

@Serializable
data class PairingRecord(val version: Int = 1, val service: String, val secret: String) {
    @OptIn(ExperimentalEncodingApi::class)
    fun secretBytes(): ByteArray? = runCatching { Base64.decode(secret) }.getOrNull()?.takeIf { it.size == 32 }
    companion object {
        @OptIn(ExperimentalEncodingApi::class)
        fun parseQr(text: String): PairingRecord? {
            if (!text.startsWith(QR_PREFIX) || text.length >= 2048) return null
            return runCatching {
                blueyJson.decodeFromString<PairingRecord>(Base64.decode(text.removePrefix(QR_PREFIX)).decodeToString())
            }.getOrNull()?.takeIf { it.version == 1 && it.service.isNotBlank() && it.secretBytes() != null }
        }
    }
}

@Serializable
data class FaceState(val gazeX: Double = 0.0, val gazeY: Double = 0.0,
                     val mood: String = "listening", val talk: Double = 0.0)

// Field names and wire shape match Shared/GooglyLink.swift.
@Serializable
data class Packet(val face: FaceState? = null, val hello: String? = null,
                  val volume: Double? = null, val command: String? = null,
                  val audio: String? = null, val speech: Int? = null,
                  val callID: String? = null, val tool: String? = null,
                  val text: String? = null, val image: String? = null)

@Serializable
data class SecureRecord(val sequence: Int, val packet: Packet)
