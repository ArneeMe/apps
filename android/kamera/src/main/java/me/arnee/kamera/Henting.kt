package me.arnee.kamera

import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

class Henting {
    @Volatile
    private var kobling: java.io.Closeable? = null

    @Volatile
    var avbrutt = false
        private set

    @Volatile
    var lest = 0L
        private set

    @Volatile
    var lengde = -1L
        private set

    private val linjer = ArrayList<String>()

    class Svar(val kode: Int, val type: String, val tekst: String?)

    fun avbryt() {
        avbrutt = true
        val s = kobling ?: return
        Thread { runCatching { s.close() } }.start()
    }

    fun merk(linje: String) = synchronized(linjer) { linjer += linje }

    fun detaljer(): String = synchronized(linjer) { linjer.joinToString("\n") }

    fun framdrift(): String {
        val l = lengde
        val mb = "%.1f MB"
        return when {
            lest == 0L -> "Venter på kameraet …"
            l > 0 -> "Henter ${minOf(99, lest * 100 / l)} % av ${String.format(NORSK, mb, l / 1e6)}"
            else -> "Henter ${String.format(NORSK, mb, lest / 1e6)}"
        }
    }

    fun hentOpptak(b: Baichuan, k: Klipp, linse: Linse, hoy: Boolean, fil: File) {
        lest = 0
        lengde = k.storrelse
        b.use {
            kobling = b
            if (avbrutt) throw IOException()
            b.logginn()
            val uid = b.uid()
            Mp4Skriver(fil).use { mp4 ->
                var fra = k.fra
                while (true) {
                    val strom = Mediestrom(mp4::bilde, mp4::lyd)
                    b.opptak(fra, k.til, linse, hoy, uid, { avbrutt }) {
                        lest += it.size
                        strom.ta(it)
                    }
                    val neste = k.fra.plusSeconds(Math.round(mp4.varighet))
                    if (avbrutt || !neste.isAfter(fra) || neste.plusSeconds(5).isAfter(k.til)) break
                    fra = neste
                }
                if (avbrutt) return
                merk("Port 9000: $lest byte, ${mp4.beskrivelse}, ${Math.round(mp4.varighet)} s")
                if (!mp4.ferdig()) throw Feil.annet("Kameraet sendte ikke video.")
            }
        }
    }

    fun hent(ip: InetAddress, port: Int, sti: String, fil: File, stille: Int): Svar {
        lest = 0
        lengde = -1
        Socket(java.net.Proxy.NO_PROXY).use { s ->
            kobling = s
            if (avbrutt) throw IOException()
            s.connect(InetSocketAddress(ip, port), 5000)
            s.soTimeout = 15000
            s.getOutputStream().run {
                write("GET $sti HTTP/1.0\r\nHost: ${Adresse.iUrl(ip)}\r\nAccept: */*\r\nConnection: close\r\n\r\n".toByteArray())
                flush()
            }
            val inn = BufferedInputStream(s.getInputStream(), 1 shl 16)
            val kode = linje(inn).split(" ").getOrNull(1)?.toIntOrNull() ?: throw IOException()
            val hoder = HashMap<String, String>()
            while (true) {
                val l = linje(inn)
                if (l.isEmpty()) break
                hoder[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':', "").trim()
            }
            val type = hoder["content-type"].orEmpty().lowercase()
            if (kode !in 200..299) return Svar(kode, type, null)
            val oppgitt = hoder["content-length"]?.toLongOrNull() ?: -1
            if (type.startsWith("text/") || type.contains("json")) return Svar(kode, type, tekst(inn, oppgitt))
            if (oppgitt > (fil.parentFile?.usableSpace ?: Long.MAX_VALUE)) throw Feil.annet("Det er ikke nok plass på telefonen til klippet.")
            lengde = oppgitt
            lagre(s, inn, fil, stille)
            return Svar(kode, type, null)
        }
    }

    private fun lagre(s: Socket, inn: InputStream, fil: File, stille: Int) {
        s.soTimeout = PAUSE
        var stilleTid = 0
        fil.outputStream().use { ut ->
            val b = ByteArray(1 shl 16)
            while (!avbrutt && (lengde < 0 || lest < lengde)) {
                val n = try {
                    inn.read(b)
                } catch (e: SocketTimeoutException) {
                    stilleTid += PAUSE
                    if (stilleTid >= stille || (lest > 0 && Mp4.sjekk(fil) == Mp4.Tilstand.HEL)) return
                    continue
                } catch (e: IOException) {
                    return
                }
                if (n < 0) return
                stilleTid = 0
                try {
                    ut.write(b, 0, n)
                } catch (e: IOException) {
                    throw Feil.annet("Klarte ikke å lagre klippet. Sjekk om telefonen er full.")
                }
                lest += n
            }
        }
    }

    private fun tekst(inn: InputStream, oppgitt: Long): String {
        val ut = java.io.ByteArrayOutputStream()
        try {
            while (ut.size() < 65536 && (oppgitt < 0 || ut.size() < oppgitt)) {
                val b = inn.read()
                if (b < 0) break
                ut.write(b)
            }
        } catch (e: IOException) {
            if (ut.size() == 0) throw e
        }
        return ut.toString("UTF-8")
    }

    private fun linje(inn: InputStream): String {
        val t = StringBuilder()
        while (true) {
            val b = inn.read()
            if (b < 0 || t.length > 8192) throw IOException()
            if (b == '\n'.code) return t.toString().trimEnd('\r')
            t.append(b.toChar())
        }
    }

    private companion object {
        const val PAUSE = 1000
    }
}
