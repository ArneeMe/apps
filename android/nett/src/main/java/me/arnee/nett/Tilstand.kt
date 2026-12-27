package me.arnee.nett

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address

class Eget(
    val navn: String, val bssid: String, val dbm: Int, val frekvens: Int, val fart: Int,
    val ip: String, val prefiks: Int, val ruter: String?, val dns: List<String>, val internett: Boolean,
)

object Tilstand {
    fun tilgang(k: Context) = k.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun posisjonPa(k: Context) = Build.VERSION.SDK_INT < 28 || k.getSystemService(LocationManager::class.java).isLocationEnabled

    private fun wifi(k: Context) = k.applicationContext.getSystemService(WifiManager::class.java)

    fun wifiPa(k: Context) = wifi(k).isWifiEnabled

    @Suppress("DEPRECATION")
    fun eget(k: Context): Eget? {
        val cm = k.getSystemService(ConnectivityManager::class.java)
        val (nett, lenke, adresse) = cm.allNetworks.firstNotNullOfOrNull { n ->
            val evner = cm.getNetworkCapabilities(n)
            if (evner?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true || evner.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@firstNotNullOfOrNull null
            val l = cm.getLinkProperties(n)
            l?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.let { Triple(n, l, it) }
        } ?: return null
        val info: WifiInfo = wifi(k).connectionInfo
        return Eget(
            info.ssid.orEmpty().trim('"').let { if (it == WifiManager.UNKNOWN_SSID) "" else it },
            info.bssid.orEmpty(), info.rssi, info.frequency, info.linkSpeed,
            adresse.address.hostAddress.orEmpty(), adresse.prefixLength,
            lenke.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress,
            lenke.dnsServers.mapNotNull { it.hostAddress },
            cm.getNetworkCapabilities(nett)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        )
    }

    @Suppress("DEPRECATION")
    fun sok(k: Context) = tilgang(k) && runCatching { wifi(k).startScan() }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun rundt(k: Context): List<Wifi> = if (!tilgang(k)) emptyList() else runCatching { wifi(k).scanResults }.getOrNull().orEmpty().map {
        val bredde = when (it.channelWidth) {
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ -> 160
            5 -> 320
            else -> 20
        }
        val senter = when {
            bredde == 20 -> it.frequency
            bredde >= 160 && it.centerFreq1 != 0 -> it.centerFreq1
            it.centerFreq0 != 0 -> it.centerFreq0
            else -> it.frequency
        }
        Wifi(it.SSID.orEmpty(), it.BSSID.orEmpty(), it.level, it.frequency, senter, bredde, Kanaler.sikkerhet(it.capabilities.orEmpty()))
    }.sortedByDescending { it.dbm }
}
