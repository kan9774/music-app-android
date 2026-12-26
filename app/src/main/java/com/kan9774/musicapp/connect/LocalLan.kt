package com.kan9774.musicapp.connect

import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Utilidades de red local sin dependencias de Android para poder probarlas en JVM.
 */
object LocalLan {
    /** Devuelve la primera IPv4 de la red local (no loopback, no link-local). */
    fun localIpv4Address(): InetAddress? {
        var fallback: InetAddress? = null
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                for (address in iface.inetAddresses) {
                    if (address.isLoopbackAddress) continue
                    val raw = address.address
                    if (raw.size != 4) continue
                    if (address.isSiteLocalAddress) return address
                    if (fallback == null && !address.isLinkLocalAddress) fallback = address
                }
            }
        } catch (_: Exception) {
            return fallback
        }
        return fallback
    }

    /**
     * Solo se aceptan conexiones desde la propia red local: loopback, rangos
     * privados IPv4 (10/8, 172.16/12, 192.168/16), link-local y IPv6 ULA.
     */
    fun isLocalAddress(address: InetAddress): Boolean {
        if (address.isLoopbackAddress) return true
        if (address.isSiteLocalAddress) return true
        if (address.isLinkLocalAddress) return true
        val raw = address.address
        // IPv6 unique local (fc00::/7)
        if (raw.size == 16 && (raw[0].toInt() and 0xFE) == 0xFC) return true
        return false
    }
}
