package solutions.sybil.bluey.shared

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProtocolTest {
    @Test @OptIn(ExperimentalEncodingApi::class)
    fun qrAndPacketMatchMacShape() {
        val qr = "bluey-pair:" + Base64.encode("""{"version":1,"service":"My Mac","secret":"${Base64.encode(ByteArray(32))}"}""".encodeToByteArray())
        assertEquals("My Mac", PairingRecord.parseQr(qr)?.service)
        assertNull(PairingRecord.parseQr("bluey-pair:bad"))
        val packet = blueyJson.decodeFromString<Packet>("""{"face":{"gazeX":0.2,"gazeY":-0.1,"mood":"happy","talk":0},"future":true}""")
        assertEquals("happy", packet.face?.mood)
        assertEquals("focusSync", blueyJson.decodeFromString<Packet>(blueyJson.encodeToString(Packet(command = "focusSync"))).command)
    }
}
