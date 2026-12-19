package solutions.sybil.bluey.android

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import solutions.sybil.bluey.shared.Packet
import solutions.sybil.bluey.shared.PairingRecord
import solutions.sybil.bluey.shared.SERVICE_TYPE
import java.net.Socket
import java.net.InetSocketAddress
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
    @Volatile private var target: NsdServiceInfo? = null
    @Volatile private var link: SecureLink? = null
    private val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = onStatus("Buscando Mac en la red…")
        override fun onServiceFound(info: NsdServiceInfo) {
            if (stopped) return
            manager.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) = Unit
                override fun onServiceResolved(info: NsdServiceInfo) {
                    if (stopped) return
                    if (info.attributes["bluey-id"]?.toString(Charsets.UTF_8) != fingerprint) return
                    target = info
                    if (connecting) return
                    connecting = true
                    thread(name = "bluey-mac-link") {
                        try {
                            while (!stopped) {
                                val service = target
                                if (service != null) {
                                    onStatus("Conectando con ${service.serviceName}…")
                                    try {
                                        Socket().use { socket ->
                                            socket.connect(InetSocketAddress(service.host, service.port), 3000)
                                            link = SecureLink(socket, secret, onPacket)
                                            link?.run()
                                        }
                                    } catch (error: Exception) {
                                        if (!stopped) onStatus("Reconectando con la Mac…")
                                    } finally {
                                        link?.close()
                                        link = null
                                    }
                                }
                                if (!stopped) Thread.sleep(2000)
                            }
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                        } finally {
                            connecting = false
                        }
                    }
                }
            })
        }
        override fun onServiceLost(info: NsdServiceInfo) {
            if (target?.serviceName == info.serviceName) {
                target = null
                if (link == null) onStatus("Buscando Mac en la red…")
            }
        }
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
