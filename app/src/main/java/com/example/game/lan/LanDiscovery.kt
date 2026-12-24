package com.example.game.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap

/**
 * 100% offline LAN/Wi-Fi/Hotspot host discovery combining Android NSD (mDNS)
 * with UDP broadcast ping/pong fallback so devices on Android Hotspots find each other reliably.
 */
class LanDiscovery(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val nsdManager: NsdManager? =
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var hostUdpResponderJob: Job? = null
    private var hostUdpSocket: DatagramSocket? = null
    private var scanJob: Job? = null
    private var scanUdpSocket: DatagramSocket? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val discoveredMap = ConcurrentHashMap<String, LanDiscoveredHost>()

    fun startNetworkMonitoring(onChanged: (isAvailable: Boolean, ips: List<String>) -> Unit) {
        stopNetworkMonitoring()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onChanged(isWifiOrHotspotLikelyActive(), getLocalLanIpv4Addresses())
            }

            override fun onLost(network: Network) {
                val ips = getLocalLanIpv4Addresses()
                onChanged(ips.isNotEmpty() || isWifiOrHotspotLikelyActive(), ips)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                onChanged(isWifiOrHotspotLikelyActive(), getLocalLanIpv4Addresses())
            }
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, cb)
            networkCallback = cb
        }
    }

    fun stopNetworkMonitoring() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        runCatching { cm?.unregisterNetworkCallback(cb) }
    }

    fun getLocalLanIpv4Addresses(): List<String> {
        val prioritized = mutableListOf<Pair<Int, String>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                val priority = when {
                    name.startsWith("ap") || name.startsWith("swlan") || name.contains("tether") -> 0
                    name.startsWith("wlan") || name.startsWith("wifi") -> 1
                    name.startsWith("p2p") -> 2
                    name.startsWith("eth") -> 3
                    else -> 4
                }
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (LanProtocol.isPrivateLanIpv4(ip)) {
                            prioritized.add(priority to ip)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Best-effort enumeration.
        }
        return prioritized.sortedBy { it.first }.map { it.second }.distinct()
    }

    fun isWifiOrHotspotLikelyActive(): Boolean {
        if (getLocalLanIpv4Addresses().isNotEmpty()) return true
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun startHostAdvertising(
        roomProvider: () -> LanRoomSnapshot?,
        hostNameProvider: () -> String
    ) {
        stopHostAdvertising()
        acquireMulticastLock()

        // 1) NSD (mDNS) registration
        val room = roomProvider()
        if (room != null && nsdManager != null) {
            try {
                val info = NsdServiceInfo().apply {
                    serviceName = "${LanConstants.NSD_SERVICE_PREFIX}${room.roomCode}"
                    serviceType = LanConstants.NSD_SERVICE_TYPE
                    port = room.hostPort
                }
                val listener = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
                    override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                    override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                }
                registrationListener = listener
                nsdManager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (_: Exception) {
                // UDP fallback below handles Hotspot & restricted mDNS cases.
            }
        }

        // 2) UDP broadcast responder
        hostUdpResponderJob = scope.launch(Dispatchers.IO) {
            try {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 1500
                    bind(InetSocketAddress(LanConstants.LAN_DISCOVERY_PORT))
                }
                hostUdpSocket = sock
                val buf = ByteArray(LanConstants.MAX_UDP_BYTES)
                while (isActive && !sock.isClosed) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        sock.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val json = LanProtocol.parseSafe(text, LanConstants.MAX_UDP_BYTES) ?: continue
                        if (json.optString("t") != LanProtocol.Type.DISCOVER_PING) continue
                        val activeRoom = roomProvider() ?: continue
                        if (activeRoom.roomCode.isBlank()) continue
                        val pong = LanProtocol.encodeDiscoverPong(activeRoom, hostNameProvider())
                            .toString()
                            .toByteArray(Charsets.UTF_8)
                        if (LanProtocol.isWithinUdpMtu(pong.size)) {
                            sock.send(DatagramPacket(pong, pong.size, packet.address, packet.port))
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        // Continue loop cleanly to check isActive.
                    } catch (_: Exception) {
                        // Ignore malformed single datagram.
                    }
                }
            } catch (_: Exception) {
                // Port unavailable or closed during shutdown.
            } finally {
                runCatching { hostUdpSocket?.close() }
                hostUdpSocket = null
            }
        }
    }

    fun stopHostAdvertising() {
        hostUdpResponderJob?.cancel()
        hostUdpResponderJob = null
        runCatching { hostUdpSocket?.close() }
        hostUdpSocket = null
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        releaseMulticastLock()
    }

    fun startScanning(onHostsChanged: (List<LanDiscoveredHost>) -> Unit) {
        stopScanning()
        discoveredMap.clear()
        onHostsChanged(emptyList())
        acquireMulticastLock()

        // 1) NSD discovery
        if (nsdManager != null) {
            try {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    override fun onServiceLost(service: NsdServiceInfo) = Unit

                    override fun onServiceFound(service: NsdServiceInfo) {
                        if (!service.serviceName.startsWith(LanConstants.NSD_SERVICE_PREFIX)) return
                        runCatching {
                            @Suppress("DEPRECATION")
                            nsdManager.resolveService(
                                service,
                                object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                                    override fun onServiceResolved(info: NsdServiceInfo) {
                                        @Suppress("DEPRECATION")
                                        val ip = info.host?.hostAddress ?: return
                                        if (!LanProtocol.isValidIpv4(ip)) return
                                        val rawCode = info.serviceName.removePrefix(LanConstants.NSD_SERVICE_PREFIX)
                                        val code = LanProtocol.normalizeRoomCode(rawCode)
                                        if (!LanProtocol.isValidRoomCode(code)) return
                                        val key = "$ip:$code"
                                        if (!discoveredMap.containsKey(key)) {
                                            discoveredMap[key] = LanDiscoveredHost(
                                                roomCode = code,
                                                hostName = "میزبان $code",
                                                hostIp = ip,
                                                tcpPort = info.port.takeIf { it in 1024..65535 }
                                                    ?: LanConstants.LAN_TCP_PORT,
                                                matchMode = LanMatchMode.COOP,
                                                playerCount = 1,
                                                maxPlayers = LanConstants.LAN_MAX_PLAYERS,
                                                lastSeenMs = System.currentTimeMillis()
                                            )
                                            onHostsChanged(sortedHosts())
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                discoveryListener = listener
                nsdManager.discoverServices(
                    LanConstants.NSD_SERVICE_TYPE,
                    NsdManager.PROTOCOL_DNS_SD,
                    listener
                )
            } catch (_: Exception) {
                // UDP scan below remains active.
            }
        }

        // 2) UDP broadcast scanner + response reader + stale host pruner
        scanJob = scope.launch(Dispatchers.IO) {
            try {
                val sock = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 700
                }
                scanUdpSocket = sock
                val pingBytes = LanProtocol.base(LanProtocol.Type.DISCOVER_PING)
                    .toString()
                    .toByteArray(Charsets.UTF_8)
                val buf = ByteArray(LanConstants.MAX_UDP_BYTES)
                var lastPingAt = 0L

                while (isActive && !sock.isClosed) {
                    val now = System.currentTimeMillis()
                    if (now - lastPingAt >= 1800L) {
                        lastPingAt = now
                        val targets = collectBroadcastAddresses()
                        for (addr in targets) {
                            runCatching {
                                sock.send(
                                    DatagramPacket(
                                        pingBytes,
                                        pingBytes.size,
                                        addr,
                                        LanConstants.LAN_DISCOVERY_PORT
                                    )
                                )
                            }
                        }
                        // Prune stale hosts
                        val before = discoveredMap.size
                        discoveredMap.entries.removeIf {
                            now - it.value.lastSeenMs > LanConstants.DISCOVERY_TIMEOUT_MS
                        }
                        if (discoveredMap.size != before) {
                            onHostsChanged(sortedHosts())
                        }
                    }

                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        sock.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val json = LanProtocol.parseSafe(text, LanConstants.MAX_UDP_BYTES) ?: continue
                        if (json.optString("t") != LanProtocol.Type.DISCOVER_PONG) continue
                        val fallbackIp = packet.address?.hostAddress ?: continue
                        val host = LanProtocol.decodeDiscoverPong(json, fallbackIp) ?: continue
                        val key = "${host.hostIp}:${host.roomCode}"
                        discoveredMap[key] = host
                        onHostsChanged(sortedHosts())
                    } catch (_: java.net.SocketTimeoutException) {
                        // Next loop sends ping / checks isActive.
                    } catch (_: Exception) {
                        // Ignore invalid packet.
                    }
                }
            } catch (_: Exception) {
                // Socket closed.
            } finally {
                runCatching { scanUdpSocket?.close() }
                scanUdpSocket = null
            }
        }
    }

    fun stopScanning() {
        scanJob?.cancel()
        scanJob = null
        runCatching { scanUdpSocket?.close() }
        scanUdpSocket = null
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        releaseMulticastLock()
    }

    fun release() {
        stopNetworkMonitoring()
        stopScanning()
        stopHostAdvertising()
    }

    private fun sortedHosts(): List<LanDiscoveredHost> =
        discoveredMap.values.sortedByDescending { it.lastSeenMs }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val result = LinkedHashSet<InetAddress>()
        runCatching { result.add(InetAddress.getByName("255.255.255.255")) }
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (ia in iface.interfaceAddresses) {
                    val bcast = ia.broadcast
                    if (bcast is Inet4Address) {
                        result.add(bcast)
                    } else if (ia.address is Inet4Address) {
                        val raw = ia.address.address
                        if (raw.size == 4) {
                            val subnet = byteArrayOf(raw[0], raw[1], raw[2], 255.toByte())
                            runCatching { result.add(InetAddress.getByAddress(subnet)) }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // 255.255.255.255 already added above.
        }
        // Common Android Hotspot gateway subnet fallback
        runCatching { result.add(InetAddress.getByName("192.168.43.255")) }
        runCatching { result.add(InetAddress.getByName("192.168.137.255")) }
        return result.toList()
    }

    private fun acquireMulticastLock() {
        try {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("redline_lan_lock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        } catch (_: Exception) {
            // Optional lock; UDP unicast/broadcast still attempted.
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }
}
