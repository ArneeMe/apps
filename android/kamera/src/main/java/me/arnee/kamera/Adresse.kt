package me.arnee.kamera

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

data class Adresse(val vert: String, val port: Int) {

    fun finn(): InetAddress {
        val ip = try {
            InetAddress.getByName(vert)
        } catch (e: UnknownHostException) {
            throw Feil.kontakt()
        }
        if (!privat(ip)) throw Feil.annet("Adressen er på internett. Bruk den lokale adressen, og VPN utenfra.")
        return ip
    }

    override fun toString() = if (port == 80) vert else "$vert:$port"

    companion object {
        fun les(tekst: String): Adresse? {
            val t = tekst.trim().removePrefix("http://").removeSuffix("/")
            val treff = Regex("([A-Za-z0-9.-]+)(?::(\\d{1,5}))?").matchEntire(t) ?: return null
            val port = treff.groupValues[2].ifEmpty { "80" }.toInt()
            return if (port in 1..65535) Adresse(treff.groupValues[1], port) else null
        }

        fun privat(ip: InetAddress): Boolean {
            if (ip.isLoopbackAddress || ip.isSiteLocalAddress || ip.isLinkLocalAddress) return true
            val b = ip.address
            return when (ip) {
                is Inet4Address -> b[0].toInt() == 100 && (b[1].toInt() and 0xC0) == 64
                is Inet6Address -> (b[0].toInt() and 0xFE) == 0xFC
                else -> false
            }
        }

        fun iUrl(ip: InetAddress): String {
            val tekst = ip.hostAddress.orEmpty()
            return if (ip is Inet6Address) "[${tekst.substringBefore('%')}]" else tekst
        }
    }
}
