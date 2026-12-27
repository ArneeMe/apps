package me.arnee.nett

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class Enhet(val ip: String) {
    var svarer = false
    var mdns = ""
    var upnp = ""
    var modell = ""
    var dns = ""
    val tjenester = sortedSetOf<String>()

    val navn get() = listOf(upnp, mdns, dns.substringBefore(".")).firstOrNull { it.isNotBlank() }
    fun slag(n: Eget?) = Slag.av(tjenester, "$upnp $mdns $modell $dns", ip == n?.ruter, ip == n?.ip)
}

object Enheter {
    private val hoved by lazy { Handler(Looper.getMainLooper()) }
    private val TJENESTER = listOf(
        "_googlecast._tcp", "_airplay._tcp", "_raop._tcp", "_ipp._tcp", "_smb._tcp", "_ssh._tcp", "_sonos._tcp", "_musc._tcp", "_spotify-connect._tcp", "_androidtvremote2._tcp",
    )
    private val PROVEPORTER = listOf(80, 443, 445, 22, 62078, 8080)
    private val enheter = HashMap<String, Enhet>()
    private var runde = 0
    private var nett = ""
    private val lyttere = ArrayList<NsdManager.DiscoveryListener>()
    private val ko = ArrayDeque<NsdServiceInfo>()
    private var opptatt = false
    var soker = false
        private set
    var endret: (() -> Unit)? = null

    fun alle() = enheter.values.filter { it.svarer }.sortedBy { e -> e.ip.split(".").fold(0L) { a, b -> a * 256 + b.toLong() } }

    fun finn(ip: String) = enheter[ip]

    fun naboer(ip: String, prefiks: Int): List<String> {
        if (prefiks !in 16..30) return emptyList()
        val tall = ip.split(".").fold(0) { a, b -> (a shl 8) or b.toInt() }
        val maske = -1 shl (32 - maxOf(prefiks, 24))
        return ((tall and maske) + 1 until (tall or maske.inv())).map { n -> (3 downTo 0).joinToString(".") { "${(n ushr (it * 8)) and 0xFF}" } }
    }

    private fun oppdag(ip: String, r: Int, endre: Enhet.() -> Unit) {
        hoved.post {
            if (r != runde) return@post
            enheter.getOrPut(ip) { Enhet(ip) }.apply {
                svarer = true
                endre()
            }
            endret?.invoke()
        }
    }

    fun sok(k: Context, n: Eget, ferdig: () -> Unit) {
        stopp(k)
        val r = ++runde
        if (nett != n.ruter + n.navn) enheter.clear()
        nett = n.ruter + n.navn
        val gamle = enheter.keys.toSet()
        val sett = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        soker = true
        oppdag(n.ip, r) {}
        lytt(k, r)
        val traader = Executors.newFixedThreadPool(64)
        Thread { runCatching { ssdp(r, traader) } }.start()
        naboer(n.ip, n.prefiks).forEach { ip ->
            traader.execute {
                if (ip != n.ip && !lever(ip)) return@execute
                sett += ip
                oppdag(ip, r) {}
                val navn = n.ruter?.let { runCatching { sporDns(it, ip) }.getOrNull() }
                if (navn != null) oppdag(ip, r) { dns = navn }
            }
        }
        Thread {
            Thread.sleep(6_000)
            traader.shutdown()
            traader.awaitTermination(20, TimeUnit.SECONDS)
            hoved.post {
                if (r != runde) return@post
                gamle.filter { it !in sett }.forEach { enheter.remove(it) }
                soker = false
                stoppLytting(k)
                ferdig()
                endret?.invoke()
            }
        }.start()
    }

    fun stopp(k: Context) {
        runde++
        soker = false
        stoppLytting(k)
    }

    private fun lever(ip: String): Boolean {
        if (runCatching { InetAddress.getByName(ip).isReachable(600) }.getOrDefault(false)) return true
        return PROVEPORTER.any { port(ip, it, 250) != null }
    }

