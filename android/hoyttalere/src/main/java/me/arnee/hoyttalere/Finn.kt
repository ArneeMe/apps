package me.arnee.hoyttalere

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class Finn(context: Context, private val funnet: (String) -> Unit) {
    private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)
    private val hoved = Handler(Looper.getMainLooper())
    private val ko = ArrayDeque<Pair<Merke, NsdServiceInfo>>()
    private var opptatt = false
    private val lyttere = ArrayList<NsdManager.DiscoveryListener>()

    fun start() {
        lytt(Bluos, "_musc._tcp")
        lytt(Sonos, "_sonos._tcp")
    }

    private fun lytt(merke: Merke, tjeneste: String) {
        val l = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                hoved.post {
                    ko.add(merke to info)
                    neste()
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, kode: Int) {}
            override fun onStopDiscoveryFailed(type: String, kode: Int) {}
        }
        if (runCatching { nsd.discoverServices(tjeneste, NsdManager.PROTOCOL_DNS_SD, l) }.isSuccess) lyttere += l
    }

    fun stopp() {
        lyttere.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        lyttere.clear()
        ko.clear()
    }

    private fun neste() {
        if (opptatt) return
        val (merke, info) = ko.removeFirstOrNull() ?: return
        opptatt = true
        val ferdig = {
            hoved.post {
                opptatt = false
                neste()
            }
        }
        @Suppress("DEPRECATION")
        val startet = runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val ip = if (Build.VERSION.SDK_INT >= 34) s.hostAddresses.firstOrNull { it is Inet4Address } else s.host
                    if (ip != null && Bluos.privat(ip)) funnet("${ip.hostAddress}:${if (merke == Sonos) Sonos.port else s.port}")
                    ferdig()
                }

                override fun onResolveFailed(s: NsdServiceInfo, kode: Int) {
                    ferdig()
                }
            })
        }
        if (startet.isFailure) ferdig()
    }

    companion object {
        fun naboer(ip: ByteArray, prefiks: Int): List<String> {
            if (prefiks !in 16..30) return emptyList()
            val tall = ip.fold(0) { a, b -> (a shl 8) or (b.toInt() and 0xFF) }
            val maske = -1 shl (32 - maxOf(prefiks, 24))
            return ((tall and maske) + 1 until (tall or maske.inv())).filter { it != tall }.map { n ->
                (3 downTo 0).joinToString(".") { "${(n ushr (it * 8)) and 0xFF}" }
            }
        }

        fun sok(funnet: (String) -> Unit) {
            val alle = runCatching {
                NetworkInterface.getNetworkInterfaces().toList()
                    .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                    .flatMap { it.interfaceAddresses }
                    .filter { it.address is Inet4Address && it.address.isSiteLocalAddress }
                    .flatMap { naboer(it.address.address, it.networkPrefixLength.toInt()) }
                    .distinct()
            }.getOrDefault(emptyList())
            val traader = Executors.newFixedThreadPool(32)
            Merke.ALLE.flatMap { m -> alle.map { m to it } }.forEach { (merke, ip) ->
                traader.execute {
                    val adresse = "$ip:${merke.port}"
                    runCatching {
                        Socket().use { it.connect(InetSocketAddress(ip, merke.port), 700) }
                        merke.synk(adresse)
                        funnet(adresse)
                    }
                }
            }
            traader.shutdown()
            traader.awaitTermination(30, TimeUnit.SECONDS)
        }
    }
}
