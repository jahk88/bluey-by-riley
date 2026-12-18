package solutions.sybil.bluey.android

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import solutions.sybil.bluey.shared.FaceState
import solutions.sybil.bluey.shared.Packet
import solutions.sybil.bluey.shared.PairingRecord

class MainActivity : ComponentActivity() {
    private var discovery: MacDiscovery? = null
    private lateinit var pairing: PairingStore
    private var face by mutableStateOf(FaceState())
    private var status by mutableStateOf("Escaneá el QR de la Mac")
    private var message by mutableStateOf("")
    private var paired by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pairing = PairingStore(this)
        pairing.load()?.let { connect(it) }
        setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFF0D1229))) {
                    BlueyFace(face, Modifier.fillMaxSize().padding(22.dp))
                    Column(Modifier.align(Alignment.TopStart).padding(16.dp)) {
                        Text(status, color = Color.White)
                        if (message.isNotBlank()) Text(message, color = Color.White)
                    }
                    Row(Modifier.align(Alignment.BottomStart).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = ::scan) { Text(if (paired) "Vincular otra Mac" else "Vincular Mac") }
                        if (paired) Button(onClick = { discovery?.send(Packet(command = "focusSync")) }) { Text("Actualizar") }
                    }
                }
            }
        }
    }
    private fun scan() {
        GmsBarcodeScanning.getClient(this).startScan()
            .addOnSuccessListener { barcode ->
                val record = barcode.rawValue?.let(PairingRecord::parseQr)
                if (record == null) status = "Este QR no corresponde a Bluey"
                else runCatching { pairing.save(record); connect(record) }
                    .onFailure { status = "No se pudo guardar el vínculo: ${it.message}" }
            }
            .addOnFailureListener { status = "No se pudo escanear: ${it.message}" }
    }
    private fun connect(record: PairingRecord) {
        discovery?.close()
        paired = true
        message = ""
        discovery = MacDiscovery(this, record,
            onStatus = { runOnUiThread { status = it } },
            onPacket = { packet ->
                runOnUiThread {
                    packet.face?.let { face = it }
                    if (packet.command == "paired") status = "Conectado a la Mac"
                    if (packet.command == "focusState") message = "Sesión de enfoque sincronizada"
                    if (packet.command == "focusChirp") message = packet.text.orEmpty()
                    if (packet.command == "sleep") face = FaceState(mood = "sleepy")
                }
            }).also { it.start() }
    }
    override fun onDestroy() { discovery?.close(); super.onDestroy() }
}

@Composable
private fun BlueyFace(face: FaceState, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRoundRect(Color(0xFF3459D6), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * .28f))
        drawCircle(Color(0xFF6387EF), radius = h * .38f, center = Offset(w * .5f, h * .65f))
        drawEye(Offset(w * .36f, h * .43f), h, face)
        drawEye(Offset(w * .64f, h * .43f), h, face)
    }
}
private fun DrawScope.drawEye(center: Offset, height: Float, face: FaceState) {
    val radius = height * .18f
    drawCircle(Color.White, radius, center)
    val dx = face.gazeX.coerceIn(-1.0, 1.0).toFloat() * radius * .35f
    val dy = face.gazeY.coerceIn(-1.0, 1.0).toFloat() * radius * .35f
    drawCircle(Color(0xFF11182E), radius * .31f, Offset(center.x + dx, center.y + dy))
    drawCircle(Color.White, radius * .08f, Offset(center.x + dx - radius * .1f, center.y + dy - radius * .1f))
}
