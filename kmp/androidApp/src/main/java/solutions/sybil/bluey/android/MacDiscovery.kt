package solutions.sybil.bluey.android

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import solutions.sybil.bluey.shared.Packet
import solutions.sybil.bluey.shared.PairingRecord
import solutions.sybil.bluey.shared.SERVICE_TYPE
import java.net.Socket
import kotlin.concurrent.thread

internal class MacDiscovery(
    context: Context, record: PairingRecord,
    private val onStatus: (String) -> Unit, private val onPacket: (Packet) -> Unit
) : AutoCloseable {
    private val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val secret = requireNotNull(record.secretBytes())
    private val fingerprint = SecureLink.identifier(secret)
    @Volatile private var stopped = false
    @Volatile private var connecting = false
    private var link: SecureLink? = null
    private val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = onStatus("Buscando Mac en la red…")
        override fun onServiceFound(info: NsdServiceInfo) {
            if (stopped || connecting) return
            manager.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) = Unit
                override fun onServiceResolved(info: NsdServiceInfo) {
                    if (stopped || connecting) return
                    if (info.attributes["bluey-id"]?.toString(Charsets.UTF_8) != fingerprint) return
                    connecting = true
                    onStatus("Conectando con ${info.serviceName}…")
                    thread(name = "bluey-mac-link") {
                        try {
                            link = SecureLink(Socket(info.host, info.port), secret, onPacket)
                            link?.run()
                        } catch (error: Exception) {
                            if (!stopped) onStatus("Conexión interrumpida: ${error.message ?: "error"}")
                        } finally {
                            link?.close()
                            link = null
                            connecting = false
                        }
                    }
                }
            })
        }
        override fun onServiceLost(info: NsdServiceInfo) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, error: Int) = onStatus("No se pudo buscar la Mac: $error")
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
    }
    fun start() { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
    fun send(packet: Packet) = link?.send(packet)
    override fun close() {
        stopped = true
        link?.close()
        runCatching { manager.stopServiceDiscovery(listener) }
    }
}
