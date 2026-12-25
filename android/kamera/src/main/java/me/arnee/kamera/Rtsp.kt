package me.arnee.kamera

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

class Rtsp(private val vert: InetAddress, private val port: Int, private val bruker: String, private val passord: String) : Closeable {
    var tilkoblet = false
        private set

    @Volatile
    private var spiller = false

    @Volatile
    private var stopp = false

    private val socket = Socket(java.net.Proxy.NO_PROXY)
    private lateinit var inn: InputStream
    private var nr = 0
    private var innlogging: Innlogging? = null
    private var okt: String? = null
    private var frist = 60
    private var kanal = 0
    private var holdLiv = "OPTIONS"
    private lateinit var url: String
    private lateinit var sdp: Sdp

    private class Svar(val kode: Int, val hoder: List<Pair<String, String>>, val kropp: String) {
        fun hode(navn: String) = hoder.firstOrNull { it.first.equals(navn, true) }?.second

        fun hoder(navn: String) = hoder.filter { it.first.equals(navn, true) }.map { it.second }
    }

    fun apne(sti: String): Kodek? = nett {
        try {
            socket.connect(InetSocketAddress(vert, port), 5000)
        } catch (e: ConnectException) {
            throw Feil(Feil.Type.KONTAKT, "Kameraet svarer ikke på video. Slå på RTSP i nettinnstillingene til kameraet.")
        }
        tilkoblet = true
        socket.soTimeout = 10000
        socket.tcpNoDelay = true
        inn = BufferedInputStream(socket.getInputStream(), 1 shl 18)
        url = "rtsp://${Adresse.iUrl(vert)}:$port/$sti"

        val valg = spor("OPTIONS", url)
        if (valg.hode("Public").orEmpty().contains("GET_PARAMETER")) holdLiv = "GET_PARAMETER"
        val beskrivelse = spor("DESCRIBE", url, "Accept: application/sdp")
        if (beskrivelse.kode != 200) return@nett null
        sdp = Sdp.les(beskrivelse.kropp) ?: throw Feil.stottesIkke("H.264 eller H.265 på denne strømmen")
        val base = beskrivelse.hode("Content-Base") ?: beskrivelse.hode("Content-Location") ?: url
        val oppsett = spor("SETUP", kontroll(base, sdp.kontroll), "Transport: RTP/AVP/TCP;unicast;interleaved=0-1")
        if (oppsett.kode != 200) throw Feil.stottesIkke("video over TCP")
        kanal = Regex("interleaved=(\\d+)").find(oppsett.hode("Transport").orEmpty())?.groupValues?.get(1)?.toInt() ?: 0
        val o = oppsett.hode("Session").orEmpty()
        okt = o.substringBefore(';').trim().ifEmpty { null }
        frist = Regex("timeout=(\\d+)").find(o)?.groupValues?.get(1)?.toInt()?.coerceAtLeast(10) ?: 60
        url = base
        val spill = spor("PLAY", url, "Range: npt=0.000-")
        if (spill.kode != 200) throw Feil.annet("Kameraet ville ikke starte videoen (${spill.kode}).")
        sdp.kodek
    }

    fun les(mottak: (Bilde) -> Unit) = nett {
        val pakker = Pakker(sdp, mottak)
        var sist = System.nanoTime()
        var pakke = ByteArray(2048)
        spiller = true
        while (!stopp) {
            val b = byte()
            if (b == '$'.code) {
                val k = byte()
                val n = (byte() shl 8) or byte()
                if (pakke.size < n) pakke = ByteArray(n)
                fyll(pakke, n)
                if (k == kanal) pakker.ta(pakke, n)
            } else if (b == 'R'.code) {
                svar("R" + linje())
            }
            if (System.nanoTime() - sist > frist * 500_000_000L) {
                sist = System.nanoTime()
                skriv(holdLiv, url)
            }
        }
        skriv("TEARDOWN", url)
    }

    fun avslutt() {
        if (spiller) stopp = true else close()
    }

    override fun close() {
        runCatching { socket.close() }
    }

    private fun spor(metode: String, uri: String, vararg hoder: String): Svar {
        repeat(3) { forsok ->
            val hadde = innlogging != null
            skriv(metode, uri, *hoder)
            val svar = ventSvar()
            if (svar.kode != 401) return svar
            val krav = svar.hoder("WWW-Authenticate")
            if (hadde && (forsok > 1 || krav.none { it.contains("stale=true", true) || it.contains("stale=\"true\"", true) })) throw Feil.passord()
            innlogging = Innlogging.velg(krav) ?: throw Feil.annet("Kameraet bruker en innlogging appen ikke kjenner.")
        }
        throw Feil.passord()
    }

    private fun skriv(metode: String, uri: String, vararg hoder: String) {
        val t = StringBuilder("$metode $uri RTSP/1.0\r\nCSeq: ${++nr}\r\nUser-Agent: Kamera\r\n")
        hoder.forEach { t.append(it).append("\r\n") }
        okt?.let { t.append("Session: $it\r\n") }
        innlogging?.let { t.append("Authorization: ${it.svar(metode, uri, bruker, passord)}\r\n") }
        socket.getOutputStream().run {
            write(t.append("\r\n").toString().toByteArray())
            flush()
        }
    }

    private fun ventSvar(): Svar {
        while (true) {
            val b = byte()
            if (b == '$'.code) {
                byte()
                val n = (byte() shl 8) or byte()
                fyll(ByteArray(n), n)
            } else if (b == 'R'.code) {
                return svar("R" + linje())
            }
        }
    }

    private fun svar(forste: String): Svar {
        val kode = forste.split(" ").getOrNull(1)?.toIntOrNull() ?: throw IOException()
        val hoder = ArrayList<Pair<String, String>>()
        while (true) {
            val l = linje()
            if (l.isEmpty()) break
            if (hoder.size > 100) throw IOException()
            hoder += l.substringBefore(':').trim() to l.substringAfter(':', "").trim()
        }
        val lengde = hoder.firstOrNull { it.first.equals("Content-Length", true) }?.second?.toIntOrNull() ?: 0
        if (lengde !in 0..1_000_000) throw IOException()
        val kropp = ByteArray(lengde)
        fyll(kropp, lengde)
        return Svar(kode, hoder, kropp.toString(Charsets.UTF_8))
    }

    private fun linje(): String {
        val t = StringBuilder()
        while (true) {
            val b = byte()
            if (b == '\n'.code) return t.toString().trimEnd('\r')
            if (t.length > 8192) throw IOException()
            t.append(b.toChar())
        }
    }

    private fun byte() = inn.read().also { if (it < 0) throw EOFException() }

    private fun fyll(b: ByteArray, n: Int) {
        var i = 0
        while (i < n) {
            val lest = inn.read(b, i, n - i)
            if (lest < 0) throw EOFException()
            i += lest
        }
    }

    private fun kontroll(base: String, kontroll: String) = when {
        kontroll.isEmpty() || kontroll == "*" -> base
        kontroll.startsWith("rtsp://", true) -> kontroll
        else -> base.trimEnd('/') + "/" + kontroll.trimStart('/')
    }

    private inline fun <T> nett(gjor: () -> T): T = try {
        gjor()
    } catch (e: IOException) {
        throw Feil(Feil.Type.KONTAKT, "Mistet kontakten med videoen.")
    }
}
