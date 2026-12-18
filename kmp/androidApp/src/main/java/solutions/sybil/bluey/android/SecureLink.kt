package solutions.sybil.bluey.android

import android.util.Base64
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import solutions.sybil.bluey.shared.Packet
import solutions.sybil.bluey.shared.SecureRecord
import solutions.sybil.bluey.shared.blueyJson
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Compatible with Shared/SecurePairing.swift: HMAC, HKDF and ordered AES-GCM records. */
internal class SecureLink(private val socket: Socket, private val secret: ByteArray, private val onPacket: (Packet) -> Unit) : AutoCloseable {
    private val input = BufferedInputStream(socket.getInputStream())
    private val output = BufferedOutputStream(socket.getOutputStream())
    private var sent = 0
    private var received = 0
    private lateinit var sendKey: ByteArray
    private lateinit var receiveKey: ByteArray

    fun run() {
        socket.soTimeout = 8000
        val challenge = blueyJson.parseToJsonElement(readLine()).jsonObject["challenge"]?.jsonPrimitive?.content
            ?.let { Base64.decode(it, Base64.DEFAULT) } ?: error("Missing challenge")
        require(challenge.size == 32)
        val proof = hmac(secret, "bluey-pair-v1".toByteArray() + challenge)
        writeLine("""{"proof":"${Base64.encodeToString(proof, Base64.NO_WRAP)}"}""")
        sendKey = hkdf(secret, challenge, "bluey-v1-phone-to-mac")
        receiveKey = hkdf(secret, challenge, "bluey-v1-mac-to-phone")
        val paired = receive()
        check(paired.command == "paired") { "Mac rejected pairing" }
        onPacket(paired)
        socket.soTimeout = 0
        send(Packet(hello = android.os.Build.MODEL))
        send(Packet(command = "focusSync"))
        while (!socket.isClosed) onPacket(receive())
    }

    @Synchronized fun send(packet: Packet) {
        if (!::sendKey.isInitialized) return
        val plaintext = blueyJson.encodeToString(SecureRecord(sent++, packet)).toByteArray()
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(sendKey, "AES"), GCMParameterSpec(128, nonce))
        writeLine(Base64.encodeToString(nonce + cipher.doFinal(plaintext), Base64.NO_WRAP))
    }

    private fun receive(): Packet {
        val combined = Base64.decode(readLine(), Base64.DEFAULT)
        require(combined.size >= 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(receiveKey, "AES"), GCMParameterSpec(128, combined.copyOfRange(0, 12)))
        val record = blueyJson.decodeFromString<SecureRecord>(cipher.doFinal(combined.copyOfRange(12, combined.size)).decodeToString())
        check(record.sequence == received++) { "Out-of-order record" }
        return record.packet
    }

    private fun readLine(): String {
        val bytes = java.io.ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) error("Mac disconnected")
            if (b == 10) return bytes.toString(Charsets.UTF_8.name())
            check(bytes.size() < 16 * 1024 * 1024) { "Oversized record" }
            bytes.write(b)
        }
    }
    private fun writeLine(line: String) {
        output.write(line.toByteArray(Charsets.UTF_8))
        output.write(10)
        output.flush()
    }
    override fun close() = socket.close()

    companion object {
        fun identifier(secret: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(secret)
            .take(12).joinToString("") { "%02x".format(it) }
        private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
        private fun hkdf(secret: ByteArray, salt: ByteArray, info: String): ByteArray =
            hmac(hmac(salt, secret), info.toByteArray() + byteArrayOf(1))
    }
}