    private fun port(ip: String, port: Int, vent: Int): Boolean? = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), vent) }
        true
    } catch (e: NoRouteToHostException) {
        null
    } catch (e: ConnectException) {
        if (e.message.orEmpty().contains("refused", true)) false else null
    } catch (e: Exception) {
        null
    }

    fun porter(ip: String): List<Int> {
        val traader = Executors.newFixedThreadPool(16)
        val svar = Porter.NAVN.keys.map { p -> p to traader.submit<Boolean> { port(ip, p, 1_000) == true } }
        traader.shutdown()
        return svar.filter { it.second.get() }.map { it.first }
    }

    fun svartid(ip: String): Int? = (1..3).mapNotNull {
        val start = System.nanoTime()
        if (runCatching { InetAddress.getByName(ip).isReachable(1_000) }.getOrDefault(false)) ((System.nanoTime() - start) / 1_000_000).toInt() else null
    }.minOrNull()

    private fun sporDns(tjener: String, ip: String): String? = DatagramSocket().use { s ->
        val id = Random.nextInt(65536)
        val d = Dns.sporsmal(ip, id)
        s.soTimeout = 1_500
        s.connect(InetSocketAddress(tjener, 53))
        s.send(DatagramPacket(d, d.size))
        val svar = DatagramPacket(ByteArray(1_500), 1_500)
        s.receive(svar)
        Dns.svar(svar.data.copyOf(svar.length), id)
    }

    private fun ssdp(r: Int, traader: ExecutorService) = DatagramSocket().use { s ->
        val d = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: upnp:rootdevice\r\n\r\n".toByteArray()
        repeat(2) { s.send(DatagramPacket(d, d.size, InetAddress.getByName("239.255.255.250"), 1900)) }
        s.soTimeout = 1_000
        val slutt = System.currentTimeMillis() + 4_000
        val hentet = HashSet<String>()
        while (System.currentTimeMillis() < slutt && r == runde) {
            val p = DatagramPacket(ByteArray(2_000), 2_000)
            if (runCatching { s.receive(p) }.isFailure) continue
            val ip = p.address.hostAddress ?: continue
            val sted = Regex("(?im)^LOCATION:\\s*(\\S+)").find(String(p.data, 0, p.length))?.groupValues?.get(1) ?: continue
            if (!hentet.add(sted)) continue
            traader.execute { runCatching { beskrivelse(sted, ip) }.getOrNull()?.let { (navn, m) -> oppdag(ip, r) { if (navn.isNotEmpty()) upnp = navn; if (m.isNotEmpty()) modell = m } } }
        }
    }

    private fun beskrivelse(sted: String, ip: String): Pair<String, String>? {
        val url = URL(sted)
        if (url.host != ip || url.protocol != "http" || !InetAddress.getByName(ip).isSiteLocalAddress) return null
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 2_000
        c.readTimeout = 2_000
        c.instanceFollowRedirects = false
        val tekst = c.inputStream.use { inn ->
            val buf = ByteArray(65_536)
            var n = 0
            while (n < buf.size) {
                val l = inn.read(buf, n, buf.size - n)
                if (l < 0) break
                n += l
            }
            String(buf, 0, n)
        }
        return les(tekst)
    }

    fun les(xml: String): Pair<String, String> {
        fun felt(navn: String) = Regex("<$navn>([^<]*)</$navn>").find(xml)?.groupValues?.get(1)?.trim().orEmpty()
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        return felt("friendlyName") to listOf(felt("manufacturer"), felt("modelName")).filter { it.isNotEmpty() }.distinct().joinToString(" ")
    }

    private fun lytt(k: Context, r: Int) {
        val nsd = k.applicationContext.getSystemService(NsdManager::class.java)
        TJENESTER.forEach { type ->
            val l = object : NsdManager.DiscoveryListener {
                override fun onServiceFound(info: NsdServiceInfo) {
                    hoved.post {
                        if (r != runde) return@post
                        ko.add(info)
                        neste(nsd, r)
                    }
                }

                override fun onServiceLost(info: NsdServiceInfo) {}
                override fun onDiscoveryStarted(type: String) {}
                override fun onDiscoveryStopped(type: String) {}
                override fun onStartDiscoveryFailed(type: String, kode: Int) {}
                override fun onStopDiscoveryFailed(type: String, kode: Int) {}
            }
            if (runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l) }.isSuccess) lyttere += l
        }
    }

    private fun stoppLytting(k: Context) {
        val nsd = k.applicationContext.getSystemService(NsdManager::class.java)
        lyttere.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        lyttere.clear()
        ko.clear()
    }

    private fun neste(nsd: NsdManager, r: Int) {
        if (opptatt) return
        val info = ko.removeFirstOrNull() ?: return
        opptatt = true
        val ferdig = {
            hoved.post {
                opptatt = false
                neste(nsd, r)
            }
        }
        @Suppress("DEPRECATION")
        val startet = runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val ip = if (Build.VERSION.SDK_INT >= 34) s.hostAddresses.firstOrNull { it is Inet4Address } else s.host as? Inet4Address
                    if (ip != null && ip.isSiteLocalAddress) {
                        val type = s.serviceType.trim('.')
                        val fn = s.attributes["fn"]?.toString(Charsets.UTF_8).orEmpty()
                        val md = s.attributes["md"]?.toString(Charsets.UTF_8).orEmpty()
                        oppdag(ip.hostAddress.orEmpty(), r) {
                            tjenester += type
                            val navn = fn.ifEmpty { s.serviceName.substringAfter("@") }
                            if (mdns.isEmpty() || fn.isNotEmpty()) mdns = navn
                            if (md.isNotEmpty() && modell.isEmpty()) modell = md
                        }
                    }
                    ferdig()
                }

                override fun onResolveFailed(s: NsdServiceInfo, kode: Int) {
                    ferdig()
                }
            })
        }
        if (startet.isFailure) ferdig()
    }
}
