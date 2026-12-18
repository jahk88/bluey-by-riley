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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
                Column(
                    Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column {
                        Text(status, color = Color.White, fontSize = 16.sp)
                        if (message.isNotBlank()) Text(message, color = Color(0xFFA9BCFF), fontSize = 13.sp)
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val width = minOf(maxWidth, maxHeight * (844f / 390f))
                        BlueyFace(face, Modifier.width(width).aspectRatio(844f / 390f))
                    }
                    Row(
                        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = ::scan) { Text(if (paired) "Vincular otra Mac" else "Vincular Mac") }
                        if (paired) {
                            Spacer(Modifier.width(12.dp))
                            Button(onClick = { discovery?.send(Packet(command = "focusSync")) }) { Text("Actualizar") }
                        }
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
        paired = false
        message = ""
        discovery = MacDiscovery(this, record,
            onStatus = { runOnUiThread { status = it; paired = false } },
            onPacket = { packet ->
                runOnUiThread {
                    packet.face?.let { face = it }
                    if (packet.command == "paired") { status = "Conectado a la Mac"; paired = true }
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
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF6C86F5), Color(0xFF4254D6), Color(0xFF2B2F8F))),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * .25f)
        )
        drawCircle(Color(0xFF6C86F5), radius = h * .38f, center = Offset(w * .5f, h * .67f))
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
