package com.contest.net.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellSignalStrength
import android.telephony.TelephonyManager
import com.contest.net.data.NetworkInterfaceInfo
import com.contest.net.data.NetworkTransportType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap

data class NetworkState(
    val availableInterfaces: List<NetworkInterfaceInfo> = emptyList(),
    val selectedNetworkHandle: Long? = null, // null = Auto (system default)
    val defaultNetworkHandle: Long? = null
) {
    val activeInterface: NetworkInterfaceInfo?
        get() = if (selectedNetworkHandle != null) {
            availableInterfaces.firstOrNull { it.networkHandle == selectedNetworkHandle }
                ?: availableInterfaces.firstOrNull { it.isDefault }
                ?: availableInterfaces.firstOrNull()
        } else {
            availableInterfaces.firstOrNull { it.isDefault }
                ?: availableInterfaces.firstOrNull { it.transport == NetworkTransportType.ETHERNET }
                ?: availableInterfaces.firstOrNull()
        }

    val activeGateway: String?
        get() = activeInterface?.gateway

    val isManualSelection: Boolean
        get() = selectedNetworkHandle != null &&
            availableInterfaces.any { it.networkHandle == selectedNetworkHandle }

    val displayLabel: String
        get() = activeInterface?.compactLabel ?: NetworkTransportType.NONE.shortCode

    val detailedLabel: String
        get() = activeInterface?.detailedLabel ?: NetworkTransportType.NONE.displayName

    val telemetrySummary: String
        get() = activeInterface?.telemetrySummary.orEmpty()
}

/**
 * Monitors Wi-Fi, Cellular, USB Ethernet, and VPN networks simultaneously,
 * including link telemetry (dBm, frequency band, link speed, gateway, DNS, CIDR).
 */
interface SessionNetwork {
    val state: StateFlow<NetworkState>
    fun refreshTelemetry()
    fun bind(handle: Long): Boolean
    fun clearProcessBinding()
}

class NetworkMonitor(context: Context) : SessionNetwork {

    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val telephonyManager = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private val trackedNetworks = ConcurrentHashMap<Long, Network>()
    private val trackedCaps = ConcurrentHashMap<Long, NetworkCapabilities>()
    private val trackedLinks = ConcurrentHashMap<Long, LinkProperties>()

    @Volatile
    private var defaultHandle: Long? = null

    @Volatile
    private var selectedHandle: Long? = null

    private val _state = MutableStateFlow(NetworkState())
    override val state: StateFlow<NetworkState> = _state.asStateFlow()

    private val registeredCallbacks = mutableListOf<ConnectivityManager.NetworkCallback>()

    init {
        startMonitoring()
    }

    override fun refreshTelemetry() {
        trackedNetworks.forEach { (handle, network) ->
            try {
                cm.getNetworkCapabilities(network)?.let { trackedCaps[handle] = it }
                cm.getLinkProperties(network)?.let { trackedLinks[handle] = it }
            } catch (_: Exception) {
            }
        }
        publishState()
    }

    private fun startMonitoring() {
        cm.activeNetwork?.let { active ->
            val handle = active.networkHandle
            defaultHandle = handle
            trackedNetworks[handle] = active
            cm.getNetworkCapabilities(active)?.let { trackedCaps[handle] = it }
            cm.getLinkProperties(active)?.let { trackedLinks[handle] = it }
        }

        val defaultCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val handle = network.networkHandle
                defaultHandle = handle
                trackedNetworks[handle] = network
                cm.getNetworkCapabilities(network)?.let { trackedCaps[handle] = it }
                cm.getLinkProperties(network)?.let { trackedLinks[handle] = it }
                publishState()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val handle = network.networkHandle
                defaultHandle = handle
                trackedNetworks[handle] = network
                trackedCaps[handle] = caps
                publishState()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                val handle = network.networkHandle
                trackedNetworks[handle] = network
                trackedLinks[handle] = linkProperties
                publishState()
            }

