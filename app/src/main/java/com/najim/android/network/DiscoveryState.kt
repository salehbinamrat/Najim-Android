package com.najim.android.network

import java.net.InetAddress
import java.net.Inet4Address

sealed interface DiscoveryState {
    data object NoWifi : DiscoveryState
    data object AmbiguousWifi : DiscoveryState
    data object NoGateway : DiscoveryState
    data object AmbiguousGateway : DiscoveryState
    data object VpnBlocked : DiscoveryState
    data object Unavailable : DiscoveryState
    data class Ready(val networkId: Long, val gateway: String) : DiscoveryState
}

internal data class WifiLink(val id: Long, val defaultIpv4Gateways: List<String>)

internal object WifiSelector {
    fun select(links: List<WifiLink>, activeId: Long?, vpnActive: Boolean = false,
               activeStable: Boolean = true, activeIsWifi: Boolean = false): DiscoveryState {
        // Discovery and transport share this policy. A VPN or changing default
        // network must never publish a usable route from an inconsistent snapshot.
        if (vpnActive) return DiscoveryState.VpnBlocked
        if (!activeStable) return DiscoveryState.Unavailable
        if (links.map { it.id }.distinct().size != links.size) return DiscoveryState.AmbiguousWifi
        // A known active Wi-Fi that vanished from the route snapshot must not
        // silently select a different Wi-Fi, even if exactly one remains.
        val activeWifi = links.firstOrNull { it.id == activeId }
        if (activeIsWifi && activeWifi == null) return DiscoveryState.Unavailable
        val wifi = activeWifi ?: when (links.size) {
            0 -> return DiscoveryState.NoWifi
            1 -> links.single()
            else -> return DiscoveryState.AmbiguousWifi
        }
        val gateways = wifi.defaultIpv4Gateways.distinct()
        return when (gateways.size) {
            0 -> DiscoveryState.NoGateway
            1 -> DiscoveryState.Ready(wifi.id, gateways.single())
            else -> DiscoveryState.AmbiguousGateway
        }
    }
}

/** No RouteInfo.hasGateway() dependency; API 21 route getters are sufficient. */
internal fun usableIpv4Gateway(isDefault: Boolean, address: InetAddress?): String? {
    if (!isDefault || address !is Inet4Address) return null
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isMulticastAddress) return null
    if (address.address.all { it.toInt() == -1 }) return null
    return address.hostAddress
}
