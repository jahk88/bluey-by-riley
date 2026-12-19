package solutions.sybil.bluey.android

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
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
    private var hasPairing by mutableStateOf(false)
    private var connected by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        pairing = PairingStore(this)
        pairing.load()?.let { hasPairing = true; connect(it) }
        setContent {
            MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
                var menuOpen by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    BlueyFace(face, Modifier.fillMaxSize())
                    if (!hasPairing) {
                        Button(onClick = ::scan, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)) {
                            Text("Vincular Mac")
                        }
                    }
                    Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp)) {
                        Box(
                            Modifier.size(42.dp).background(Color.White.copy(alpha = 0.08f), CircleShape)
                                .clickable { menuOpen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⋮", color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(status) }, onClick = { })
                            if (message.isNotBlank()) {
                                DropdownMenuItem(text = { Text(message) }, onClick = { })
                            }
                            DropdownMenuItem(
                                text = { Text(if (hasPairing) "Vincular otra Mac" else "Vincular Mac") },
                                onClick = { menuOpen = false; scan() }
                            )
                            if (connected) DropdownMenuItem(
                                text = { Text("Actualizar") },
                                onClick = { menuOpen = false; discovery?.send(Packet(command = "focusSync")) }
                            )
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }
    private fun scan() {
        GmsBarcodeScanning.getClient(this).startScan()
            .addOnSuccessListener { barcode ->
                val record = barcode.rawValue?.let(PairingRecord::parseQr)
                if (record == null) status = "Este QR no corresponde a Bluey"
                else runCatching { pairing.save(record); hasPairing = true; connect(record) }
                    .onFailure { status = "No se pudo guardar el vínculo: ${it.message}" }
            }
            .addOnFailureListener { status = "No se pudo escanear: ${it.message}" }
    }
    private fun connect(record: PairingRecord) {
        discovery?.close()
        connected = false
        message = ""
        discovery = MacDiscovery(this, record,
            onStatus = { runOnUiThread { status = it; connected = false } },
            onPacket = { packet ->
                runOnUiThread {
                    packet.face?.let { face = it }
                    if (packet.command == "paired") { status = "Conectado a la Mac"; connected = true }
                    if (packet.command == "focusState") message = "Sesión de enfoque sincronizada"
                    if (packet.command == "focusChirp") message = packet.text.orEmpty()
                    if (packet.command == "sleep") face = FaceState(mood = "sleepy")
                }
            }).also { it.start() }
    }
    override fun onDestroy() { discovery?.close(); super.onDestroy() }
}