            override fun onLost(network: Network) {
                if (defaultHandle == network.networkHandle) {
                    defaultHandle = cm.activeNetwork?.networkHandle
                }
                publishState()
            }
        }
        try {
            cm.registerDefaultNetworkCallback(defaultCallback)
            registeredCallbacks.add(defaultCallback)
        } catch (_: Exception) {
        }

        val transports = listOf(
            NetworkCapabilities.TRANSPORT_ETHERNET,
            NetworkCapabilities.TRANSPORT_WIFI,
            NetworkCapabilities.TRANSPORT_CELLULAR,
            NetworkCapabilities.TRANSPORT_VPN
        )
        for (transport in transports) {
            val request = NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .addTransportType(transport)
                .build()
            val cb = createTransportCallback()
            try {
                cm.registerNetworkCallback(request, cb)
                registeredCallbacks.add(cb)
            } catch (_: Exception) {
            }
        }

        publishState()
    }

    private fun createTransportCallback() = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handle = network.networkHandle
            trackedNetworks[handle] = network
            cm.getNetworkCapabilities(network)?.let { trackedCaps[handle] = it }
            cm.getLinkProperties(network)?.let { trackedLinks[handle] = it }
            publishState()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val handle = network.networkHandle
            trackedNetworks[handle] = network
            trackedCaps[handle] = caps
            publishState()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            val handle = network.networkHandle
            trackedNetworks[handle] = network
            trackedLinks[handle] = linkProperties
            publishState()
        }

        override fun onLost(network: Network) {
            val handle = network.networkHandle
            trackedNetworks.remove(handle)
            trackedCaps.remove(handle)
            trackedLinks.remove(handle)
            if (selectedHandle == handle) {
                selectedHandle = null
                applyProcessBinding(null)
            }
            publishState()
        }
    }

    fun selectNetwork(networkHandle: Long?) {
        selectedHandle = networkHandle
        publishState()
    }

    override fun bind(handle: Long): Boolean = applyProcessBinding(handle)

    override fun clearProcessBinding() {
        applyProcessBinding(null)
    }

    private fun applyProcessBinding(networkHandle: Long?): Boolean {
        val target = if (networkHandle != null) trackedNetworks[networkHandle] ?: return false else null
        return try {
            cm.bindProcessToNetwork(target)
        } catch (_: Exception) {
            false
        }
    }

    private fun publishState() {
        val defHandle = defaultHandle ?: cm.activeNetwork?.networkHandle
        val list = trackedNetworks.keys.mapNotNull { handle ->
            val caps = trackedCaps[handle] ?: return@mapNotNull null
            val link = trackedLinks[handle]
            val transport = resolveTransport(caps)

            val ipv4Link = link?.linkAddresses?.firstOrNull {
                it.address is Inet4Address && !it.address.isLoopbackAddress
            }
            val anyLink = ipv4Link ?: link?.linkAddresses?.firstOrNull { !it.address.isLoopbackAddress }
            val ip = anyLink?.address?.hostAddress
            val cidr = anyLink?.prefixLength

            val gateway = extractGateway(link)
            val dns = link?.dnsServers?.mapNotNull { it.hostAddress }?.distinct().orEmpty()

            val (signalDbm, linkSpeedMbps, freqBand, cellTech) = extractRadioTelemetry(transport, caps)

            NetworkInterfaceInfo(
                networkHandle = handle,
                transport = transport,
                interfaceName = link?.interfaceName,
                ipAddress = ip,
                cidrPrefix = cidr,
                gateway = gateway,
                dnsServers = dns,
                signalDbm = signalDbm,
                linkSpeedMbps = linkSpeedMbps,
                frequencyBand = freqBand,
                cellularTech = cellTech,
                isDefault = handle == defHandle,
                isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            )
        }.sortedWith(
            compareByDescending<NetworkInterfaceInfo> { it.isDefault }
                .thenBy { transportOrder(it.transport) }
                .thenBy { it.interfaceName ?: "" }
        )

        val validSelected = selectedHandle?.takeIf { h -> list.any { it.networkHandle == h } }
        _state.value = NetworkState(
            availableInterfaces = list,
            selectedNetworkHandle = validSelected,
            defaultNetworkHandle = defHandle
        )
    }

    private fun extractGateway(link: LinkProperties?): String? {
        if (link == null) return null
        val routes = link.routes
        val ipv4Default = routes.firstOrNull { route ->
            route.isDefaultRoute && route.gateway is Inet4Address &&
                route.gateway?.isAnyLocalAddress == false
        }?.gateway?.hostAddress
        if (!ipv4Default.isNullOrBlank()) return ipv4Default

        val anyDefault = routes.firstOrNull { route ->
            route.isDefaultRoute && route.gateway != null &&
                route.gateway?.isAnyLocalAddress == false
        }?.gateway?.hostAddress
        if (!anyDefault.isNullOrBlank()) return anyDefault

        return routes.firstOrNull { route ->
            route.gateway is Inet4Address && route.gateway?.isAnyLocalAddress == false
        }?.gateway?.hostAddress
    }

    private data class RadioTelemetry(
        val signalDbm: Int? = null,
        val linkSpeedMbps: Int? = null,
        val frequencyBand: String? = null,
        val cellularTech: String? = null
    )

    @Suppress("DEPRECATION")
    private fun extractRadioTelemetry(
        transport: NetworkTransportType,
        caps: NetworkCapabilities
    ): RadioTelemetry {
        return when (transport) {
            NetworkTransportType.WIFI -> {
                val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    (caps.transportInfo as? WifiInfo) ?: runCatching { wifiManager?.connectionInfo }.getOrNull()
                } else {
                    runCatching { wifiManager?.connectionInfo }.getOrNull()
                }
                val capSignal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && it > -127 && it < 0 }
                } else {
                    null
                }
                val rssi = wifiInfo?.rssi?.takeIf { it > -127 && it < 0 } ?: capSignal
                val speed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
                val freqMhz = wifiInfo?.frequency?.takeIf { it > 0 }
                val band = when {
                    freqMhz == null -> null
                    freqMhz >= 5925 -> "6 ГГц"
                    freqMhz >= 4900 -> "5 ГГц"
                    freqMhz in 2400..2500 -> "2.4 ГГц"
                    else -> "${freqMhz} МГц"
                }
                RadioTelemetry(
                    signalDbm = rssi,
                    linkSpeedMbps = speed,
                    frequencyBand = band
                )
            }

            NetworkTransportType.CELLULAR -> {
                var dbm: Int? = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val ss = runCatching { telephonyManager?.signalStrength }.getOrNull()
                    val cellStrength: CellSignalStrength? = ss?.cellSignalStrengths?.firstOrNull()
                    dbm = cellStrength?.dbm?.takeIf { it in -150..-30 }
                        ?: caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && it in -150..-30 }
                }
                val dataType = if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_BASIC_PHONE_STATE) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    try {
                        telephonyManager?.dataNetworkType
                    } catch (_: SecurityException) {
                        null
                    } catch (_: UnsupportedOperationException) {
                        null
                    }
                } else null

                val tech = when (dataType) {
                    TelephonyManager.NETWORK_TYPE_NR -> "5G"
                    TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
                    TelephonyManager.NETWORK_TYPE_HSPAP,
                    TelephonyManager.NETWORK_TYPE_HSPA,
                    TelephonyManager.NETWORK_TYPE_HSDPA,
                    TelephonyManager.NETWORK_TYPE_HSUPA,
                    TelephonyManager.NETWORK_TYPE_UMTS,
                    TelephonyManager.NETWORK_TYPE_EVDO_0,
                    TelephonyManager.NETWORK_TYPE_EVDO_A,
                    TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G"
                    TelephonyManager.NETWORK_TYPE_EDGE,
                    TelephonyManager.NETWORK_TYPE_GPRS,
                    TelephonyManager.NETWORK_TYPE_CDMA -> "2G"
                    else -> null
                }
                RadioTelemetry(
                    signalDbm = dbm,
                    cellularTech = tech
                )
            }

            NetworkTransportType.ETHERNET -> {
                val downMbps = caps.linkDownstreamBandwidthKbps
                    .takeIf { it > 0 && it < Int.MAX_VALUE }
                    ?.let { (it / 1000).coerceAtLeast(1) }
                RadioTelemetry(linkSpeedMbps = downMbps)
            }

            else -> RadioTelemetry()
        }
    }

    private fun resolveTransport(caps: NetworkCapabilities): NetworkTransportType = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransportType.VPN
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportType.ETHERNET
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportType.WIFI
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportType.CELLULAR
        else -> NetworkTransportType.OTHER
    }

    private fun transportOrder(t: NetworkTransportType): Int = when (t) {
        NetworkTransportType.ETHERNET -> 0
        NetworkTransportType.WIFI -> 1
        NetworkTransportType.CELLULAR -> 2
        NetworkTransportType.VPN -> 3
        NetworkTransportType.OTHER -> 4
        NetworkTransportType.NONE -> 5
    }
}
